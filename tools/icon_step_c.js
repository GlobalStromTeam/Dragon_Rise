/* 步骤 C: 按反解出的目标缩放正式渲染
 * 读 tools/_fit/<配置名>_targets.json (由 pipeline solve 生成), 对每个模型渲两张:
 *   <name>_c.png  目标缩放
 *   <name>_d.png  目标缩放的一半, 供"比值须≈2"的裁切终检
 *
 * 用法(通过 Blockbench MCP risky_eval 执行):
 *   eval(require('fs').readFileSync('E:/Dragon_Rise/Dragon_Rise_1201/tools/icon_step_c.js','utf8'))
 * 换用其它配置:
 *   window.__iconCfg='icon_jobs_armor.json'; eval(require('fs').readFileSync('E:/Dragon_Rise/Dragon_Rise_1201/tools/icon_step_c.js','utf8'))
 */
(function () {
	var fs = require('fs');
	var __R = (window.__iconRoot || 'E:/Dragon_Rise/Dragon_Rise_1201').replace(/\/+$/, '');
var T = __R + '/tools/';
	eval(fs.readFileSync(T + 'bb_icon_render.js', 'utf8'));
	window.__iconViewId = null;

	var cfgName = window.__iconCfg || 'icon_jobs.json';
	var stem = cfgName.replace(/\.json$/, '');
	var tg = JSON.parse(fs.readFileSync(T + '_fit/' + stem + '_targets.json', 'utf8'));

	var out = {};
	Object.keys(tg).forEach(function (name) {
		var t = tg[name];
		var c = window.__renderShot(t.project, T + '_fit/' + name + '_c.png', t.yaw, t.pitch, { zoom: t.target });
		var d = window.__renderShot(t.project, T + '_fit/' + name + '_d.png', t.yaw, t.pitch, { zoom: t.target / 2 });
		out[name] = { zc: c.zoom, zd: d.zoom, err: c.err || d.err || null };
	});
	return JSON.stringify(out);
})();
