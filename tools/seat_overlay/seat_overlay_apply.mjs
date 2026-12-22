#!/usr/bin/env node
/**
 * 把座位级 HUD 覆盖贴图写到每个座位自己的 OverlayTexture 字段：
 *   Seats[i].OverlayTexture（多座位数组）或 Seats.OverlayTexture（单人载具的单个对象）
 *
 * 旧版的 EngineInfo.SeatOverlays 会先搬回对应座位，再删除 SeatOverlays；
 * 若 EngineInfo 因此变空，也会一并删除。
 *
 * 游戏侧规则（已定稿）：**只有写了 OverlayTexture 的座位才显示叠层，不写 = 没有**，没有默认规则。
 * 本脚本只做"一次性批量初始化"，默认不会按武器位自动分配；
 * 只有显式加 --defaults 才会把「第 1 武器位 → normalcroos1 / 第 2 武器位 → testcroos2」补上。
 *
 * 历史迁移：
 *   1. 保留原硬编码瞄具，开放式车载机枪位不自动补遮罩。
 *   2. 其余载具用 --defaults 按武器位写过。
 *   3. fav_a / sx1 → 座位 2 写 "" 显式关闭。
 *
 * 飞行载具（EngineType 为 Aircraft / Helicopter / AirShip / Drone，或 Type / HudType 为飞行器）
 * 默认不生成覆盖贴图：手动配置的 OverlayTexture 会保留并正常显示；--defaults 默认跳过飞行载具，
 * 只有显式加 --include-flight 才会把默认贴图也生成到飞行载具。
 *
 * 兼容两种 Seats 写法：数组（多座位）与单个对象（单人载具，视为 0 号座位）。
 * 只做"文本插入/删除"，不重新序列化，保留原文件的缩进 / 冒号风格 / 换行符 / 键顺序。
 *
 * 用法：
 *   node tools/seat_overlay/seat_overlay_apply.mjs                     # 迁移旧 SeatOverlays + 只补显式表
 *   node tools/seat_overlay/seat_overlay_apply.mjs --defaults                 # 额外按武器位自动分配（默认跳过飞行载具）
 *   node tools/seat_overlay/seat_overlay_apply.mjs --defaults --include-flight # 显式允许为飞行载具生成默认贴图
 *   node tools/seat_overlay/seat_overlay_apply.mjs --dry-run [--defaults] [--include-flight]
 */
import fs from 'node:fs';
import path from 'node:path';
import { isOpenMachineGunSeat } from './open_machine_gun.mjs';

const ROOT = path.resolve(import.meta.dirname, '..', '..');
const DATA_DIR = path.join(ROOT, 'src/main/resources/data/dragonrise_reforge/sbw/vehicles');
const REPORT = path.join(ROOT, 'tools/seat_overlay/seat_overlay_report.md');

const DRY = process.argv.includes('--dry-run');
const DEFAULTS = process.argv.includes('--defaults');
const INCLUDE_FLIGHT = process.argv.includes('--include-flight');

const HUD = 'dragonrise_reforge:textures/overlay/vehicle/hud/';
const NORMAL = HUD + 'normalcroos1.png';   // 第一个武器操作位
const TEST2 = HUD + 'testcroos2.png';      // 第二个武器操作位

/** 已贴图载具：保持原样（值抄自对应 Entity 的 getBackgroundTexture()） */
const LEGACY = {
  'dragonrise_reforge:ztz99a': { turret: 'testcroos3.png' },
  'dragonrise_reforge:t80': { seats: { 0: 'testcroos1.png' } },
  'dragonrise_reforge:m113': { seats: { 0: 'testcroos2.png' } },
  'dragonrise_reforge:m4a2_105': { seats: { 0: 'testcroos2.png', 1: 'shermancroos.png' } },
  'dragonrise_reforge:pak40': { seats: { 1: 'zf3x8.png' } },
};

/** 明确不要贴图的载具 */
const NO_OVERLAY = new Set(['dragonrise_reforge:fav_a', 'dragonrise_reforge:sx1']);

