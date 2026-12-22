#!/usr/bin/env node
/**
 * EngineSmoke_* 骨骼自动布点工具（Dragon_Rise 1.20.1 Forge）
 *
 *   node tools/enginesmoke_place.mjs --scan                    只出计划，不写文件
 *   node tools/enginesmoke_place.mjs --apply                   写骨骼（已有 EngineSmoke 的跳过）
 *   node tools/enginesmoke_place.mjs --apply --only=t80b,m1a2sepv2
 *
 * ── 坐标约定 ────────────────────────────────────────────────────────────────
 *   vehicle json 空间(格)  --(×16, z 反号)-->  geo / Blockbench 空间(像素)
 *     gx = jx*16      gy = jy*16      gz = -jz*16
 *   反过来 geo → json：j = (gx/16, gy/16, -gz/16)
 *   （已用 120 台载具的 TurretPos 与 geo turret 骨骼 pivot 逐个核对）
 *
 * ── 识别排气口的规则 ────────────────────────────────────────────────────────
 *   唯一"发动机在哪"的权威数据是 vehicle json 的 OBB（Part = MainEngine，缺了退到 *Engine*）。
 *   geo 里没有任何叫 exhaust 的东西，排气口高度只能从几何推：
 *
 *   R1  地面载具（Track / Wheel / 未标 / WheelChair）：
 *       ① 取水平投影覆盖发动机盒的"面板"立方体（宽≥3px，滤掉天线/把手）
 *       ② 顶面高度落在 [盒顶-4px, 盒顶+26px] 窗口内
 *       ③ 排除落在炮塔 OBB 投影里的（有些模型把炮塔几何挂在车体骨骼下，靠骨骼名排不掉）
 *       ④ 剩下最高的那块板 = 发动机舱盖 → 发射点 = (盒中心 x, 盖顶+1px, 盒中心 z)
 *   R2  喷气机（EngineType=Aircraft 且没有螺旋桨骨骼）：喷口在机尾 → z = 模型最后缘-2px
 *   R2b 螺旋桨飞机：排气在机头 → z = 模型最前缘+2px
 *   R1b 直升机 / 飞艇 / 舰船：同 R1，窗口收紧到 +16px（避免抓到旋翼/桅杆）
 *
 *   一个发动机盒产出一根骨骼（左右双发/双盒 → EngineSmoke_1 / EngineSmoke_2）。
 *   父骨骼优先 body → base → hull → chassis → root（跟车体走，不跟炮塔）。
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..');
const RES = path.join(ROOT, 'src', 'main', 'resources');
const BONE_PREFIX = 'EngineSmoke_';

const argv = process.argv.slice(2);
const APPLY = argv.includes('--apply');
const onlyArg = argv.find((a) => a.startsWith('--only='));
const ONLY = onlyArg ? new Set(onlyArg.slice('--only='.length).split(',').map((s) => s.trim()).filter(Boolean)) : null;

const r2 = (v) => Math.round(v * 100) / 100;

// ─────────────────────────── 以下三个正则决定"哪些立方体不能当舱盖"

/** OBB 可视化 / 碰撞盒 / 座位 / 假体 */
const HELPER_BONE = /obb|collision|hitbox|watermask|_dogtag|^dummy|^flare|^laser|^seat|^trigger|^root$|^base$/i;
/** 会动会转的部件：螺旋桨、旋翼、轮、履带、舱门、天线 */
const MOVING_BONE = /^move_|propell|prop$|rotor|blade|wheel|track|suspension|door|hatch|mirror|antenna|mast|wiper/i;
/** 炮塔/武器子树（沿父级链判断；模型里骨头名常是 bone2/deco 这种无语义名） */
const WEAPON_BONE = /turret|barrel|cannon|mantlet|weaponstation|weapon|^gun$|^mg$|^m2|^mk19|^atgm|^missile|^launcher|^sight/i;

const AIR_JET = /aircraft|airplane|plane|jet/i;
const AIR_ROTOR = /helicopter|rotor|airship|ship/i;
const NO_ENGINE_TYPE = /^fixed$/i;

// ─────────────────────────── 基础工具

function walk(dir, filter, out = []) {
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walk(full, filter, out);
    else if (filter(full)) out.push(full);
  }
  return out;
}

