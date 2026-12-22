#!/usr/bin/env node
/**
 * 区域探针：在指定 geo 空间盒子里列出"顶面"候选（bone + y），用于手工定排气点。
 *   node tools/bbprobe.mjs --id=btr90 --x=-10..10 --z=30..80 [--y=..]
 *   node tools/bbprobe.mjs --id=btr90 --z=30..80 --top=6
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
const range = (s, d) => {
  if (!s) return d;
  const [a, b] = String(s).split('..').map(Number);
  return [Math.min(a, b), Math.max(a, b)];
};

const id = arg('id');
const X = range(arg('x'), [-100, 100]);
const Z = range(arg('z'), [-100, 100]);
const Y = range(arg('y', ''), [-1000, 1000]);
const TOP = Number(arg('top', '10'));

const geoFiles = [];
for (const ns of fs.readdirSync(path.join(RES, 'assets'))) {
  const dir = path.join(RES, 'assets', ns, 'models', 'bedrock', 'vehicle');
  if (fs.existsSync(dir)) for (const f of fs.readdirSync(dir)) if (f === `${id}.geo.json`) geoFiles.push(path.join(dir, f));
}
if (!geoFiles.length) {
  console.log('模型缺失: ' + id);
  process.exit(1);
}
const file = geoFiles[0];
const json = JSON.parse(fs.readFileSync(file, 'utf8'));
const obj = Array.isArray(json['minecraft:geometry']) ? json['minecraft:geometry'][0] : json[Object.keys(json).find((k) => k.startsWith('geometry.'))];

const rows = [];
for (const bone of obj.bones ?? []) {
  for (const cube of bone.cubes ?? []) {
    const [ox, oy, oz] = cube.origin;
    const [sx, sy, sz] = cube.size;
    const x1 = Math.min(ox, ox + sx); const x2 = Math.max(ox, ox + sx);
    const y1 = Math.min(oy, oy + sy); const y2 = Math.max(oy, oy + sy);
    const z1 = Math.min(oz, oz + sz); const z2 = Math.max(oz, oz + sz);
    // 与查询盒子有水平重叠即可
    if (x2 < X[0] || x1 > X[1] || z2 < Z[0] || z1 > Z[1]) continue;
    if (y2 < Y[0] || y1 > Y[1]) continue;
    rows.push({ bone: bone.name, top: y2, bottom: y1, x: `${x1.toFixed(1)}..${x2.toFixed(1)}`, z: `${z1.toFixed(1)}..${z2.toFixed(1)}`, w: (x2 - x1).toFixed(1), d: (z2 - z1).toFixed(1) });
  }
}
rows.sort((a, b) => b.top - a.top);
console.log(`# ${id}  ${path.relative(ROOT, file)}  区域 x=${X.join('..')} z=${Z.join('..')} y=${Y.join('..')}`);
console.log('顶面最高的立方体（前 ' + TOP + '）:');
for (const r of rows.slice(0, TOP)) console.log(`  top=${r.top.toFixed(2)}  bone=${r.bone}  x=${r.x} z=${r.z}  (w=${r.w} d=${r.d})`);
const maxY = rows.reduce((m, r) => Math.max(m, r.top), 0);
console.log(`区域最高点 y=${maxY.toFixed(2)}`);