const FIELD = 'OverlayTexture';
const LEGACY_FIELD = 'SeatOverlays';
const ALIASES = ['OverlayTexture', 'overlay_texture', 'OverlayTex', 'BackgroundOverlay', 'Overlay'];

const FLIGHT_ENGINE_TYPES = new Set(['Aircraft', 'Helicopter', 'AirShip', 'Drone']);
const FLIGHT_VEHICLE_TYPES = new Set(['Airplane', 'Helicopter', 'AirShip']);
const FLIGHT_HUD_TYPES = new Set(['@Aircraft', '@Helicopter']);

function isFlightVehicle(json) {
  return FLIGHT_ENGINE_TYPES.has(json?.EngineType)
      || FLIGHT_VEHICLE_TYPES.has(json?.Type)
      || FLIGHT_HUD_TYPES.has(json?.HudType);
}

// ---------------------------------------------------------------- 文本扫描工具

function readString(t, i) {
  // t[i] === '"'；返回 [值, 结束引号之后的下标]
  let j = i + 1;
  let out = '';
  while (j < t.length) {
    const c = t[j];
    if (c === '\\') { out += t[j] + t[j + 1]; j += 2; continue; }
    if (c === '"') return [out, j + 1];
    out += c; j++;
  }
  throw new Error('未闭合的字符串');
}

function skipWs(t, i) { while (i < t.length && /\s/.test(t[i])) i++; return i; }

function matchBracket(t, i, open, close) {
  let depth = 0;
  let j = i;
  while (j < t.length) {
    const c = t[j];
    if (c === '"') { const [, end] = readString(t, j); j = end; continue; }
    if (c === open) depth++;
    else if (c === close) { depth--; if (depth === 0) return j; }
    j++;
  }
  return -1;
}

function skipValue(t, i) {
  const c = t[i];
  if (c === '{') return matchBracket(t, i, '{', '}') + 1;
  if (c === '[') return matchBracket(t, i, '[', ']') + 1;
  if (c === '"') return readString(t, i)[1];
  let j = i;
  while (j < t.length && !',}] \t\r\n'.includes(t[j])) j++;
  return j;
}

/** 对象内每个顶层键的 {name, keyStart, valueStart, valueEnd, indent, sep, lineStart} */
function topLevelKeys(t, start, end) {
  const keys = [];
  let i = start + 1;
  while (i < end) {
    const c = t[i];
    if (c === '"') {
      const keyStart = i;
      const [name, after] = readString(t, i);
      const k = skipWs(t, after);
      if (t[k] !== ':') { i = after; continue; }

      let p = k + 1;
      let sepWs = '';
      while (t[p] === ' ' || t[p] === '\t') { sepWs += t[p]; p++; }

      const valueStart = skipWs(t, k + 1);
      const valueEnd = skipValue(t, valueStart);
      const lineStart = t.lastIndexOf('\n', keyStart - 1) + 1;
      const prefix = t.slice(lineStart, keyStart);
      keys.push({
        name,
        keyStart,
        valueStart,
        valueEnd,
        sep: ':' + sepWs,
        lineStart,
        indent: /^[ \t]*$/.test(prefix) ? prefix : null,
      });

      i = valueEnd;
      continue;
    }
    if (c === '{') { i = matchBracket(t, i, '{', '}') + 1; continue; }
    if (c === '[') { i = matchBracket(t, i, '[', ']') + 1; continue; }
    i++;
  }
  return keys;
}

function objectRanges(t, arrStart, arrEnd) {
  const ranges = [];
  let i = arrStart + 1;
  while (i < arrEnd) {
    i = skipWs(t, i);
    if (i >= arrEnd || t[i] === ']') break;
    if (t[i] === '{') {
      const end = matchBracket(t, i, '{', '}');
      ranges.push({ start: i, end });
      i = skipWs(t, end + 1);
    } else {
      i = skipWs(t, skipValue(t, i));
    }
    if (t[i] === ',') { i++; continue; }
    if (t[i] === ']') break;
    break;
  }
  return ranges;
}

