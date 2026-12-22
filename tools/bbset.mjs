#!/usr/bin/env node
/**
 * 手工写入/更新一根 EngineSmoke 骨骼（保留原文件排版）
 *
 *   node tools/bbset.mjs --id=btr90 --pivot=0,34.9,48.7 [--n=1] [--parent=auto] [--dry]
 *
 * --n      要写的骨骼序号（默认 1 → EngineSmoke_1）
 * --parent auto|body|base|root...（auto = body→base→hull→chassis→root 里第一个存在的）
 * --dry    只打印将要写入的结果
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..');
const RES = path.join(ROOT, 'src', 'main', 'resources');
const argv = process.argv.slice(2);
const arg = (k, d) => {
  const hit = argv.find((a) => a.startsWith(`--${k}=`));
  return hit ? hit.slice(k.length + 3) : d;
};

const id = arg('id');
const pivot = String(arg('pivot', '')).split(',').map(Number);
const n = Number(arg('n', '1'));
const parentArg = arg('parent', 'auto');
const DRY = argv.includes('--dry');
const name = `EngineSmoke_${n}`;

if (!id || pivot.length !== 3 || pivot.some((v) => !Number.isFinite(v))) {
  console.log('usage: --id=<vehicle> --pivot=x,y,z [--n=1] [--parent=auto] [--dry]');
  process.exit(1);
}

function findGeo(vehicleId) {
  for (const ns of fs.readdirSync(path.join(RES, 'assets'))) {
    const f = path.join(RES, 'assets', ns, 'models', 'bedrock', 'vehicle', `${vehicleId}.geo.json`);
    if (fs.existsSync(f)) return f;
  }
  return null;
}

const file = findGeo(id);
if (!file) {
  console.log('模型缺失: ' + id);
  process.exit(1);
}

const text = fs.readFileSync(file, 'utf8');
const json = JSON.parse(text);
const geoObj = Array.isArray(json['minecraft:geometry']) ? json['minecraft:geometry'][0] : json[Object.keys(json).find((k) => k.startsWith('geometry.'))];
const bones = geoObj.bones ?? [];
const names = new Set(bones.map((b) => b.name));
const parent = parentArg === 'auto'
  ? (['body', 'base', 'hull', 'chassis', 'root'].find((p) => names.has(p)) ?? bones[0]?.name ?? 'root')
  : parentArg;

const existing = bones.find((b) => b.name === name);

if (existing) {
  // 改写已有骨骼的 pivot（文本替换，保留排版）
  const anchor = new RegExp(`("name"\\s*:\\s*"${name}"[\\s\\S]{0,200}?"pivot"\\s*:\\s*\\[)[^\\]]*(\\])`);
  if (!anchor.test(text)) {
    console.log('找到骨骼但定位 pivot 失败: ' + name);
    process.exit(1);
  }
  const out = text.replace(anchor, `$1${pivot.map((v) => (Math.round(v * 100) / 100)).join(', ')}$2`);
  if (!DRY) fs.writeFileSync(file, out, 'utf8');
  console.log(`${DRY ? '[dry] ' : ''}更新 ${path.relative(ROOT, file)} :: ${name} pivot=[${pivot.join(', ')}] parent=${existing.parent ?? '-'}`);
} else {
  // 插到 bones 数组最前面
  const anchor = /"bones"\s*:\s*\[/.exec(text);
  if (!anchor) {
    console.log('找不到 bones 数组');
    process.exit(1);
  }
  const afterBracket = anchor.index + anchor[0].length;
  const pretty = /^(\r?\n)([ \t]*)\{/.exec(text.slice(afterBracket));
  let block;
  let insertAt;
  if (pretty) {
    const nl = pretty[1];
    const objIndent = pretty[2];
    const unit = objIndent.includes('\t') ? '\t' : '  ';
    const keyIndent = objIndent + unit;
    block = `${objIndent}{${nl}${keyIndent}"name": ${JSON.stringify(name)},${nl}${keyIndent}"parent": ${JSON.stringify(parent)},${nl}${keyIndent}"pivot": [${pivot.map((v) => Math.round(v * 100) / 100).join(', ')}]${nl}${objIndent}},${nl}`;
    insertAt = afterBracket + nl.length + objIndent.length;
  } else {
    block = `{"name":${JSON.stringify(name)},"parent":${JSON.stringify(parent)},"pivot":[${pivot.join(',')}]},`;
    insertAt = afterBracket;
  }
  const out = text.slice(0, insertAt) + block + text.slice(insertAt);
  const check = JSON.parse(out);
  const checkBones = (Array.isArray(check['minecraft:geometry']) ? check['minecraft:geometry'][0] : check[Object.keys(check).find((k) => k.startsWith('geometry.'))]).bones;
  if (checkBones.length !== bones.length + 1) {
    console.log('骨骼数校验失败');
    process.exit(1);
  }
  if (!DRY) fs.writeFileSync(file, out, 'utf8');
  console.log(`${DRY ? '[dry] ' : ''}新增 ${path.relative(ROOT, file)} :: ${name} pivot=[${pivot.join(', ')}] parent=${parent}  (bones ${bones.length} → ${checkBones.length})`);
}
