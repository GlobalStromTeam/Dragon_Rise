#!/usr/bin/env node
/**
 * 把 build/enginesmoke_plan.json 渲染成便于人看的报告：
 *   docs/EngineSmoke布点报告.md（逐车证据 + 需人工清单）
 * 同时往控制台打一张抽样表。
 */
import fs from 'node:fs';
import path from 'node:path';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname.replace(/^\/([A-Za-z]:)/, '$1')), '..');
const plan = JSON.parse(fs.readFileSync(path.join(ROOT, 'build', 'enginesmoke_plan.json'), 'utf8'));

const BLOCKING = new Set(['GEO_MISSING', 'GEO_PARSE_ERROR', 'GEO_NO_BONES', 'NO_MAIN_ENGINE_OBB', 'NO_DECK_OVER_ENGINE', 'NO_EMITTER']);
const REVIEW = new Set(['DECK_FAR_ABOVE_ENGINE', 'DECK_BELOW_ENGINE', 'AIRCRAFT_TAIL_REVIEW', 'PROP_FRONT_REVIEW', 'AIR_REVIEW', 'USED_SUB_ENGINE', 'EMITTER_OUT_OF_BOUNDS']);

const placed = plan.filter((r) => r.emitters.length && !r.flags.some((f) => BLOCKING.has(f)));
const manual = plan.filter((r) => !placed.includes(r));
const fmt = (v) => (v === undefined || v === null ? '-' : String(v));
const triplet = (a) => (Array.isArray(a) ? a.map((v) => (Math.round(v * 100) / 100).toFixed(2)).join(', ') : '-');

// 需人工清单分组
const groups = {
  NO_ENGINE: manual.filter((r) => r.flags.includes('NO_MAIN_ENGINE_OBB')),
  NO_DECK: manual.filter((r) => r.flags.includes('NO_DECK_OVER_ENGINE')),
  NO_GEO: manual.filter((r) => r.flags.some((f) => f.startsWith('GEO_'))),
  OTHER: manual.filter(
    (r) =>
      !r.flags.includes('NO_MAIN_ENGINE_OBB') &&
      !r.flags.includes('NO_DECK_OVER_ENGINE') &&
      !r.flags.some((f) => f.startsWith('GEO_')),
  ),
};
const skippedFixed = manual.filter((r) => r.flags.includes('NO_ENGINE_TYPE_FIXED'));

// ───────── 控制台抽样表
console.log(`可布点 ${placed.length}｜需人工 ${manual.length}（其中固定炮座 ${skippedFixed.length}）`);
console.log('\n抽样（json 空间 pivot，单位格）：');
console.log('id                     type        规则                        pivot(x, y, z)            舱盖骨骼@顶面(px)');
for (const r of placed.filter((_, i) => i % 7 === 0).slice(0, 26)) {
  const e = r.emitters[0];
  console.log(
    r.id.padEnd(22) +
      String(r.engineType).padEnd(11) +
      String(e.rule).padEnd(26) +
      triplet(e.jsonPivot).padEnd(25) +
      fmt(r.evidence.deck ? `${r.evidence.deck.bone}@${r.evidence.deck.top}` : '-'),
  );
}

// ───────── Markdown 报告
const lines = [];
const push = (...xs) => lines.push(...xs);

push('# EngineSmoke 排气骨骼布点报告', '');
push(`> 生成时间：${new Date().toLocaleString('zh-CN')}　工具：\`tools/enginesmoke_place.mjs\`（可复跑）`, '');
push('## 0. 总数', '');
push('| 项 | 数量 |', '|---|---|');
push(`| 载具总数 | ${plan.length} |`);
push(`| 自动布点 | ${placed.length} |`);
push(`| 需人工（含「本来就不用排气」的固定炮座） | ${manual.length} |`);
push(`| 其中：固定炮座（`+'`EngineType: Fixed`'+`，无发动机，跳过） | ${skippedFixed.length} |`);
push(`| 其中：真正需要你补的 | ${manual.length - skippedFixed.length} |`, '');

push('## 1. 识别方法与坐标约定', '');
push('```');
push('vehicle json 空间(格) --(×16, z 反号)--> geo / Blockbench 空间(像素)');
push('  gx = jx*16   gy = jy*16   gz = -jz*16');
push('```', '');
push('排气口位置不是猜的，四步：', '');
push('1. **发动机在哪**：vehicle json 的 `OBB` 里 `Part: MainEngine`（缺了就退到任意 `*Engine*`，会在复核列标 `USED_SUB_ENGINE`）。');
push('2. **舱盖在哪**：在 geo 里找水平投影盖住发动机盒的"面板"立方体（宽≥3px，滤掉天线把手），顶面在 `[盒顶-4px, 盒顶+26px]` 窗口内，');
push('   并且 **排除落在炮塔 OBB 投影里的**（bmp3 / ztz96a / cav 这类模型把炮塔几何挂在车体骨骼下，靠骨骼名排不掉）。剩下最高的那块板 = 发动机舱盖。');
push('3. **发射点**：`(盒中心 x, 盖顶+1px, 盒中心 z)`，父骨骼取 `body → base → hull → chassis → root`（跟车体走，不跟炮塔）。');
push('4. **航空器另算**：喷气机 → 机尾喷口（`z = 模型最后缘-2px`）；螺旋桨机 → 机头（`z = 模型最前缘+2px`）；直升机/舰船 → 仍用舱盖顶但窗口收紧。', '');

