/* Blockbench 侧辅助脚本 (DragonRise 载具容器图标)
 * 载入: eval(require('fs').readFileSync('E:/Dragon_Rise/Dragon_Rise_1201/tools/bb_icon_render.js','utf8'))
 *
 * __renderIcon(outPath, yaw, pitch, margin[, zoomOverride])
 *    用离屏视图渲染"当前活动项目"并存为透明背景 PNG。
 * __renderForProject(projName, outPath, yaw, pitch, margin)
 *    先按名称选中已打开的项目, 再渲染 (避免多标签串项目)。
 * __projList()  列出已打开项目及其贴图。
 *
 * 角度: yaw=135 / pitch=26.565 (atan 1/2) => 2:1 等距, 车头朝右下 (与 SBW 原版图标一致)
 * margin: 模型投影包围盒占可视范围的比例; 注意 getSelectionBounds() 对本批模型偏小,
 *         用它估出的取景会被裁切, 正式出图请走 icon_step_ab/c.js 的像素闭环流程。
 */
(function () {
	/* 世界空间包围盒。
	 * 不用 Canvas.getSelectionBounds(): 经实测它会明显偏小(载具小 1.3~3.1 倍,
	 * 盔甲头盔真值 10.1 单位只量到 2.5), 会导致取景裁切。
	 * 改为遍历每个元素的 mesh, 用 geometry.boundingBox × matrixWorld 求并集,
	 * 结果偏保守(旋转立方体的 AABB 会略大), 对"不裁切"是安全的。
	 */
	function bounds() {
		var els = Cube.all.slice();
		if (typeof Mesh !== 'undefined' && Mesh.all) els = els.concat(Mesh.all);
		var mn = [1e9, 1e9, 1e9], mx = [-1e9, -1e9, -1e9], n = 0;
		els.forEach(function (e) {
			var m = e.mesh;
			if (!m || !m.geometry) return;
			try {
				if (!m.geometry.boundingBox) m.geometry.computeBoundingBox();
				m.updateWorldMatrix(true, false);
				var b = m.geometry.boundingBox.clone().applyMatrix4(m.matrixWorld);
				mn[0] = Math.min(mn[0], b.min.x); mx[0] = Math.max(mx[0], b.max.x);
				mn[1] = Math.min(mn[1], b.min.y); mx[1] = Math.max(mx[1], b.max.y);
				mn[2] = Math.min(mn[2], b.min.z); mx[2] = Math.max(mx[2], b.max.z);
				n++;
			} catch (err) { }
		});
		if (n > 0) {
			return new THREE.Box3(
				new THREE.Vector3(mn[0], mn[1], mn[2]),
				new THREE.Vector3(mx[0], mx[1], mx[2])
			);
		}
		els.forEach(function (e) { e.select(); });
		var sb = Canvas.getSelectionBounds();
		if (Canvas.deselectAll) Canvas.deselectAll();
		return sb;
	}

	function iconView() {
		var off = Preview.all.filter(function (p) { return p.id && p.id.indexOf('mcp_offscreen_') === 0; });
		if (window.__iconViewId) {
			var hit = off.filter(function (p) { return p.id.indexOf(window.__iconViewId) >= 0; })[0];
			if (hit) return hit;
		}
		return off.length ? off[off.length - 1] : null;
	}

	function aim(v, yawDeg, pitchDeg, margin) {
		try { if (v.setProjectionMode) v.setProjectionMode('orthographic'); } catch (e) { }
		var cam = v.camera;
		// 离屏视图的正交视锥默认是 ±600/±400(且 top/bottom 反向), 会让取景算飞。
		// 统一压成与视口等宽高, 于是"内容像素 = 世界尺寸 × zoom", 关系干净。
		var vw = v.width || 1024, vh = v.height || 1024;
		cam.left = -vw / 2; cam.right = vw / 2; cam.top = vh / 2; cam.bottom = -vh / 2;
		cam.updateProjectionMatrix();

		var b = bounds();
		var cx = (b.min.x + b.max.x) / 2, cy = (b.min.y + b.max.y) / 2, cz = (b.min.z + b.max.z) / 2;
		var yaw = yawDeg * Math.PI / 180, pitch = pitchDeg * Math.PI / 180;
		var dist = 3000;
		var dx = Math.cos(pitch) * Math.sin(yaw), dy = Math.sin(pitch), dz = Math.cos(pitch) * Math.cos(yaw);
		cam.up.set(0, 1, 0);
		cam.position.set(cx + dx * dist, cy + dy * dist, cz + dz * dist);
		if (v.controls) v.controls.target.set(cx, cy, cz);
		cam.lookAt(new THREE.Vector3(cx, cy, cz));
		cam.updateMatrixWorld(true);

		var f = new THREE.Vector3(-dx, -dy, -dz).normalize();
		var r = new THREE.Vector3().crossVectors(f, new THREE.Vector3(0, 1, 0)).normalize();
		var u = new THREE.Vector3().crossVectors(r, f).normalize();
		var minx = 1e9, maxx = -1e9, miny = 1e9, maxy = -1e9;
		[b.min.x, b.max.x].forEach(function (x) {
			[b.min.y, b.max.y].forEach(function (y) {
				[b.min.z, b.max.z].forEach(function (z) {
					var ex = x - cam.position.x, ey = y - cam.position.y, ez = z - cam.position.z;
					var sx = r.x * ex + r.y * ey + r.z * ez;
					var sy = u.x * ex + u.y * ey + u.z * ez;
					if (sx < minx) minx = sx; if (sx > maxx) maxx = sx;
					if (sy < miny) miny = sy; if (sy > maxy) maxy = sy;
				});
			});
		});
		var w = maxx - minx, h = maxy - miny;
		var halfW = Math.abs((cam.right - cam.left) / 2) || (vw / 2);
		var halfH = Math.abs((cam.top - cam.bottom) / 2) || (vh / 2);
		cam.zoom = Math.max(0.0001, Math.min(halfW * margin / w, halfH * margin / h));
		cam.updateProjectionMatrix();
		return { box: [+b.min.x.toFixed(2), +b.min.y.toFixed(2), +b.min.z.toFixed(2), +b.max.x.toFixed(2), +b.max.y.toFixed(2), +b.max.z.toFixed(2)], pw: Math.round(w), ph: Math.round(h), zoom: +cam.zoom.toFixed(5) };
	}

	window.__projList = function () {
		var MP = (typeof ModelProject !== 'undefined' && ModelProject.all) ? ModelProject.all : [];
		return MP.map(function (p) {
			return { name: p.name, cubes: (p.cubes || []).length, roots: p.root_group ? p.root_group.children.length : 0, tex: (p.textures || []).map(function (t) { return t.name; }) };
		});
	};

	window.__selectProject = function (name) {
		var MP = (typeof ModelProject !== 'undefined' && ModelProject.all) ? ModelProject.all : [];
		var t = MP.filter(function (p) { return p.name === name; })[0];
		if (!t) return null;
		try { t.select(); } catch (e) { }
		return Project.name;
	};

	window.__renderIcon = function (outPath, yawDeg, pitchDeg, margin, zoomOverride) {
		var fs = require('fs');
		var v = iconView();
		if (!v) return { err: 'no offscreen preview' };
		var info = aim(v, yawDeg, pitchDeg, margin || 0.62);
		if (zoomOverride > 0) {
			v.camera.zoom = zoomOverride;
			v.camera.updateProjectionMatrix();
			info.zoom = zoomOverride;
			info.overridden = true;
		}
		var url = null;
		Canvas.withoutGizmos(function () {
			v.screenshot({ width: 1024, height: 1024 }, function (u) { url = u; });
		});
		if (!url) return { err: 'screenshot returned nothing' };
		fs.writeFileSync(outPath, Buffer.from(url.split(',')[1], 'base64'));
		info.project = Project.name;
		info.tex = Texture.all.map(function (t) { return t.name; });
		info.bytes = url.length;
		info.out = outPath;
		return info;
	};

	window.__renderForProject = function (projName, outPath, yawDeg, pitchDeg, margin) {
		var sel = window.__selectProject(projName);
		if (sel === null) return { err: 'project not found: ' + projName };
		return window.__renderIcon(outPath, yawDeg, pitchDeg, margin);
	};

	/* 精细渲染: 完全绕开 getSelectionBounds 的取景, 由调用方给出缩放与平移。
	 * opts = { margin, zoom, shiftR, shiftU, size }
	 *   zoom    直接指定正交缩放 (省略则用 margin 估算)
	 *   shiftR  沿相机右方向平移相机(世界单位)
	 *   shiftU  沿相机上方向平移相机(世界单位)
	 * 平移相机与目标同步, 保持视线方向不变, 仅移动取景中心。
	 */
	window.__renderShot = function (projName, outPath, yawDeg, pitchDeg, opts) {
		opts = opts || {};
		var sel = window.__selectProject(projName);
		if (sel === null) return { err: 'project not found: ' + projName };
		var fs = require('fs');
		var v = iconView();
		if (!v) return { err: 'no offscreen preview' };
		var info = aim(v, yawDeg, pitchDeg, opts.margin || 0.62);
		var cam = v.camera;
		if (opts.shiftR || opts.shiftU) {
			var yaw = yawDeg * Math.PI / 180, pitch = pitchDeg * Math.PI / 180;
			var f = new THREE.Vector3(-Math.cos(pitch) * Math.sin(yaw), -Math.sin(pitch), -Math.cos(pitch) * Math.cos(yaw)).normalize();
			var r = new THREE.Vector3().crossVectors(f, new THREE.Vector3(0, 1, 0)).normalize();
			var u = new THREE.Vector3().crossVectors(r, f).normalize();
			var d = new THREE.Vector3()
				.addScaledVector(r, opts.shiftR || 0)
				.addScaledVector(u, opts.shiftU || 0);
			// 只移动注视点: 控制器的 update() 会据球形偏移重算相机位置,
			// 若同时改位置会被覆盖(实测位移为0), 故仅改 target。
			if (v.controls && v.controls.target) {
				v.controls.target.add(d);
				v.controls.update();
			} else {
				cam.position.add(d);
			}
			cam.updateMatrixWorld(true);
			info.shift = [opts.shiftR || 0, opts.shiftU || 0];
		}
		if (opts.zoom > 0) {
			cam.zoom = opts.zoom;
			cam.updateProjectionMatrix();
			info.zoom = opts.zoom;
		}
		var size = opts.size || 1024;
		var url = null;
		Canvas.withoutGizmos(function () {
			v.screenshot({ width: size, height: size }, function (u) { url = u; });
		});
		if (!url) return { err: 'screenshot returned nothing' };
		fs.writeFileSync(outPath, Buffer.from(url.split(',')[1], 'base64'));
		info.project = Project.name;
		info.bytes = url.length;
		info.out = outPath;
		return info;
	};
})();
