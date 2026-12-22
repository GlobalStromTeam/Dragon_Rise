#!/usr/bin/env node
/**
 * 地面载具引擎音效审计 / 补齐工具（Dragonrise ReForge 1.20.1）
 *
 *   node tools/vehicle_engine_audio_audit.mjs            # 只审计，打印报告
 *   node tools/vehicle_engine_audio_audit.mjs --fix      # 按分档表写入缺省的 EngineSoundVolume
 *   node tools/vehicle_engine_audio_audit.mjs --report build/vehicle_engine_audio/report.md
 *
 * 规则（与 §方案 0 一致）：
 *  - 只处理 EngineType ∈ {Track, Wheel} 的地面载具；
 *  - 统计 EngineInfo.EngineAudio 及旧版根配置。新路径优先，旧路径只兼容读取。
 *  - 缺 EngineSound 的（如牵引炮位）单独列出来，不自动补音效；
 *  - 缺 EngineInfo.EngineSoundVolume 的按「传动类型 × 质量」分档补，写法是文本插入，
 *    不重排 JSON、不动其它字段，diff 只有一行。
 *
 * 文本插入的位置固定在 "\"EngineInfo\": {" 之后，因此必然落在对象首字段，
 * 逗号合法；原文件若已有 EngineSoundVolume 一律跳过（--fix 幂等）。
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const VEHICLE_DIR = path.join(ROOT, 'src/main/resources/data/dragonrise_reforge/sbw/vehicles');

/** 分档表：[质量上限(吨), 音量]，从轻到重 */
const VOLUME_TABLE = {
  Track: [
    [20, 0.55],
    [45, 0.65],
    [Infinity, 0.78],
  ],
  Wheel: [
    [8, 0.45],
    [15, 0.55],
    [Infinity, 0.65],
  ],
};

const pickVolume = (engineType, mass) => {
  const table = VOLUME_TABLE[engineType];
  if (!table) return null;
  const m = Number.isFinite(mass) ? mass : 20; // 缺 Mass 按中位处理
  for (const [max, v] of table) if (m < max) return v;
  return table[table.length - 1][1];
};

const args = process.argv.slice(2);
const FIX = args.includes('--fix');
const reportIdx = args.indexOf('--report');
const reportPath = reportIdx >= 0 ? args[reportIdx + 1] : null;

/**
 * 在 "EngineInfo": { 之后插入 EngineSoundVolume，保持原文件缩进/换行风格。
 * 兼容 2 空格与 PowerShell ConvertTo-Json 的 4 空格 + 双空格冒号写法。
 * 返回新文本；定位失败返回 null。
 */