function geoBones(json) {
  if (Array.isArray(json['minecraft:geometry'])) return json['minecraft:geometry'][0].bones ?? [];
  const legacy = Object.keys(json).find((k) => k.startsWith('geometry.'));
  return legacy ? json[legacy].bones ?? [] : [];
}

function collectCubes(bones) {
  const out = [];
  for (const bone of bones) {
    for (const cube of bone.cubes ?? []) {
      const [ox, oy, oz] = cube.origin;
      const [sx, sy, sz] = cube.size;
      out.push({
        bone: bone.name,
        x1: Math.min(ox, ox + sx), x2: Math.max(ox, ox + sx),
        y1: Math.min(oy, oy + sy), y2: Math.max(oy, oy + sy),
        z1: Math.min(oz, oz + sz), z2: Math.max(oz, oz + sz),
      });
    }
  }
  return out;
}

function boneChain(name, parentOf) {
  const chain = [];
  let cur = name;
  let guard = 0;
  while (cur && guard++ < 32) {
    chain.push(cur);
    cur = parentOf.get(cur);
  }
  return chain;
}

const overlapArea = (a, b) =>
  Math.max(0, Math.min(a.x2, b.x2) - Math.max(a.x1, b.x1)) *
  Math.max(0, Math.min(a.z2, b.z2) - Math.max(a.z1, b.z1));

// ─────────────────────────── 载具清单 / 模型定位

function vehicleList() {
  const files = walk(path.join(RES, 'data'), (f) => f.endsWith('.json') && /[\\/]sbw[\\/]vehicles[\\/]/.test(f));
  const byId = new Map();
  for (const file of files) {
    let json;
    try {
      json = JSON.parse(fs.readFileSync(file, 'utf8'));
    } catch {
      continue;
    }
    if (!json.ID || !Array.isArray(json.OBB)) continue; // assets 下那份只是渲染壳子
    const id = String(json.ID).split(':').pop();
    const score = (j) => (j.OBB.some((o) => /engine/i.test(o.Part ?? '')) ? 2 : 0) + (j.EngineType ? 1 : 0);
    const prev = byId.get(id);
    if (!prev || score(json) > score(prev.json)) byId.set(id, { id, file, json });
  }
  return [...byId.values()].sort((a, b) => a.id.localeCompare(b.id));
}

function modelRefOf(json) {
  const list = Array.isArray(json.Models) ? json.Models : [];
  const main = list.find((m) => m && m.Model && !(m.Distance > 0));
  return main?.Model ?? list[0]?.Model ?? json.Model?.Model ?? null;
}

function resolveGeo(vehicle, json) {
  const ns = String(json.ID ?? '').includes(':') ? String(json.ID).split(':')[0] : 'dragonrise_reforge';
  const candidates = [];
  const pushRef = (ref) => {
    if (!ref) return;
    const [rns, p] = String(ref).split(':');
    candidates.push(path.join(RES, 'assets', rns, p));
  };

  pushRef(modelRefOf(json)); // data 侧通常没有 Models
  const shell = path.join(RES, 'assets', ns, 'sbw', 'vehicles', `${vehicle.id}.json`);
  if (fs.existsSync(shell)) {
    try {
      pushRef(modelRefOf(JSON.parse(fs.readFileSync(shell, 'utf8'))));
    } catch {
      /* 忽略坏的壳子 */
    }
  }
  candidates.push(path.join(RES, 'assets', ns, 'models', 'bedrock', 'vehicle', `${vehicle.id}.geo.json`)); // 命名约定
  for (const dir of fs.readdirSync(path.join(RES, 'assets'))) {
    candidates.push(path.join(RES, 'assets', dir, 'models', 'bedrock', 'vehicle', `${vehicle.id}.geo.json`));
  }

  for (const file of candidates) {
    if (file && fs.existsSync(file)) return { file, ref: path.relative(RES, file).replace(/\\/g, '/') };
  }
  return null;
}

// ─────────────────────────── 单台载具推断