function seatRanges(t) {
  const rootStart = skipWs(t, 0);
  const rootEnd = matchBracket(t, rootStart, '{', '}');
  const rootKeys = topLevelKeys(t, rootStart, rootEnd);
  const seatsKey = rootKeys.find((k) => k.name === 'Seats') || rootKeys.find((k) => k.name === 'seats');
  if (!seatsKey) return null;
  if (t[seatsKey.valueStart] === '{') return [{ start: seatsKey.valueStart, end: seatsKey.valueEnd - 1 }];
  if (t[seatsKey.valueStart] === '[') return objectRanges(t, seatsKey.valueStart, seatsKey.valueEnd - 1);
  return null;
}

function insertPropertyEdit(t, range, key, value) {
  const keys = topLevelKeys(t, range.start, range.end);
  const keyText = JSON.stringify(key);
  const valueText = JSON.stringify(value);
  if (keys.length === 0) {
    const eol = t.includes('\r\n') ? '\r\n' : '\n';
    const lineStart = t.lastIndexOf('\n', range.start - 1) + 1;
    const parentIndent = t.slice(lineStart, range.start).match(/^[ \t]*/)[0];
    return {
      start: range.start + 1,
      end: range.start + 1,
      text: eol + parentIndent + '  ' + keyText + ': ' + valueText + eol + parentIndent,
    };
  }
  const anchor = keys.find((k) => k.name === 'CameraPos')
      || keys.find((k) => k.name === 'HidePassenger')
      || keys[keys.length - 1];
  if (anchor.indent !== null) {
    const nl = t.lastIndexOf('\n', anchor.keyStart);
    const eol = nl > 0 && t[nl - 1] === '\r' ? '\r\n' : '\n';
    const sep = anchor.sep || ': ';
    return {
      start: anchor.valueEnd,
      end: anchor.valueEnd,
      text: ',' + eol + anchor.indent + keyText + sep + valueText,
    };
  }
  return {
    start: anchor.valueEnd,
    end: anchor.valueEnd,
    text: ', ' + keyText + (anchor.sep || ': ') + valueText,
  };
}

function removePropertyEdit(t, objectStart, objectEnd, name) {
  const keys = topLevelKeys(t, objectStart, objectEnd);
  const index = keys.findIndex((k) => k.name === name);
  if (index < 0) return null;
  const prop = keys[index];
  if (index < keys.length - 1) {
    return { start: prop.keyStart, end: keys[index + 1].keyStart, text: '' };
  }
  if (index > 0) {
    return { start: keys[index - 1].valueEnd, end: prop.valueEnd, text: '' };
  }
  return { start: prop.keyStart, end: prop.valueEnd, text: '' };
}

function applyEdits(text, edits) {
  const sorted = [...edits].sort((a, b) => b.start - a.start || b.end - a.end);
  let out = text;
  let floor = Infinity;
  for (const edit of sorted) {
    if (edit.end > floor) throw new Error('重叠的文本修改区间');
    out = out.slice(0, edit.start) + edit.text + out.slice(edit.end);
    floor = edit.start;
  }
  return out;
}

// ---------------------------------------------------------------- 规则

function overlayOf(seat) {
  for (const key of ALIASES) if (typeof seat?.[key] === 'string') return seat[key];
  return undefined;
}

/** 把 Seats 归一成数组（单个对象 = 0 号座位） */
function normalizeSeats(raw) {
  if (Array.isArray(raw)) return raw;
  if (raw && typeof raw === 'object') return [raw];
  return null;
}

function weaponsOf(seat) {
  const w = seat?.Weapons ?? seat?.weapons;
  return Array.isArray(w) ? w : [];
}

