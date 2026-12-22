import fs from 'node:fs';
import path from 'node:path';

const RES = 'src/main/resources';

// 1) 全盘扫描 geo，统计带 EngineSmoke 骨骼的模型
const geoWithBones = new Map(); // geoRelPath -> bones[]
let geoTotal = 0;
for (const ns of fs.readdirSync(path.join(RES, 'assets'))) {
  const dir = path.join(RES, 'assets', ns, 'models', 'bedrock', 'vehicle');
  if (!fs.existsSync(dir)) continue;
  for (const f of fs.readdirSync(dir)) {
    if (!f.endsWith('.geo.json')) continue;
    geoTotal += 1;
    const rel = path.join(dir, f).replace(/\\/g, '/');
    let json;
    try {
      json = JSON.parse(fs.readFileSync(path.join(dir, f), 'utf8'));
    } catch {
      continue;
    }
    const obj = Array.isArray(json['minecraft:geometry']) ? json['minecraft:geometry'][0] : json[Object.keys(json).find((k) => k.startsWith('geometry.'))];
    const bones = (obj?.bones ?? []).filter((b) => String(b.name ?? '').toLowerCase().startsWith('enginesmoke_'));
    if (bones.length) geoWithBones.set(rel, bones);
  }
}

// 2) 载具清单（data 侧完整定义）+ 模型解析（与 bbshot/place 同一套回退）
function vehicleMap() {
  const out = new Map();
  const walk = (dir) => {
    for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, e.name);
      if (e.isDirectory()) walk(full);
      else if (e.name.endsWith('.json') && /[\\/]sbw[\\/]vehicles[\\/]/.test(full)) {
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

function resolveGeo(id, json) {
  const ns = String(json.ID).split(':')[0];
  const cands = [];
  const pushFrom = (j) => {
    const list = Array.isArray(j.Models) ? j.Models : [];
    const main = list.find((m) => m && m.Model && !(m.Distance > 0)) ?? list[0];
    if (main?.Model) cands.push(main.Model);
    else if (j.Model?.Model) cands.push(j.Model.Model);
  };
  const shell = path.join(RES, 'assets', ns, 'sbw', 'vehicles', `${id}.json`);
  if (fs.existsSync(shell)) { try { pushFrom(JSON.parse(fs.readFileSync(shell, 'utf8'))); } catch { /* ignore */ } }
  // data 侧（运行时真正用的那份）优先，和 VehicleResource 一致
  const dataFirst = [];
  const pushData = (j) => {
    const list = Array.isArray(j.Models) ? j.Models : [];
    const main = list.find((m) => m && m.Model && !(m.Distance > 0)) ?? list[0];
    if (main?.Model) dataFirst.push(main.Model);
    else if (j.Model?.Model) dataFirst.push(j.Model.Model);
  };
  pushData(json);
  cands.length = 0;
  cands.push(...dataFirst);
  cands.push(`${ns}:models/bedrock/vehicle/${id}.geo.json`);
  for (const d of fs.readdirSync(path.join(RES, 'assets'))) cands.push(`${d}:models/bedrock/vehicle/${id}.geo.json`);
  for (const ref of cands) {
    const [rns, p] = String(ref).split(':');
    const file = path.join(RES, 'assets', rns, p).replace(/\\/g, '/');
    if (fs.existsSync(file)) return file;
  }
  return null;
}

const vehicles = vehicleMap();
const withBones = [];
const withoutBones = [];
for (const [id, json] of vehicles) {
  const geo = resolveGeo(id, json);
  if (geo && geoWithBones.has(geo)) withBones.push({ id, bones: geoWithBones.get(geo).map((b) => `${b.name}[${b.pivot.join(',')}]`) });
  else withoutBones.push({ id, engineType: json.EngineType ?? '(未标)', geo });
}

const plan = JSON.parse(fs.readFileSync('build/enginesmoke_plan.json', 'utf8'));
const manualIds = new Set(['btr90', 'kv1', 'tiger', 'strv103']);
const manual = withBones.filter((v) => manualIds.has(v.id));
const auto = withBones.filter((v) => !manualIds.has(v.id));

const fixed = withoutBones.filter((v) => /^fixed$/i.test(String(v.engineType)));
const noModel = withoutBones.filter((v) => !v.geo);
const engineButNoBone = withoutBones.filter((v) => v.geo && !/^fixed$/i.test(String(v.engineType)));

console.log(`geo 模型文件总数            ${geoTotal}`);
console.log(`含 EngineSmoke 骨骼的文件   ${geoWithBones.size}  （骨骼 ${[...geoWithBones.values()].reduce((a, b) => a + b.length, 0)} 根）`);
console.log(`载具总数                    ${vehicles.size}`);
console.log(`已有发烟骨骼的载具          ${withBones.length}`);
console.log(`  ├ 规则自动布点            ${auto.length}`);
console.log(`  └ 视觉手定(本轮)          ${manual.length}  → ${manual.map((v) => v.id).join(', ')}`);
console.log(`还没有骨骼的载具            ${withoutBones.length}`);
console.log(`  ├ 固定炮座(无发动机)      ${fixed.length}`);
console.log(`  ├ 模型缺失                ${noModel.length}`);
console.log(`  └ 有发动机但没放          ${engineButNoBone.length}  → ${engineButNoBone.map((v) => v.id).join(', ')}`);
console.log('');
console.log('多骨骼载具（一个车多个排气口）:');
for (const v of withBones.filter((x) => x.bones.length > 1)) console.log(`  ${v.id}: ${v.bones.join(' | ')}`);