function infer(vehicle) {
  const { id, json } = vehicle;
  const resolved = resolveGeo(vehicle, json);
  const engineType = String(json.EngineType ?? '');
  const out = {
    id,
    engineType: json.EngineType ?? '(未标)',
    model: resolved?.ref ?? modelRefOf(json) ?? '(无)',
    geoFile: resolved?.file ?? null,
    emitters: [],
    flags: [],
    evidence: {},
  };

  if (NO_ENGINE_TYPE.test(engineType)) {
    out.flags.push('NO_ENGINE_TYPE_FIXED'); // 固定炮座，没有发动机
    return out;
  }
  if (!resolved) {
    out.flags.push('GEO_MISSING');
    return out;
  }

  let geo;
  try {
    geo = JSON.parse(fs.readFileSync(resolved.file, 'utf8'));
  } catch (error) {
    out.flags.push('GEO_PARSE_ERROR');
    out.evidence.error = String(error.message);
    return out;
  }

  const bones = geoBones(geo);
  if (!bones.length) {
    out.flags.push('GEO_NO_BONES');
    return out;
  }
  if (bones.some((b) => String(b.name ?? '').toLowerCase().startsWith(BONE_PREFIX.toLowerCase()))) {
    out.flags.push('ALREADY_HAS_BONES');
  }

  const parentOf = new Map();
  for (const bone of bones) if (bone.parent) parentOf.set(bone.name, bone.parent);

  const cubes = collectCubes(bones).map((cube) => ({
    ...cube,
    helper: HELPER_BONE.test(cube.bone),
    moving: MOVING_BONE.test(cube.bone),
    weapon: boneChain(cube.bone, parentOf).some((n) => WEAPON_BONE.test(n)),
  }));
  const hull = cubes.filter((c) => !c.helper && !c.moving && !c.weapon);
  out.evidence.cubes = cubes.length;
  out.evidence.hullCubes = hull.length;
  out.evidence.hasPropeller = bones.some((b) => /propell|^prop$|prop$/i.test(String(b.name ?? '')));

  const bounds = cubes.reduce(
    (a, c) => ({
      x1: Math.min(a.x1, c.x1), x2: Math.max(a.x2, c.x2),
      y1: Math.min(a.y1, c.y1), y2: Math.max(a.y2, c.y2),
      z1: Math.min(a.z1, c.z1), z2: Math.max(a.z2, c.z2),
    }),
    { x1: Infinity, x2: -Infinity, y1: Infinity, y2: -Infinity, z1: Infinity, z2: -Infinity },
  );
  out.evidence.bounds = {
    x1: r2(bounds.x1), x2: r2(bounds.x2), y1: r2(bounds.y1), y2: r2(bounds.y2), z1: r2(bounds.z1), z2: r2(bounds.z2),
  };

  // 炮塔排除区（Turret OBB 的水平投影，json → geo）
  const turretRects = (json.OBB ?? [])
    .filter((o) => o.Part === 'Turret' && Array.isArray(o.Position) && Array.isArray(o.Size))
    .map((o) => ({
      x1: o.Position[0] * 16 - (o.Size[0] * 16) / 2,
      x2: o.Position[0] * 16 + (o.Size[0] * 16) / 2,
      z1: -o.Position[2] * 16 - (o.Size[2] * 16) / 2,
      z2: -o.Position[2] * 16 + (o.Size[2] * 16) / 2,
    }));
  out.evidence.turretRects = turretRects.map((r) => ({ x1: r2(r.x1), x2: r2(r.x2), z1: r2(r.z1), z2: r2(r.z2) }));
  const insideTurret = (cube) => {
    const area = Math.max(0.01, (cube.x2 - cube.x1) * (cube.z2 - cube.z1));
    return turretRects.some((rect) => overlapArea(cube, rect) >= area * 0.5);
  };

  // 发动机盒
  let engines = (json.OBB ?? []).filter((o) => o.Part === 'MainEngine');
  if (!engines.length) {
    engines = (json.OBB ?? []).filter((o) => /engine/i.test(o.Part ?? ''));
    if (engines.length) out.flags.push('USED_SUB_ENGINE');
  }
  if (!engines.length) {
    out.flags.push('NO_MAIN_ENGINE_OBB');
    return out;
  }
  out.evidence.engines = engines.map((e) => ({
    part: e.Part,
    jsonPos: e.Position,
    jsonSize: e.Size,
    geoCenter: { x: r2(e.Position[0] * 16), y: r2(e.Position[1] * 16), z: r2(-e.Position[2] * 16) },
    geoHalf: { x: r2((e.Size[0] * 16) / 2), y: r2((e.Size[1] * 16) / 2), z: r2((e.Size[2] * 16) / 2) },
  }));

  const names = new Set(bones.map((b) => b.name));
  const parentBone = ['body', 'base', 'hull', 'chassis', 'root'].find((n) => names.has(n)) ?? bones[0].name;
  out.evidence.parentBone = parentBone;

  let index = 0;
  for (const engine of out.evidence.engines) {
    const c = engine.geoCenter;
    const h = engine.geoHalf;
    const boxTop = c.y + h.y;
    const margin = 2;
    const window = AIR_ROTOR.test(engineType) ? 16 : 26;

    const over = hull.filter(
      (cube) =>
        cube.x2 >= c.x - h.x - margin && cube.x1 <= c.x + h.x + margin &&
        cube.z2 >= c.z - h.z - margin && cube.z1 <= c.z + h.z + margin,
    );
    const panels = over.filter((cube) => cube.x2 - cube.x1 >= 3 && cube.z2 - cube.z1 >= 3);
    const inWindow = panels.filter((cube) => cube.y2 >= boxTop - 4 && cube.y2 <= boxTop + window && !insideTurret(cube));
    const deck = inWindow.length ? inWindow.reduce((best, cube) => (cube.y2 > best.y2 ? cube : best), inWindow[0]) : null;

    out.evidence.candidates = (out.evidence.candidates ?? []).concat([
      {
        engineCenter: { x: r2(c.x), y: r2(c.y), z: r2(c.z) },
        boxTop: r2(boxTop),
        window: [r2(boxTop - 4), r2(boxTop + window)],
        panels: panels.length,
        kept: inWindow
          .slice()
          .sort((a, b) => a.y2 - b.y2)
          .map((cube) => ({ bone: cube.bone, top: r2(cube.y2), gap: r2(cube.y2 - boxTop) })),
        dropped: panels
          .filter((cube) => !inWindow.includes(cube))
          .slice()
          .sort((a, b) => b.y2 - a.y2)
          .slice(0, 4)
          .map((cube) => ({ bone: cube.bone, top: r2(cube.y2), gap: r2(cube.y2 - boxTop) })),
      },
    ]);

    let emitter = null;
    let rule = '';
    if (AIR_JET.test(engineType) && out.evidence.hasPropeller) {
      emitter = { x: c.x, y: boxTop, z: bounds.z1 + 2 };
      rule = 'R2b 螺旋桨机头排气';
      out.flags.push('PROP_FRONT_REVIEW');
    } else if (AIR_JET.test(engineType)) {
      emitter = { x: c.x, y: boxTop, z: bounds.z2 - 2 };
      rule = 'R2 喷气机尾喷口';
      out.flags.push('AIRCRAFT_TAIL_REVIEW');
    } else if (deck) {
      emitter = { x: c.x, y: deck.y2 + 1, z: c.z };
      rule = AIR_ROTOR.test(engineType) ? 'R1b 旋翼机/舰船发动机舱顶' : 'R1 发动机舱盖顶';
      out.evidence.deck = { bone: deck.bone, top: r2(deck.y2), gap: r2(deck.y2 - boxTop) };
      if (deck.y2 - boxTop > 16) out.flags.push('DECK_FAR_ABOVE_ENGINE');
      if (deck.y2 - boxTop < -2) out.flags.push('DECK_BELOW_ENGINE');
      if (AIR_ROTOR.test(engineType)) out.flags.push('AIR_REVIEW');
    } else {
      out.flags.push('NO_DECK_OVER_ENGINE');
      continue;
    }

    if (emitter.x < bounds.x1 || emitter.x > bounds.x2 || emitter.z < bounds.z1 || emitter.z > bounds.z2) {
      out.flags.push('EMITTER_OUT_OF_BOUNDS');
    }

    index += 1;
    out.emitters.push({
      name: `${BONE_PREFIX}${index}`,
      parent: parentBone,
      pivot: [r2(emitter.x), r2(emitter.y), r2(emitter.z)],
      jsonPivot: [r2(emitter.x / 16), r2(emitter.y / 16), r2(-emitter.z / 16)],
      rule,
    });
  }

  if (!out.emitters.length) out.flags.push('NO_EMITTER');
  return out;
}

