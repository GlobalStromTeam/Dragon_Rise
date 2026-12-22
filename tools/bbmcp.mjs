#!/usr/bin/env node
/**
 * Blockbench MCP 直连客户端（HTTP JSON-RPC，绕过 dsh 的 MCP 桥）
 *
 *   node tools/bbmcp.mjs init                    初始化并缓存 session id（写 E:\Dragon_Rise\_bbmcp_session.txt）
 *   node tools/bbmcp.mjs list                    列出全部工具名
 *   node tools/bbmcp.mjs schema <tool>           看某个工具的参数 schema
 *   node tools/bbmcp.mjs call <tool> '<json>'    调工具，打印结果（图片会落盘到 build/bbshot/）
 *
 * 服务端：Blockbench 里的 MCP 插件（默认 http://127.0.0.1:3000/bb-mcp）
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..');
const SESSION_FILE = path.join(path.dirname(ROOT), '_bbmcp_session.txt');
const URL_BASE = process.env.BB_MCP_URL || 'http://127.0.0.1:3000/bb-mcp';
const SHOT_DIR = path.join(ROOT, 'build', 'bbshot');

const argv = process.argv.slice(2);
const cmd = argv[0];

function readSession() {
  try {
    return fs.readFileSync(SESSION_FILE, 'utf8').trim() || null;
  } catch {
    return null;
  }
}
function writeSession(id) {
  fs.writeFileSync(SESSION_FILE, id, 'utf8');
}

async function rpc(body, sessionId) {
  const headers = {
    'content-type': 'application/json',
    accept: 'application/json, text/event-stream',
  };
  if (sessionId) headers['mcp-session-id'] = sessionId;

  const res = await fetch(URL_BASE, { method: 'POST', headers, body: JSON.stringify(body) });
  const text = await res.text();
  const newSession = res.headers.get('mcp-session-id');

  let payload = null;
  const trimmed = text.trim();
  if (trimmed.startsWith('{') || trimmed.startsWith('[')) {
    payload = JSON.parse(trimmed);
  } else {
    // SSE：取最后一条 data:
    for (const line of trimmed.split(/\r?\n/)) {
      if (line.startsWith('data:')) {
        const json = line.slice(5).trim();
        if (json && json !== '[DONE]') {
          try {
            payload = JSON.parse(json);
          } catch { /* 继续 */ }
        }
      }
    }
  }
  if (!res.ok && !payload) {
    throw new Error(`HTTP ${res.status}: ${text.slice(0, 400)}`);
  }
  return { payload, newSession, status: res.status };
}

async function init() {
  const { payload, newSession } = await rpc({
    jsonrpc: '2.0',
    id: 1,
    method: 'initialize',
    params: {
      protocolVersion: '2025-06-18',
      capabilities: {},
      clientInfo: { name: 'dragonrise-geo-viewer', version: '1.0.0' },
    },
  });
  if (payload?.error) throw new Error(JSON.stringify(payload.error));
  const sessionId = newSession || payload?.result?.sessionId;
  if (sessionId) writeSession(sessionId);
  console.log('server:', JSON.stringify(payload?.result?.serverInfo ?? {}));
  console.log('protocol:', payload?.result?.protocolVersion);
  console.log('session:', sessionId || '(none)');

  // 通知 initialized
  await rpc({ jsonrpc: '2.0', method: 'notifications/initialized' }, sessionId);
  return sessionId;
}

async function listTools() {
  let sessionId = readSession();
  const { payload } = await rpc({ jsonrpc: '2.0', id: 2, method: 'tools/list', params: {} }, sessionId);
  if (payload?.error) {
    if (String(payload.error.message).includes('Session')) {
      sessionId = await init();
      return listTools();
    }
    throw new Error(JSON.stringify(payload.error));
  }
  return payload.result.tools ?? [];
}

async function callTool(name, args) {
  let sessionId = readSession();
  const body = { jsonrpc: '2.0', id: 3, method: 'tools/call', params: { name, arguments: args } };
  let { payload } = await rpc(body, sessionId);
  if (payload?.error && String(payload.error.message).includes('Session')) {
    sessionId = await init();
    ({ payload } = await rpc(body, sessionId));
  }
  if (payload?.error) throw new Error(JSON.stringify(payload.error));
  return payload.result;
}

function saveImages(result) {
  const content = result?.content ?? [];
  const saved = [];
  fs.mkdirSync(SHOT_DIR, { recursive: true });
  let index = 0;
  for (const item of content) {
    if (item.type === 'image' && item.data) {
      const ext = (item.mimeType || 'image/png').split('/').pop();
      const file = path.join(SHOT_DIR, `shot_${Date.now()}_${index++}.${ext}`);
      fs.writeFileSync(file, Buffer.from(item.data, 'base64'));
      saved.push(file);
    }
  }
  return saved;
}

async function main() {
  if (cmd === 'init') {
    await init();
    const tools = await listTools();
    console.log('tools:', tools.length);
    return;
  }
  if (cmd === 'list') {
    const tools = await listTools();
    for (const tool of tools) console.log(`${tool.name.padEnd(34)} ${String(tool.description ?? '').split('\n')[0].slice(0, 90)}`);
    console.log('total:', tools.length);
    return;
  }
  if (cmd === 'schema') {
    const tools = await listTools();
    const tool = tools.find((t) => t.name === argv[1]);
    if (!tool) throw new Error('no such tool: ' + argv[1]);
    console.log(JSON.stringify(tool.inputSchema ?? tool.parameters ?? {}, null, 2));
    return;
  }
  if (cmd === 'call') {
    const name = argv[1];
    const raw = argv[2] ?? '{}';
    const args = raw.startsWith('@') ? JSON.parse(fs.readFileSync(raw.slice(1), 'utf8')) : JSON.parse(raw);
    const result = await callTool(name, args);
    const files = saveImages(result);
    for (const item of result?.content ?? []) {
      if (item.type === 'text') console.log(item.text);
    }
    for (const file of files) console.log('IMAGE: ' + path.relative(ROOT, file));
    if (result?.isError) console.log('isError=true');
    return;
  }
  console.log('usage: node tools/bbmcp.mjs init|list|schema <tool>|call <tool> <json>');
}

main().catch((error) => {
  console.error('ERR: ' + error.message);
  process.exit(1);
});
