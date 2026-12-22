#!/usr/bin/env node
/** 交叉核对：实体注册名 ↔ 载具数据包文件名（数据包字段按文件 ID 索引，必须对得上） */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(import.meta.dirname, '..', '..');
const src = fs.readFileSync(path.join(ROOT, 'src/main/java/com/redabysslucia/dragonrise_reforge/init/ModEntities.java'), 'utf8');
const dir = path.join(ROOT, 'src/main/resources/data/dragonrise_reforge/sbw/vehicles');

const files = new Set(fs.readdirSync(dir).filter((f) => f.endsWith('.json')).map((f) => f.replace(/\.json$/, '')));
const re = /register\("([a-z0-9_]+)",\s*EntityType\.Builder\.of\(([A-Za-z0-9_]+)::new/g;

let m;
const ids = [];
while ((m = re.exec(src)) !== null) ids.push({ id: m[1], cls: m[2] });

const seen = new Set(ids.map((x) => x.id));
const missing = ids.filter((x) => !files.has(x.id));
const extra = [...files].filter((f) => !seen.has(f));

console.log(`实体注册 ${ids.length} 个；有同名载具 JSON ${ids.length - missing.length} 个；无 JSON ${missing.length} 个`);
if (missing.length) console.log('  无 JSON：' + missing.map((x) => `${x.id}(${x.cls})`).join(', '));
console.log(`JSON 无对应实体：${extra.length} 个 → ${extra.join(', ')}`);

// 逐个检查 JSON 的 ID 字段与文件名是否一致（不一致会导致按实体名查不到）
const mismatch = [];
for (const f of files) {
  const json = JSON.parse(fs.readFileSync(path.join(dir, f + '.json'), 'utf8'));
  if (typeof json.ID === 'string' && json.ID !== `dragonrise_reforge:${f}`) mismatch.push(`${f}.json → ID=${json.ID}`);
}
console.log(`ID 字段与文件名不一致：${mismatch.length} → ${mismatch.join('; ') || '（无）'}`);
