#!/usr/bin/env node
/**
 * 用 Blockbench MCP 截图识别载具排气口（真·Blockbench 渲染，带贴图 / 带标记）
 *
 *   node tools/bbshot.mjs --ids=m10booker,t72b3 --out=build/bbshots --size=470 --sheet=2
 *   node tools/bbshot.mjs --flagged
 *   node tools/bbshot.mjs --placed
 *
 * 每台车：
 *   create_project(bedrock) → from_geo_json(模型) → 载入贴图 → 放红色标记方块（当前排气骨骼 pivot）
 *   → 正交换三个视角（侧 / 俯 / 等轴测）截图 → 裁掉空白 → 本地拼 contact sheet（左上角点阵序号）
 * 同目录写 sheet.json：序号 → id / engineType / 当前 pivot / flags
 */
import fs from 'node:fs';
import path from 'node:path';
import { decodePng, encodePng, blit, scaleTo, drawNumber } from './pnglib.mjs';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..');
const RES = path.join(ROOT, 'src', 'main', 'resources');
const SESSION_FILE = path.join(path.dirname(ROOT), '_bbmcp_session.txt');
const MCP_URL = process.env.BB_MCP_URL || 'http://127.0.0.1:3000/bb-mcp';

const argv = process.argv.slice(2);
const arg = (k, d) => {
  const hit = argv.find((a) => a.startsWith(`--${k}=`));
  return hit ? hit.slice(k.length + 3) : d;
};
const OUT = path.join(ROOT, arg('out', 'build/bbshots'));
const SIZE = Number(arg('size', '470'));
const SHEET = Number(arg('sheet', '2'));
const VIEWS = (arg('views', 'side,top,iso')).split(',');
const MARKER = arg('marker', '1') !== '0';

let sessionId = (() => {
  try {
    return fs.readFileSync(SESSION_FILE, 'utf8').trim() || null;
  } catch {
    return null;
  }
})();

async function rpc(body) {
  const headers = { 'content-type': 'application/json', accept: 'application/json, text/event-stream' };
  if (sessionId) headers['mcp-session-id'] = sessionId;
  const res = await fetch(MCP_URL, { method: 'POST', headers, body: JSON.stringify(body) });
  const text = await res.text();
  const ns = res.headers.get('mcp-session-id');
  if (ns) { sessionId = ns; fs.writeFileSync(SESSION_FILE, ns, 'utf8'); }
  const trimmed = text.trim();
  if (trimmed.startsWith('{') || trimmed.startsWith('[')) return JSON.parse(trimmed);
  let payload = null;
  for (const line of trimmed.split(/\r?\n/)) {
    if (!line.startsWith('data:')) continue;
    const json = line.slice(5).trim();
    if (json && json !== '[DONE]') { try { payload = JSON.parse(json); } catch { /* ignore */ } }
  }
  return payload;
}

async function initialize() {
  const payload = await rpc({
    jsonrpc: '2.0', id: 1, method: 'initialize',
    params: { protocolVersion: '2025-06-18', capabilities: {}, clientInfo: { name: 'dragonrise-bbshot', version: '1.0.0' } },
  });
  if (payload?.error && !/already initialized/i.test(String(payload.error.message))) throw new Error(JSON.stringify(payload.error));
  await rpc({ jsonrpc: '2.0', method: 'notifications/initialized' });
}

let rpcId = 10;
async function call(name, args) {
  rpcId += 1;
  const body = { jsonrpc: '2.0', id: rpcId, method: 'tools/call', params: { name, arguments: args } };
  let payload = await rpc(body);
  if (payload?.error && /session/i.test(String(payload.error.message))) {
    await initialize();
    payload = await rpc(body);
  }
  if (payload?.error) throw new Error(`${name}: ${JSON.stringify(payload.error)}`);
  const result = payload?.result ?? {};
  if (result.isError) {
    const msg = (result.content ?? []).filter((c) => c.type === 'text').map((c) => c.text).join('\n');
    throw new Error(`${name} isError: ${msg.slice(0, 300)}`);
  }
  return result;
}

const firstImage = (r) => {
  const item = (r.content ?? []).find((c) => c.type === 'image');
  return item ? Buffer.from(item.data, 'base64') : null;
};
const allText = (r) => (r.content ?? []).filter((c) => c.type === 'text').map((c) => c.text).join('\n');

