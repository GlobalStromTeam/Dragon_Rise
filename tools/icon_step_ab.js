/* 步骤 A: 安全基准渲染
 * 对任务清单里每个模型, 用两个保守缩放(marginA / marginB)各渲一张,
 * 并把实际 zoom 记到 tools/_fit/<配置名>_zooms.json, 供 pipeline 反解目标缩放。
 *
 * 用法(通过 Blockbench MCP risky_eval 执行):
 *   eval(require('fs').readFileSync('E:/Dragon_Rise/Dragon_Rise_1201/tools/icon_step_ab.js','utf8'))
 * 换用其它配置(如盔甲):
 *   window.__iconCfg='icon_jobs_armor.json'; eval(require('fs').readFileSync('E:/Dragon_Rise/Dragon_Rise_1201/tools/icon_step_ab.js','utf8'))
 */
(function () {
	var fs = require('fs');
	var __R = (window.__iconRoot || 'E:/Dragon_Rise/Dragon_Rise_1201').replace(/\/+$/, '');
var T = __R + '/tools/';
	eval(fs.readFileSync(T + 'bb_icon_render.js', 'utf8'));
	window.__iconViewId = null;

	var cfgName = window.__iconCfg || 'icon_jobs.json';
	var stem = cfgName.replace(/\.json$/, '');
	var cfg = JSON.parse(fs.readFileSync(T + cfgName, 'utf8'));
	var ma = cfg.marginA || 0.25, mb = cfg.marginB || 0.125;
	fs.mkdirSync(T + '_fit', { recursive: true });

	var out = {};
	cfg.jobs.forEach(function (j) {
		var a = window.__renderShot(j.project, T + '_fit/' + j.name + '_a.png', cfg.yaw, cfg.pitch, { margin: ma });
		var b = window.__renderShot(j.project, T + '_fit/' + j.name + '_b.png', cfg.yaw, cfg.pitch, { margin: mb });
		out[j.name] = { project: j.project, za: a.zoom, zb: b.zoom, err: a.err || b.err || null };
	});
	fs.writeFileSync(T + '_fit/' + stem + '_zooms.json', JSON.stringify(out, null, 2));
	return JSON.stringify(out);
})();