function insertVolume(text, value) {
  const match = /^([ \t]*)"EngineInfo"[ \t]*:[ \t]*\{[ \t]*(\r?\n)/m.exec(text);
  if (!match) return null;

  const nl = match[2];
  const bodyStart = match.index + match[0].length;
  const firstLine = text.slice(bodyStart).split(/\r?\n/, 1)[0];
  const isEmptyObject = firstLine.trim().startsWith('}');
  const innerIndent = isEmptyObject
    ? match[1] + '  '
    : (firstLine.match(/^[ \t]*/) || [''])[0] || match[1] + '  ';

  const line = innerIndent + '"EngineSoundVolume": ' + value + (isEmptyObject ? '' : ',') + nl;
  return text.slice(0, bodyStart) + line + text.slice(bodyStart);
}

const object = (value) => value && typeof value === 'object' && !Array.isArray(value) ? value : null;
const audioBlock = (obj) => object(obj?.EngineAudio ?? obj?.engine_audio);

const files = fs.readdirSync(VEHICLE_DIR).filter((f) => f.endsWith('.json')).sort();
const rows = [];

for (const file of files) {
  const abs = path.join(VEHICLE_DIR, file);
  const text = fs.readFileSync(abs, 'utf8');
  let data;
  try {
    data = JSON.parse(text);
  } catch (e) {
    rows.push({ file, error: 'JSON 解析失败: ' + e.message });
    continue;
  }
  const engineType = data.EngineType ?? data.engine_type;
  if (engineType !== 'Track' && engineType !== 'Wheel') continue;

  const info = object(data.EngineInfo ?? data.engine_info);
  const nested = audioBlock(info);
  const legacy = audioBlock(data);
  const audio = nested ?? legacy;
  const hasVolume = info != null && Object.prototype.hasOwnProperty.call(info, 'EngineSoundVolume');
  const row = {
    file,
    engineType,
    mass: typeof data.Mass === 'number' ? data.Mass : null,
    engineSound: data.EngineSound ?? null,
    profile: nested ? 'EngineInfo.EngineAudio' : legacy ? 'EngineAudio' : null,
    hasLegacy: legacy != null,
    overrideSound: audio?.sound ?? audio?.Sound ?? null,
    volume: hasVolume ? info.EngineSoundVolume : null,
    target: hasVolume ? null : pickVolume(engineType, data.Mass),
    fixed: false,
  };

  if (FIX && !hasVolume && info != null && row.target != null) {
    const patched = insertVolume(text, row.target);
    if (patched != null) {
      JSON.parse(patched); // 插入后必须仍是合法 JSON
      fs.writeFileSync(abs, patched, 'utf8');
      row.fixed = true;
      row.volume = row.target;
    }
  }

  rows.push(row);
}

const grounds = rows.filter((r) => !r.error);
const profiles = grounds.filter((r) => r.profile);
const legacy = grounds.filter((r) => r.hasLegacy);
const missingSound = grounds.filter((r) => !r.engineSound);
const missingVolume = grounds.filter((r) => r.volume === null);
const fixed = grounds.filter((r) => r.fixed);

const lines = [];
lines.push('# 地面载具引擎音效审计');
lines.push('');
lines.push('模式：' + (FIX ? '--fix（已写入）' : '审计'));
lines.push('');
lines.push('| 指标 | 数值 |');
lines.push('|---|---:|');
lines.push('| 地面载具（Track + Wheel） | ' + grounds.length + ' |');
lines.push('| 自定义换挡与音效参数 | ' + profiles.length + ' |');
lines.push('| 使用 EngineInfo.EngineAudio | ' + profiles.filter((r) => r.profile === 'EngineInfo.EngineAudio').length + ' |');
lines.push('| 含旧版根字段，需迁移 | ' + legacy.length + ' |');
lines.push('| 覆盖循环音效 | ' + profiles.filter((r) => r.overrideSound).length + ' |');
lines.push('| 缺 EngineSound | ' + missingSound.length + ' |');
lines.push('| 缺 EngineSoundVolume（审计前） | ' + (missingVolume.length + fixed.length) + ' |');
lines.push('| 本次写入 | ' + fixed.length + ' |');
lines.push('');
if (legacy.length) {
  lines.push('## 旧版根字段');
  lines.push('');
  lines.push('SBW 0.8.10 要求将根字段移入 EngineInfo。两个位置都有配置时优先读取嵌套对象。');
  lines.push('');
  for (const r of legacy) lines.push('- ' + r.file + ' 使用 ' + r.profile);
  lines.push('');
}
if (missingSound.length) {
  lines.push('## 缺 EngineSound（不自动补，需人工定音效）');
  lines.push('');
  lines.push('| 文件 | 类型 | 质量 |');
  lines.push('|---|---|---:|');
  for (const r of missingSound) lines.push('| ' + r.file + ' | ' + r.engineType + ' | ' + (r.mass ?? '-') + ' |');
  lines.push('');
}
if (fixed.length) {
  lines.push('## 本次写入的 EngineSoundVolume');
  lines.push('');
  lines.push('| 文件 | 类型 | 质量 | 音量 | 音效 |');
  lines.push('|---|---|---:|---:|---|');
  for (const r of fixed) {
    lines.push('| ' + r.file + ' | ' + r.engineType + ' | ' + (r.mass ?? '-') + ' | ' + r.target + ' | ' + (r.overrideSound ?? r.engineSound ?? '-') + ' |');
  }
  lines.push('');
}
if (missingVolume.length && !FIX) {
  lines.push('## 待补 EngineSoundVolume');
  lines.push('');
  lines.push('| 文件 | 类型 | 质量 | 建议值 |');
  lines.push('|---|---|---:|---:|');
  for (const r of missingVolume) {
    lines.push('| ' + r.file + ' | ' + r.engineType + ' | ' + (r.mass ?? '-') + ' | ' + r.target + ' |');
  }
  lines.push('');
}
const errs = rows.filter((r) => r.error);
if (errs.length) {
  lines.push('## 解析失败');
  lines.push('');
  for (const r of errs) lines.push('- ' + r.file + ': ' + r.error);
  lines.push('');
}

const out = lines.join('\n');
if (reportPath) {
  const abs = path.join(ROOT, reportPath);
  fs.mkdirSync(path.dirname(abs), { recursive: true });
  fs.writeFileSync(abs, out, 'utf8');
  console.log('报告已写入 ' + reportPath);
} else {
  console.log(out);
}