// ───────────── 载具 / 模型定位（与 enginesmoke_place 同一套回退）
function vehicleMap() {
  const out = new Map();
  const walk = (dir) => {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) walk(full);
      else if (entry.name.endsWith('.json') && /[\\/]sbw[\\/]vehicles[\\/]/.test(full)) {
        let json;
        try { json = JSON.parse(fs.readFileSync(full, 'utf8')); } catch { continue; }
        if (!json.ID || !Array.isArray(json.OBB)) continue;
        const id = String(json.ID).split(':').pop();
        if (!out.has(id)) out.set(id, json);
      }
    }
  };
  walk(path.join(RES, 'data'));
  return out;
}

function resolveModel(id, json) {
  const ns = String(json.ID).split(':')[0];
  const candidates = [];
  const pushFrom = (j) => {
    const list = Array.isArray(j.Models) ? j.Models : [];
    const main = list.find((m) => m && m.Model && !(m.Distance > 0)) ?? list[0];
    if (main?.Model) candidates.push({ model: main.Model, texture: main.Texture });
    else if (j.Model?.Model) candidates.push({ model: j.Model.Model, texture: j.Model.Texture });
  };
  const shell = path.join(RES, 'assets', ns, 'sbw', 'vehicles', `${id}.json`);
  if (fs.existsSync(shell)) { try { pushFrom(JSON.parse(fs.readFileSync(shell, 'utf8'))); } catch { /* ignore */ } }
  pushFrom(json);
  candidates.push({ model: `${ns}:models/bedrock/vehicle/${id}.geo.json`, texture: `${ns}:textures/entity/${id}.png` });
  for (const dir of fs.readdirSync(path.join(RES, 'assets'))) candidates.push({ model: `${dir}:models/bedrock/vehicle/${id}.geo.json`, texture: `${dir}:textures/entity/${id}.png` });

  for (const cand of candidates) {
    const [rns, p] = String(cand.model).split(':');
    const file = path.join(RES, 'assets', rns, p);
    if (!fs.existsSync(file)) continue;
    let texture = null;
    if (cand.texture) {
      const [tns, tp] = String(cand.texture).split(':');
      const tfile = path.join(RES, 'assets', tns, tp);
      if (fs.existsSync(tfile)) texture = tfile;
    }
    if (!texture) {
      const guess = path.join(RES, 'assets', rns, 'textures', 'entity', `${id}.png`);
      if (fs.existsSync(guess)) texture = guess;
    }
    return { file, texture };
  }
  return null;
}

// ───────────── 相机（正交，轴对齐）
function cameras(maxY) {
  const h = Number.isFinite(maxY) && maxY > 0 ? maxY * 0.5 : 24;
  return {
    side: { position: [600, h, 0], target: [0, h, 0], rotation: [0, -90, 0], projection: 'orthographic' },
    sideL: { position: [-600, h, 0], target: [0, h, 0], rotation: [0, 90, 0], projection: 'orthographic' },
    top: { position: [0, 600, 0], target: [0, 0, 0], rotation: [-90, 0, 0], projection: 'orthographic' },
    front: { position: [0, h, -600], target: [0, h, 0], rotation: [0, 0, 0], projection: 'orthographic' },
    rear: { position: [0, h, 600], target: [0, h, 0], rotation: [0, 180, 0], projection: 'orthographic' },
    iso: { position: [330, h * 2.2, 330], target: [0, h * 0.8, 0], rotation: [-20, 45, 0], projection: 'perspective' },
  };
}

/** 裁到"非背景"包围盒 */
function cropToContent(img) {
  const { width, height, data } = img;
  const bg = [data[0], data[1], data[2]];
  let x0 = width; let y0 = height; let x1 = -1; let y1 = -1;
  for (let y = 0; y < height; y += 1) {
    for (let x = 0; x < width; x += 1) {
      const i = (y * width + x) * 4;
      const d = Math.abs(data[i] - bg[0]) + Math.abs(data[i + 1] - bg[1]) + Math.abs(data[i + 2] - bg[2]);
      if (d > 24) {
        if (x < x0) x0 = x;
        if (x > x1) x1 = x;
        if (y < y0) y0 = y;
        if (y > y1) y1 = y;
      }
    }
  }
  if (x1 < 0) return { width, height, data };
  const pad = 4;
  x0 = Math.max(0, x0 - pad); y0 = Math.max(0, y0 - pad);
  x1 = Math.min(width - 1, x1 + pad); y1 = Math.min(height - 1, y1 + pad);
  const w = x1 - x0 + 1; const h = y1 - y0 + 1;
  const out = Buffer.alloc(w * h * 4);
  for (let y = 0; y < h; y += 1) {
    data.copy(out, y * w * 4, ((y0 + y) * width + x0) * 4, ((y0 + y) * width + x0 + w) * 4);
  }
  return { width: w, height: h, data: out };
}