/** 该载具每个座位要写的值（未出现在表里的座位 = 不写字段）；fileId 与 JSON 的 ID 字段都参与匹配 */
function planFor(id, seats, fileId) {
  const plan = new Map();
  const ids = [fileId, id];

  if (ids.some((x) => NO_OVERLAY.has(x))) {
    seats.forEach((s, i) => { if (weaponsOf(s).length > 0) plan.set(i, ''); });
    return plan;
  }

  const legacy = ids.map((x) => LEGACY[x]).find(Boolean);
  if (legacy) {
    if (legacy.turret) {
      const turretSeat = Number.isInteger(seats.turretControllerIndex) ? seats.turretControllerIndex : 0;
      if (turretSeat < seats.length) plan.set(turretSeat, HUD + legacy.turret);
    }
    for (const [seatStr, file] of Object.entries(legacy.seats ?? {})) {
      const seat = Number(seatStr);
      if (seat < seats.length) plan.set(seat, HUD + file);
    }
    return plan;
  }

  const weaponSeats = seats.map((s, i) => (weaponsOf(s).length > 0 ? i : -1)).filter((i) => i >= 0);
  if (!DEFAULTS) return plan;
  if (weaponSeats.length > 0) plan.set(weaponSeats[0], NORMAL);
  if (weaponSeats.length > 1) plan.set(weaponSeats[1], TEST2);
  return plan;
}

function equalJson(a, b) {
  if (a === b) return true;
  if (typeof a !== typeof b || a === null || b === null) return false;
  if (Array.isArray(a) || Array.isArray(b)) {
    if (!Array.isArray(a) || !Array.isArray(b) || a.length !== b.length) return false;
    return a.every((v, i) => equalJson(v, b[i]));
  }
  if (typeof a === 'object') {
    const ka = Object.keys(a);
    const kb = Object.keys(b);
    if (ka.length !== kb.length) return false;
    return ka.every((k) => Object.hasOwn(b, k) && equalJson(a[k], b[k]));
  }
  return false;
}

// ---------------------------------------------------------------- 主流程

const files = fs.readdirSync(DATA_DIR).filter((f) => f.endsWith('.json')).sort();
const report = [];
let changedFiles = 0;
let migratedSeats = 0;
let insertedSeats = 0;
let skippedSeats = 0;
const problems = [];

