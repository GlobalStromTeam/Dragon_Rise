#!/usr/bin/env node
/**
 * 删除所有 EngineSmoke_* 骨骼（文本级手术，保留原文件排版）
 *
 *   node tools/enginesmoke_remove.mjs --dry     只统计，不写盘
 *   node tools/enginesmoke_remove.mjs           真删
 *
 * 只处理"只有 name/parent/pivot 三个字段"的空骨骼（就是本工具链加的那种），
 * 不会碰有 cubes 的骨骼。
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..');
const RES = path.join(ROOT, 'src', 'main', 'resources');
const DRY = process.argv.includes('--dry');

function walkGeo() {
  const out = [];
  for (const ns of fs.readdirSync(path.join(RES, 'assets'))) {
    const dir = path.join(RES, 'assets', ns, 'models', 'bedrock', 'vehicle');
    if (!fs.existsSync(dir)) continue;
    for (const f of fs.readdirSync(dir)) if (f.endsWith('.geo.json')) out.push(path.join(dir, f));
  }
  return out;
}

const bonesOf = (json) => {
  const obj = Array.isArray(json['minecraft:geometry']) ? json['minecraft:geometry'][0] : json[Object.keys(json).find((k) => k.startsWith('geometry.'))];
  return obj?.bones ?? [];
};

let filesTouched = 0;
let bonesRemoved = 0;
const failures = [];
const detail = [];

for (const file of walkGeo()) {
  let text;
  try {
    text = fs.readFileSync(file, 'utf8');
  } catch {
    continue;
  }
  if (!/enginesmoke_/i.test(text)) continue;

  let json;
  try {
    json = JSON.parse(text);
  } catch (error) {
    failures.push(`${path.relative(ROOT, file)}: 原文件 JSON 就坏了 — ${error.message}`);
    continue;
  }
  const mine = bonesOf(json).filter((b) => String(b.name ?? '').toLowerCase().startsWith('enginesmoke_'));
  if (!mine.length) continue;

  let out = text;
  let removedHere = 0;
  for (const bone of mine) {
    const name = String(bone.name);
    // 空骨骼对象：没有嵌套 { }，字段只有 name/parent/pivot
    const re = new RegExp(`\\{\\s*"name"\\s*:\\s*"${name}"[^{}]*?\\}`, 'm');
    const hit = re.exec(out);
    if (!hit) {
      failures.push(`${path.relative(ROOT, file)}: 找不到 ${name} 的对象文本`);
      continue;
    }
    let start = hit.index;
    let end = hit.index + hit[0].length;
    // 吃掉一个逗号（优先后面，其次前面），保证数组语法合法
    const after = out.slice(end);
    const before = out.slice(0, start);
    if (/^\s*,/.test(after)) {
      const m = /^\s*,/.exec(after);
      end += m[0].length;
    } else if (/,\s*$/.test(before)) {
      const m = /,\s*$/.exec(before);
      start = m.index;
    }
    out = out.slice(0, start) + out.slice(end);
    removedHere += 1;
  }

  // 校验：JSON 仍合法，且没有残留
  let check;
  try {
    check = JSON.parse(out);
  } catch (error) {
    failures.push(`${path.relative(ROOT, file)}: 删除后 JSON 不合法 — ${error.message}`);
    continue;
  }
  const left = bonesOf(check).filter((b) => String(b.name ?? '').toLowerCase().startsWith('enginesmoke_'));
  if (left.length) {
    failures.push(`${path.relative(ROOT, file)}: 仍残留 ${left.map((b) => b.name).join(',')}`);
    continue;
  }
  if (bonesOf(check).length !== bonesOf(json).length - removedHere) {
    failures.push(`${path.relative(ROOT, file)}: 骨骼数对不上`);
    continue;
  }

  if (!DRY) fs.writeFileSync(file, out, 'utf8');
  filesTouched += 1;
  bonesRemoved += removedHere;
  detail.push(`${path.relative(ROOT, file).replace(/\\/g, '/')}  -${removedHere} (剩 ${bonesOf(check).length})`);
}

console.log(`${DRY ? '[dry-run] ' : ''}涉及文件 ${filesTouched} 个｜删除骨骼 ${bonesRemoved} 根｜失败 ${failures.length}`);
for (const line of detail) console.log('  ' + line);
for (const line of failures) console.log('  ! ' + line);