const plan = JSON.parse(fs.readFileSync(path.join(ROOT, 'build', 'enginesmoke_plan.json'), 'utf8'));
const byId = new Map(plan.map((p) => [p.id, p]));
const vehicles = vehicleMap();

let ids;
const only = arg('ids', '');
if (only) ids = only.split(',').map((s) => s.trim()).filter(Boolean);
else if (argv.includes('--flagged')) {
  const REVIEW = new Set(['DECK_FAR_ABOVE_ENGINE', 'AIR_REVIEW', 'PROP_FRONT_REVIEW', 'USED_SUB_ENGINE', 'NO_MAIN_ENGINE_OBB', 'NO_DECK_OVER_ENGINE', 'DECK_BELOW_ENGINE']);
  ids = plan.filter((p) => p.flags.some((f) => REVIEW.has(f))).map((p) => p.id);
} else if (argv.includes('--placed')) ids = plan.filter((p) => p.emitters?.length).map((p) => p.id);
else ids = plan.map((p) => p.id);

fs.mkdirSync(OUT, { recursive: true });

const RED_TEX_CODE = `(() => {
  try {
    const c = document.createElement('canvas'); c.width = 8; c.height = 8;
    const g = c.getContext('2d'); g.fillStyle = '#ff2d2d'; g.fillRect(0, 0, 8, 8);
    const t = new Texture({ name: 'MARKER_RED', width: 8, height: 8 }).fromDataURL(c.toDataURL());
    t.add(false);
    window.__MKR = t;
    return { ok: true };
  } catch (e) { return { ok: false, why: String(e) }; }
})()`;

const shots = [];
for (const [index, id] of [...ids.entries()]) {
  const json = vehicles.get(id);
  const resolved = json ? resolveModel(id, json) : null;
  if (!resolved) {
    console.log(`[${index}] ${id} ✗ 模型缺失`);
    continue;
  }
  const entry = byId.get(id) ?? {};
  try {
    await call('create_project', { name: `shot_${id}`, format: 'bedrock' });
    await call('from_geo_json', { geojson: resolved.file });

    // 贴图
    if (resolved.texture) {
      const texPath = resolved.texture.replace(/\\/g, '/');
      await call('risky_eval', {
        code: `(() => { try {
          if (typeof Texture === 'undefined' || !Texture) return { ok: false };
          Texture.all.slice().forEach(function (t) { t.remove(true); });
          const t = new Texture({ name: ${JSON.stringify(path.basename(texPath))} }).fromPath(${JSON.stringify(texPath)});
          t.add(false);
          (Cube.all || []).forEach(function (c) { try { c.applyTexture(t, true); } catch (e) {} });
          return { ok: true, tex: t.width + 'x' + t.height };
        } catch (e) { return { ok: false, why: String(e) }; } })()`,
      });
    }

    // 标记：pivot 处一小块 + 一根竖杆（保证侧视/俯视都能看见），并在用完后把贴图切回载具贴图
    // 标记位置：优先用计划里的 pivot，其次直接读模型里已有的 EngineSmoke_* 骨骼
    const geoJson = JSON.parse(fs.readFileSync(resolved.file, 'utf8'));
    const geoObj0 = Array.isArray(geoJson['minecraft:geometry']) ? geoJson['minecraft:geometry'][0] : geoJson[Object.keys(geoJson).find((k) => k.startsWith('geometry.'))];
    const boneMarkers = (geoObj0.bones ?? [])
      .filter((b) => String(b.name ?? '').toLowerCase().startsWith('enginesmoke_'))
      .map((b) => ({ name: b.name, pivot: b.pivot, parent: b.parent }));
    const pivot = entry.emitters?.[0]?.pivot ?? boneMarkers[0]?.pivot ?? null;
    if (MARKER && pivot) {
      await call('risky_eval', { code: RED_TEX_CODE });
      const [px, py, pz] = pivot;
      await call('place_cube', {
        elements: [
          {
            name: 'ENGINE_SMOKE_MARKER',
            origin: [px, py, pz],
            from: [px - 4, py - 4, pz - 4],
            to: [px + 4, py + 4, pz + 4],
          },
          {
            name: 'ENGINE_SMOKE_POLE',
            origin: [px, py, pz],
            from: [px - 3, py, pz - 3],
            to: [px + 3, py + 26, pz + 3],
          },
        ],
      });
      // 上色：往"载具贴图自己的画布"右下角画一块 8x8 红，再把标记方块的 UV 指过去。
      // 不复制贴图（复制时贴图可能还没解码完，会整台车变灰），车身外观保持原样。
      await call('risky_eval', {
        code: `(() => { try {
          const veh = Texture.all.find(function (t) { return t !== window.__MKR; }) || Texture.all[0];
          if (!veh) return { ok: false, why: 'no texture' };
          const cv = veh.canvas;
          const g = cv && cv.getContext ? cv.getContext('2d') : null;
          if (!g) return { ok: false, why: 'no canvas' };
          g.fillStyle = '#ff2020';
          g.fillRect(veh.width - 8, veh.height - 8, 8, 8);
          try { veh.updateChangesAfterEdit(); } catch (e) { try { veh.canvas.dispatchEvent(new Event('change')); } catch (e2) {} }
          window.__MKR = veh;
          let n = 0;
          Cube.all.filter(function (cb) { return /ENGINE_SMOKE/i.test(cb.name || ''); }).forEach(function (cb) {
            Object.keys(cb.faces || {}).forEach(function (k) {
              const f = cb.faces[k];
              if (!f) return;
              f.texture = veh.uuid;
              f.uv = [veh.width - 8, veh.height - 8, veh.width, veh.height];
            });
            n += 1;
          });
          try { veh.select(); } catch (e) {}
          try { Canvas.updateAll(); } catch (e) {}
          try { Canvas.updateAllFaces(); } catch (e) {}
          return { ok: true, cubes: n, tex: veh.width + 'x' + veh.height };
        } catch (e) { return { ok: false, why: String(e) }; } })()`,
      });
    }

    // 模型高度（相机取景用）
    const geo = JSON.parse(fs.readFileSync(resolved.file, 'utf8'));
    const geoObj = Array.isArray(geo['minecraft:geometry']) ? geo['minecraft:geometry'][0] : geo[Object.keys(geo).find((k) => k.startsWith('geometry.'))];
    let maxY = 0;
    for (const bone of geoObj.bones ?? []) for (const cube of bone.cubes ?? []) {
      const y = Math.max(cube.origin[1], cube.origin[1] + cube.size[1]);
      if (y > maxY) maxY = y;
    }

    const cams = cameras(maxY);
    const views = {};
    for (const viewName of VIEWS) {
      const cam = cams[viewName] ?? cams.side;
      await call('set_camera_angle', { view: 'active', ...cam });
      const shot = await call('capture_screenshot', { view: 'active', max_size: 1400, format: 'png' });
      const img = firstImage(shot);
      if (img) {
        const decoded = decodePng(img);
        views[viewName] = cropToContent(decoded);
      }
    }
    shots.push({ index, id, views, pivot, flags: entry.flags ?? [], engineType: entry.engineType, parent: entry.emitters?.[0]?.parent });
    console.log(`[${index}] ${id} ✓ ${Object.keys(views).join('+')}  pivot=${pivot ? pivot.join(',') : '-'}`);
  } catch (error) {
    console.log(`[${index}] ${id} ✗ ${error.message.slice(0, 180)}`);
  }
}