for (const file of files) {
  const full = path.join(DATA_DIR, file);
  const original = fs.readFileSync(full, 'utf8');
  let json;
  try {
    json = JSON.parse(original);
  } catch (e) {
    problems.push(file + ': JSON 解析失败（' + e.message + '）');
    continue;
  }

  const seatList = normalizeSeats(json.Seats ?? json.seats);
  if (!seatList || seatList.length === 0) {
    report.push('- ' + file + '：无 Seats，跳过');
    continue;
  }

  const fileId = 'dragonrise_reforge:' + file.replace(/\.json$/, '');
  const id = typeof json.ID === 'string' ? json.ID : fileId;
  if (id !== fileId) report.push('- ' + file + '：ID=' + id + '（与文件名不同，按 ID 记账）');

  const primary = seatList.findIndex((seat) => seat?.Turrets?.includes('main'));
  seatList.turretControllerIndex = primary >= 0 ? primary : (json.TurretControllerIndex ?? 0);

  const flight = isFlightVehicle(json);
  const additions = new Map();
  let removeSeatOverlays = false;
  let removeEmptyEngineInfo = false;
  let fileProblem = false;

  const engineInfo = json.EngineInfo && typeof json.EngineInfo === 'object' && !Array.isArray(json.EngineInfo)
      ? json.EngineInfo : null;
  if (engineInfo && Object.hasOwn(engineInfo, LEGACY_FIELD)) {
    const legacy = engineInfo[LEGACY_FIELD];
    if (!legacy || typeof legacy !== 'object' || Array.isArray(legacy)) {
      problems.push(file + ': EngineInfo.SeatOverlays 必须是对象');
      fileProblem = true;
    } else {
      const valid = [];
      for (const [key, value] of Object.entries(legacy)) {
        const index = Number(key);
        if (!/^(0|[1-9]\d*)$/.test(key) || index >= seatList.length || typeof value !== 'string') {
          problems.push(file + ': EngineInfo.SeatOverlays[' + key + '] 座位号或取值无效');
          fileProblem = true;
          continue;
        }
        valid.push([index, value]);
      }
      if (!fileProblem) {
        removeSeatOverlays = true;
        removeEmptyEngineInfo = Object.keys(engineInfo).every((k) => k === LEGACY_FIELD);
        for (const [index, value] of valid) {
          if (overlayOf(seatList[index]) !== undefined) {
            report.push('- ' + file + ' 座位 ' + index + '：已有 OverlayTexture，忽略旧 SeatOverlays');
            skippedSeats++;
            continue;
          }
          additions.set(index, value);
          migratedSeats++;
          report.push('- ' + file + ' 座位 ' + index + '：SeatOverlays → OverlayTexture = '
              + (value === '' ? '(关闭)' : value.replace(HUD, '')));
        }
      }
    }
  }
  if (fileProblem) continue;

  if (!flight || INCLUDE_FLIGHT) {
    const plan = planFor(id, seatList, fileId);
    for (const [index, value] of plan) {
      if (!seatList[index]) {
        problems.push(file + ' 座位 ' + index + ' 不存在');
        continue;
      }
      if (value && isOpenMachineGunSeat(json, seatList[index])) continue;
      if (overlayOf(seatList[index]) !== undefined) {
        skippedSeats++;
        continue;
      }
      if (additions.has(index)) continue;
      additions.set(index, value);
      insertedSeats++;
      report.push('- ' + file + ' 座位 ' + index + ' → OverlayTexture = ' + (value === '' ? '(关闭)' : value.replace(HUD, '')));
    }
  }

  if (!removeSeatOverlays && additions.size === 0) continue;

  const rootStart = skipWs(original, 0);
  const rootEnd = matchBracket(original, rootStart, '{', '}');
  const ranges = seatRanges(original);
  if (!ranges || ranges.length !== seatList.length) {
    problems.push(file + ': 文本扫描到的座位数与 JSON 不一致（' + (ranges ? ranges.length : 'null') + ' ≠ ' + seatList.length + '）');
    continue;
  }

  const edits = [];
  if (removeSeatOverlays) {
    if (removeEmptyEngineInfo) {
      edits.push(removePropertyEdit(original, rootStart, rootEnd, 'EngineInfo'));
    } else {
      const rootKeys = topLevelKeys(original, rootStart, rootEnd);
      const engineKey = rootKeys.find((k) => k.name === 'EngineInfo');
      if (!engineKey) {
        problems.push(file + ': 找不到 EngineInfo，无法移除 SeatOverlays');
        continue;
      }
      edits.push(removePropertyEdit(original, engineKey.valueStart, engineKey.valueEnd - 1, LEGACY_FIELD));
    }
  }
  for (const [index, value] of additions) {
    const range = ranges[index];
    if (!range) {
      problems.push(file + ' 座位 ' + index + ' 不存在');
      continue;
    }
    const existingKeys = topLevelKeys(original, range.start, range.end);
    if (existingKeys.some((k) => ALIASES.includes(k.name))) {
      problems.push(file + ' 座位 ' + index + ' 已存在贴图字段，跳过插入');
      continue;
    }
    const edit = insertPropertyEdit(original, range, FIELD, value);
    if (!edit) {
      problems.push(file + ' 座位 ' + index + ' 无法生成插入区间');
      continue;
    }
    edits.push(edit);
  }
  let updated;
  try {
    updated = applyEdits(original, edits);
  } catch (e) {
    problems.push(file + ': ' + e.message);
    continue;
  }

  let check;
  try {
    check = JSON.parse(updated);
  } catch (e) {
    problems.push(file + ': 修改后 JSON 非法（' + e.message + '），已跳过');
    continue;
  }
  const after = normalizeSeats(check.Seats ?? check.seats);
  if (!after || after.length !== seatList.length) {
    problems.push(file + ': 座位数 ' + seatList.length + ' → ' + (after ? after.length : 'null') + '，已跳过');
    continue;
  }

  const expected = JSON.parse(original);
  const expSeats = normalizeSeats(expected.Seats ?? expected.seats);
  if (removeSeatOverlays) {
    const legacy = expected.EngineInfo[LEGACY_FIELD];
    for (const [key, value] of Object.entries(legacy)) {
      const index = Number(key);
      if (overlayOf(expSeats[index]) === undefined) expSeats[index].OverlayTexture = value;
    }
    if (removeEmptyEngineInfo) delete expected.EngineInfo;
    else delete expected.EngineInfo[LEGACY_FIELD];
  }
  for (const [index, value] of additions) {
    if (overlayOf(expSeats[index]) === undefined) expSeats[index].OverlayTexture = value;
  }
  if (!equalJson(check, expected)) {
    problems.push(file + ': 修改结果与预期不一致，已跳过');
    continue;
  }

  if (!DRY) {
    if (fs.readFileSync(full, 'utf8') !== original) {
      problems.push(file + ': 文件在处理期间被修改，已跳过写入');
      continue;
    }
    fs.writeFileSync(full, updated, 'utf8');
  }
  changedFiles++;
}

