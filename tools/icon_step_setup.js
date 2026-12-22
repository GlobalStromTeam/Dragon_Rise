/* 步骤 0 自动化: 为配置文件中声明了 "geo"/"texture" 的任务
 * 新建 Blockbench 项目并导入模型与贴图（等价于手工调用
 * create_project + from_geo_json + create_texture），省去逐个人工操作。
 *
 * 字段说明（相对 assets/dragonrise_reforge/）:
 *   "geo":     "geo/xxx.geo.json"
 *   "texture": "textures/armor/xxx.png"
 *
 * 注意 Codecs.bedrock.load 的签名是 (数据, 文件对象, 选项):
 *   第二参传文件对象而不是路径字符串, 且必须给 import_to_current_project,
 *   否则它会去 setupProject 建新项目并弹「是否保存」对话框。
 *
 * 贴图必须「等图加载完 → 按位图真实尺寸补齐 width/height → 把 uuid 分给所有面」,
 * 否则模型渲染出来是白模:
 *   - new Texture({source}) 的 width/height 是 0, 画布只有默认 16x16;
 *   - bedrock geo 导入后每个面的 texture 是 false(未指派), 不指派就没贴图。
 * 所以本脚本是 async(返回 Promise), 由 risky_eval 直接 await。
 *
 * 用法: eval(require('fs').readFileSync('E:/Dragon_Rise/Dragon_Rise_1201/tools/icon_step_setup.js','utf8'))
 *       window.__iconCfg='icon_jobs_armor.json'; eval(...)   # 换配置
 */
(async function () {
	var fs = require('fs');
	var R = (window.__iconRoot || 'E:/Dragon_Rise/Dragon_Rise_1201').replace(/\/+$/, '');
	var T = R + '/tools/';
	var A = R + '/src/main/resources/assets/dragonrise_reforge/';
	var cfg = JSON.parse(fs.readFileSync(T + (window.__iconCfg || 'icon_jobs.json'), 'utf8'));
	var wait = function (ms) { return new Promise(function (r) { setTimeout(r, ms); }); };
	var out = [];
	for (var i = 0; i < cfg.jobs.length; i++) {
		var j = cfg.jobs[i];
		if (!j.geo) continue;                       // 未声明 geo 的任务跳过(载具项目已手工建好)
		var old = ModelProject.all.find(function (p) { return p.name === j.project; });
		if (old) { old.close(true); await wait(60); }   // 同名项目先关掉, 避免重名
		var geoPath = A + j.geo;
		newProject('bedrock');
		Project.name = j.project;
		Codecs.bedrock.load(JSON.parse(fs.readFileSync(geoPath, 'utf8')),
			{ no_file: true, path: geoPath }, { import_to_current_project: true });
		// 删掉碰撞/OBB 骨骼: 它们被导入成普通立方体(uv 为空, 会取到纯色),
		// 而离屏渲染不理会 visible/visibility 开关, 结果是一个实心大盒子挡住模型。
		// 坦克的碰撞盒藏在车体里看不出来, SPG-9 这种开放式武器则会整块被盖住。
		Group.all.slice().forEach(function (g) {
			if (/obb|collision/i.test(g.name)) { try { g.remove(); } catch (e) {} }
		});
		var tex = null;
		if (j.texture) {
			var t = new Texture({ name: j.name });
			t.add(false);
			await t.fromDataURL('data:image/png;base64,' + fs.readFileSync(A + j.texture).toString('base64'));
			t.width = t.img.naturalWidth || t.img.width;
			t.height = t.img.naturalHeight || t.img.height;
			t.uv_width = Project.texture_width;     // 保持 geo 声明的 UV 空间(盔甲 128)
			t.uv_height = Project.texture_height;
			if (t.canvas) {
				t.canvas.width = t.width;
				t.canvas.height = t.height;
				try { t.ctx.drawImage(t.img, 0, 0, t.width, t.height); } catch (e) {}
			}
			Cube.all.forEach(function (c) { for (var k in c.faces) c.faces[k].texture = t.uuid; });
			try { Canvas.updateAllFaces(); } catch (e) {}
			tex = t.width + 'x' + t.height + ' uv' + t.getUVWidth();
		}
		out.push({ name: j.name, project: Project.name, cubes: Cube.all.length, bones: Group.all.length, tex: tex });
	}
	return JSON.stringify(out);
})();