// ───────────── 拼 sheet
let sheetNo = 0;
for (let i = 0; i < shots.length; i += SHEET) {
  const slice = shots.slice(i, i + SHEET);
  const cellW = SIZE;
  const cellH = Math.round(SIZE * 0.72);
  const W = cellW * VIEWS.length;
  const H = (cellH + 18) * slice.length;
  const buf = Buffer.alloc(W * H * 4);
  for (let p = 0; p < W * H; p += 1) { buf[p * 4] = 18; buf[p * 4 + 1] = 20; buf[p * 4 + 2] = 26; buf[p * 4 + 3] = 255; }

  slice.forEach((shot, row) => {
    VIEWS.forEach((viewName, col) => {
      const img = shot.views[viewName];
      if (!img) return;
      const scaled = scaleTo(img.data, img.width, img.height, cellW, cellH);
      blit(buf, W, H, scaled, cellW, cellH, col * cellW, row * (cellH + 18));
    });
    drawNumber(buf, W, H, shot.index, 6, row * (cellH + 18) + 5, 4);
  });

  const name = path.join(OUT, `bb_${String(sheetNo).padStart(2, '0')}.png`);
  fs.writeFileSync(name, encodePng(W, H, buf));
  fs.writeFileSync(name.replace(/\.png$/, '.json'), JSON.stringify(slice.map((s) => ({
    index: s.index, id: s.id, engineType: s.engineType, parent: s.parent, pivot: s.pivot, flags: s.flags,
  })), null, 2));
  console.log(`SHEET ${path.relative(ROOT, name)} ← ${slice.map((s) => s.id).join(', ')}`);
  sheetNo += 1;
}
console.log(`完成 ${shots.length} 台`);