// ---------------------------------------------------------------- 报告

// 读回磁盘上的最终状态（不管本次是否改动），便于核对
const finalState = [];
for (const file of files) {
  let json;
  try {
    json = JSON.parse(fs.readFileSync(path.join(DATA_DIR, file), 'utf8'));
  } catch {
    continue;
  }
  const seatList = normalizeSeats(json.Seats ?? json.seats);
  if (!seatList) continue;
  const hits = [];
  seatList.forEach((s, i) => {
    const v = overlayOf(s);
    if (typeof v === 'string') hits.push('#' + i + ' → ' + (v === '' ? '(关闭)' : v.replace(HUD, '')));
  });
  if (hits.length) finalState.push('- ' + file + '：' + hits.join('；'));
}

const head = [
  '# 座位 HUD 覆盖贴图（Seats[i].OverlayTexture）写入报告',
  '',
  '- 模式：' + (DRY ? 'dry-run（未写盘）' : '已写入') + (DEFAULTS ? '，--defaults（按武器位自动分配）' : '，仅显式表（不自动分配）') + (INCLUDE_FLIGHT ? '，--include-flight（允许为飞行载具生成）' : ''),
  '- 处理目录：src/main/resources/data/dragonrise_reforge/sbw/vehicles',
  '- 总文件：' + files.length + '；本轮改动文件：' + changedFiles + '；本轮迁移旧 SeatOverlays：' + migratedSeats + '；本轮新增座位：' + insertedSeats + '；已存在跳过：' + skippedSeats,
  '- 游戏侧规则：**写了字段才显示；不写 = 没有**（无默认规则，新载具必须手填）',
  '- 飞行载具规则：允许手动配置 OverlayTexture；默认生成（含 --defaults）跳过 Aircraft / Helicopter / AirShip / Drone' + (INCLUDE_FLIGHT ? '；本次已显式指定 --include-flight' : ''),
  '- 使用 --defaults 时，第 1 武器位分配 normalcroos1.png，第 2 武器位分配 testcroos2.png。开放式车载机枪位跳过分配。',
  '- 已贴图载具（贴图写在座位自身的 OverlayTexture 字段）：' + Object.keys(LEGACY).join('、'),
  '- 不使用贴图：' + [...NO_OVERLAY].join('、'),
  '',
  problems.length ? '## 需要人工确认' : '## 结果',
  '',
  ...problems.map((p) => '- ⚠ ' + p),
  '',
  '## 明细',
  '',
  ...report,
  '',
  '## 最终状态（读回 JSON：' + finalState.length + ' 辆载具带字段）',
  '',
  ...finalState,
  '',
].join('\n');

if (!DRY) fs.writeFileSync(REPORT, head, 'utf8');

console.log('文件 ' + files.length + ' / 改动 ' + changedFiles + ' / 迁移 ' + migratedSeats + ' / 新增 ' + insertedSeats + ' / 跳过 ' + skippedSeats + ' / 问题 ' + problems.length);
if (problems.length) problems.forEach((p) => console.log('  ⚠ ' + p));
if (!DRY) console.log('报告：' + path.relative(ROOT, REPORT));
if (problems.length) process.exitCode = 1;