push('## 2. 已自动布点（' + placed.length + ' 台）', '');
push('| 载具 | 类型 | 规则 | 发动机盒 json 位置 | 舱盖骨骼@顶面 | 发射点 geo pivot(px) | 发射点 json(格) | 复核 |');
push('|---|---|---|---|---|---|---|---|');
for (const r of placed) {
  const e = r.emitters[0];
  const engine = r.evidence.engines?.[0];
  const mark = r.applied
    ? r.applied.startsWith('ok')
      ? '✅写入'
      : r.applied
    : r.flags.includes('ALREADY_HAS_BONES')
      ? '✅已写入'
      : '';
  const review = r.flags.filter((f) => REVIEW.has(f)).join(' ') || '-';
  const emitters = r.emitters.map((x) => `${x.name}=${triplet(x.jsonPivot)}`).join('<br>');
  push(
    `| \`${r.id}\` | ${fmt(r.engineType)} | ${e.rule} | ${engine ? triplet(engine.jsonPos) : '-'} | ` +
      `${fmt(r.evidence.deck ? `${r.evidence.deck.bone}@${r.evidence.deck.top}` : '-')} | ${emitters} | ` +
      `${r.emitters.map((x) => triplet(x.jsonPivot)).join(' / ')} | ${mark}${review === '-' ? '' : ' ' + review} |`,
  );
}
push('');

push('## 3. 需人工处理的清单（' + manual.length + ' 台）', '');
push('### 3.A 固定炮座 / 无动力（' + skippedFixed.length + ' 台）—— 本来就不需要排气，不用管', '');
push(skippedFixed.map((r) => `\`${r.id}\``).join('、') || '（无）', '');

push('### 3.B 有发动机但作者没标 MainEngine OBB（' + groups.NO_ENGINE.length + ' 台）—— 需要我在 engine 位置加 OBB，或你直接说放哪', '');
push('| 载具 | 类型 | geo 模型 | 建议动作 |', '|---|---|---|---|');
for (const r of groups.NO_ENGINE) {
  push(`| \`${r.id}\` | ${fmt(r.engineType)} | ${r.model ? '`' + r.model + '`' : '(缺模型)'} | ${r.flags.includes('GEO_MISSING') ? '模型文件缺失，先补模型' : 'vehicle json 的 OBB 里补一条 `"Part": "MainEngine"` 后重跑工具'} |`);
}
push('');

push('### 3.C 有发动机盒、但发动机舱上方找不到舱盖板（' + groups.NO_DECK.length + ' 台）—— 几何太稀疏或发动机盒压在车体外', '');
push('| 载具 | 类型 | 模型 | 面板数 | 盒顶(px) | 说明 |', '|---|---|---|---|---|---|');
for (const r of groups.NO_DECK) {
  const c = (r.evidence.candidates || [])[0];
  push(`| \`${r.id}\` | ${fmt(r.engineType)} | \`${r.model}\` | ${c ? c.panels : 0} | ${c ? c.boxTop : '-'} | ${c && c.dropped?.length ? '盒上方最近的板：' + c.dropped.map((d) => d.bone + '@' + d.top).join('、') + '（都在窗口外）' : '发动机盒投影内没有可用立方体'} |`);
}
push('');

if (groups.NO_GEO.length) {
  push('### 3.D geo 模型缺失 / 解析失败（' + groups.NO_GEO.length + ' 台）', '');
  push(groups.NO_GEO.map((r) => `- \`${r.id}\`（${r.flags.join(',')}，引用模型：${r.model}）`).join('\n') || '（无）', '');
}
if (groups.OTHER.length) {
  push('### 3.E 其它（' + groups.OTHER.length + ' 台）', '');
  push(groups.OTHER.map((r) => `- \`${r.id}\`（${fmt(r.engineType)}，${r.flags.join(',')}）`).join('\n'), '');
}

push('## 4. 布了但建议你复核的（' + placed.filter((r) => r.flags.some((f) => REVIEW.has(f))).length + ' 台）', '');
push('这些是"能算出位置、但规则撞到模糊地带"的，重点看高度是否落在车体顶上（`候选` 列是发动机舱上方所有可选板，从低到高）。', '');
push('| 载具 | 类型 | 发射点 json | 复核原因 | 发动机舱上方候选板 top(px) |', '|---|---|---|---|---|');
for (const r of placed.filter((x) => x.flags.some((f) => REVIEW.has(f)))) {
  const kept = (r.evidence.candidates?.[0]?.kept ?? []).map((k) => `${k.top}(${k.bone})`).join('、');
  push(`| \`${r.id}\` | ${fmt(r.engineType)} | ${triplet(r.emitters[0].jsonPivot)} | ${r.flags.filter((f) => REVIEW.has(f)).join(' ')} | ${kept} |`);
}
push('');

push('## 5. 复核方法', '');
push('1. 游戏内（最快）：`-Ddragonrise.enginesmoke.debug=true` 或环境变量 `DR_ENGINESMOKE_DEBUG=1` 启动，');
push('   进世界后看日志里的 `[EngineSmoke][self-check]`，会逐模型打印「骨骼是否被保留 / 骨骼在绑定姿态下的载具空间坐标」。');
push('2. 只改某台：改 geo 里 `EngineSmoke_*` 的 `pivot` 即可（Blockbench 里拖动那根空骨骼最直观），F3+T 重载资源就生效。');
push('3. 重跑本工具：`node tools/enginesmoke_place.mjs --scan` 看计划，`--apply` 落盘（已存在的会跳过）。');

const outFile = path.join(ROOT, 'docs', 'EngineSmoke布点报告.md');
fs.writeFileSync(outFile, lines.join('\n') + '\n', 'utf8');
console.log('\n报告 → ' + path.relative(ROOT, outFile));