// ─────────────────────────── 写入 geo

function insertBones(geoFile, emitters) {
  const text = fs.readFileSync(geoFile, 'utf8');
  const anchor = /"bones"\s*:\s*\[/.exec(text);
  if (!anchor) throw new Error('找不到 "bones": [ 结构');
  const afterBracket = anchor.index + anchor[0].length;

  // 两种排版：Blockbench 默认（换行 + 缩进）和压缩成一行（leopard2a7 / merkava_mk4 这种）
  const pretty = /^(\r?\n)([ \t]*)\{/.exec(text.slice(afterBracket));
  let block;
  let insertAt;
  if (pretty) {
    const nl = pretty[1];
    const objIndent = pretty[2];
    const unit = objIndent.includes('\t') ? '\t' : '  ';
    const keyIndent = objIndent + unit;
    block =
      emitters
        .map(
          (e) =>
            `${objIndent}{${nl}` +
            `${keyIndent}"name": ${JSON.stringify(e.name)},${nl}` +
            `${keyIndent}"parent": ${JSON.stringify(e.parent)},${nl}` +
            `${keyIndent}"pivot": [${e.pivot.join(', ')}]${nl}` +
            `${objIndent}},${nl}`,
        )
        .join('') ;
    insertAt = afterBracket + pretty[1].length + objIndent.length;
  } else {
    block = emitters
      .map((e) => `{"name":${JSON.stringify(e.name)},"parent":${JSON.stringify(e.parent)},"pivot":[${e.pivot.join(',')}]},`)
      .join('');
    insertAt = afterBracket;
  }

  const after = text.slice(0, insertAt) + block + text.slice(insertAt);

  const before = geoBones(JSON.parse(text)).length;
  const nowBones = geoBones(JSON.parse(after)).length;
  if (nowBones !== before + emitters.length) throw new Error(`骨骼数校验失败 ${before} -> ${nowBones}`);

  fs.writeFileSync(geoFile, after, 'utf8');
  return nowBones;
}

// ─────────────────────────── 主流程

const vehicles = vehicleList().filter((v) => !ONLY || ONLY.has(v.id));
const plan = vehicles.map(infer);

const BLOCKING = new Set(['GEO_MISSING', 'GEO_PARSE_ERROR', 'GEO_NO_BONES', 'NO_MAIN_ENGINE_OBB', 'NO_DECK_OVER_ENGINE', 'NO_EMITTER']);
const place = plan.filter((r) => r.emitters.length && !r.flags.some((f) => BLOCKING.has(f)));
const manual = plan.filter((r) => !place.includes(r));

if (APPLY) {
  const written = new Map(); // 多台载具可能共用同一个 geo，不能重复写
  for (const item of place) {
    if (item.flags.includes('ALREADY_HAS_BONES')) {
      item.applied = 'skipped:已存在';
      continue;
    }
    if (written.has(item.geoFile)) {
      item.applied = `skipped:与 ${written.get(item.geoFile)} 共用模型`;
      continue;
    }
    try {
      item.applied = `ok:${insertBones(item.geoFile, item.emitters)}`;
      written.set(item.geoFile, item.id);
    } catch (error) {
      item.applied = `FAILED:${error.message}`;
    }
  }
}

const flagCount = {};
for (const item of plan) for (const f of item.flags) flagCount[f] = (flagCount[f] ?? 0) + 1;

const outFile = path.join(ROOT, 'build', 'enginesmoke_plan.json');
fs.mkdirSync(path.dirname(outFile), { recursive: true });
fs.writeFileSync(
  outFile,
  JSON.stringify(plan.map((r) => ({ ...r, geoFile: r.geoFile ? path.relative(ROOT, r.geoFile).replace(/\\/g, '/') : null })), null, 2),
  'utf8',
);

console.log(`载具 ${plan.length}｜可布点 ${place.length}｜需人工 ${manual.length}`);
console.log('标记: ' + JSON.stringify(flagCount));
if (APPLY) {
  console.log(
    `写入 ok=${plan.filter((r) => r.applied?.startsWith('ok')).length}｜` +
      `跳过 ${plan.filter((r) => r.applied?.startsWith('skipped')).length}｜` +
      `失败 ${plan.filter((r) => r.applied?.startsWith('FAILED')).length}`,
  );
  for (const bad of plan.filter((r) => r.applied?.startsWith('FAILED'))) console.log('  ! ' + bad.id + ' → ' + bad.applied);
}
console.log('计划明细 → ' + path.relative(ROOT, outFile));
