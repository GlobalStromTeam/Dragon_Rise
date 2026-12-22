#!/usr/bin/env python3
"""DragonRise 载具容器图标流水线 (Blockbench 渲染 + Python 取景校验出图)。

配合 tools/icon_jobs.json 使用, 完整流程见 tools/载具图标渲染流程.md。

子命令:
  solve   由 _fit/zooms_ab.json 反解目标缩放 -> _fit/targets.json (含裁切安全性判定)
  check   终检: c/d 内容尺寸比值须≈2 (未裁切), 并打印 c 的四边留白
  build   裁剪内容边界并缩放到 128x128, 写入游戏读取的 superbwarfare 命名空间
  sync    把 build 结果同步到 build/resources/main, 开发客户端免跑 Gradle
  review  生成对照预览图 (新图 vs tools/_ref 里的旧图标)

用法: python tools/vehicle_icon_pipeline.py solve
      python tools/vehicle_icon_pipeline.py solve icon_jobs_armor.json   # 换用其它配置
"""
import json
import os
import sys

import numpy as np
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
T = os.path.join(ROOT, "tools")
FIT = os.path.join(T, "_fit")
REF = os.path.join(T, "_ref")
ASSETS_SRC = os.path.join(ROOT, "src", "main", "resources", "assets")
ASSETS_BUILD = os.path.join(ROOT, "build", "resources", "main", "assets")
# 载具集装箱图标必须放 superbwarfare 命名空间：SBW 的 ContainerItemDecorator 把命名空间
# 写死成 superbwarfare 再拼 textures/vehicle_icon/container/<vehicleId>.png，放别处不生效。
# 非载具目标（如物品图标）在 jobs 里用 "dest" 覆盖，值为 assets/ 下的相对目录。
DEFAULT_DEST = "superbwarfare/textures/vehicle_icon/container"


def icon_path(job, root):
    return os.path.join(root, job.get("dest", DEFAULT_DEST), job["name"] + ".png")


CFG_NAME = "icon_jobs.json"


def stem():
    """配置文件名(去扩展名), 用于区分不同批次在 _fit 下的中间文件。"""
    return os.path.splitext(CFG_NAME)[0]


def cfg():
    with open(os.path.join(T, CFG_NAME), encoding="utf-8") as f:
        return json.load(f)


def box(path):
    """内容框 (x0, y0, x1, y1); 全透明返回 None"""
    if not os.path.exists(path):
        return None
    a = np.array(Image.open(path).convert("RGBA"))[:, :, 3]
    ys, xs = np.where(a > 8)
    if len(xs) == 0:
        return None
    return int(xs.min()), int(ys.min()), int(xs.max()), int(ys.max())


def size(path):
    b = box(path)
    return None if b is None else (b[2] - b[0] + 1, b[3] - b[1] + 1)


def solve():
    c = cfg()
    with open(os.path.join(FIT, stem() + "_zooms.json"), encoding="utf-8") as f:
        ab = json.load(f)
    target_px = c["fill"] * c["canvas"]
    targets, unsafe = {}, []
    print(f"{'模型':14s} {'基准内容':>12s} {'a/b 比':>13s} {'判定':>6s} {'目标zoom':>9s}")
    for j in c["jobs"]:
        n = j["name"]
        za, sa, sb = ab[n]["za"], size(os.path.join(FIT, n + "_a.png")), size(os.path.join(FIT, n + "_b.png"))
        if not sa or not sb:
            print(f"{n:14s} 缺少基准渲染, 跳过")
            unsafe.append(n)
            continue
        rw, rh = sa[0] / sb[0], sa[1] / sb[1]
        # 基准图内容只有一两百像素, 取整误差会到 ±2%, 故用 1.90 做预检;
        # 真正判定裁切以 check 的大尺寸 c/d 比值(≈2.000)为准。
        safe = rw > 1.90 and rh > 1.90
        zt = za * target_px / max(sa)
        targets[n] = {"project": j["project"], "yaw": c["yaw"], "pitch": c["pitch"], "target": round(zt, 6)}
        if not safe:
            unsafe.append(n)
        print(f"{n:14s} {sa[0]:>4d}x{sa[1]:<7d} {rw:6.3f}/{rh:<6.3f} {'安全' if safe else '裁切!':>6s} {zt:9.5f}")
    if not os.path.isdir(FIT):
        os.makedirs(FIT, exist_ok=True)
    with open(os.path.join(FIT, stem() + "_targets.json"), "w", encoding="utf-8") as f:
        json.dump(targets, f, indent=2, ensure_ascii=False)
    print(f"\n已写出 {os.path.join(FIT, stem() + '_targets.json')}")
    if unsafe:
        print(f"注意: {', '.join(unsafe)} 在基准缩放下仍被裁切 -> 把 icon_jobs.json 的 marginA/marginB 调小后重跑步骤 A")
        return 1
    return 0


def check():
    c = cfg()
    print(f"{'模型':14s} {'c 内容':>12s} {'d 内容':>12s} {'比W':>6s} {'比H':>6s} {'留白 左/上/右/下':>20s}  判定")
    ok = True
    for j in c["jobs"]:
        n = j["name"]
        pc, pd = os.path.join(FIT, n + "_c.png"), os.path.join(FIT, n + "_d.png")
        sc, sd, bc = size(pc), size(pd), box(pc)
        if not sc or not sd or not bc:
            print(f"{n:14s} 缺少渲染, 跳过")
            ok = False
            continue
        rw, rh = sc[0] / sd[0], sc[1] / sd[1]
        w, h = c["canvas"], c["canvas"]
        m = (bc[0], bc[1], w - 1 - bc[2], h - 1 - bc[3])
        good = rw > 1.95 and rh > 1.95 and min(m) > 8
        ok = ok and good
        print(f"{n:14s} {sc[0]:>4d}x{sc[1]:<7d} {sd[0]:>4d}x{sd[1]:<7d} {rw:6.3f} {rh:6.3f} "
              f"{m[0]:>5d}/{m[1]:>4d}/{m[2]:>4d}/{m[3]:>4d}  {'通过' if good else '不通过'}")
    print("\n全部通过, 可以 build" if ok else "\n存在不通过项: 比值<1.95 说明仍被裁切, 留白<=8 说明太贴边")
    return 0 if ok else 1


def build():
    c = cfg()
    for j in c["jobs"]:
        n = j["name"]
        size_px = j.get("size", c["finalSize"])
        fill = c["finalFill"]
        src = os.path.join(FIT, n + "_c.png")
        b = box(src)
        if not b:
            print(f"[SKIP] 无内容: {src}")
            continue
        im = Image.open(src).convert("RGBA").crop((b[0], b[1], b[2] + 1, b[3] + 1))
        w, h = im.size
        r = min(size_px * fill / w, size_px * fill / h)
        nw, nh = max(1, round(w * r)), max(1, round(h * r))
        out = Image.new("RGBA", (size_px, size_px), (0, 0, 0, 0))
        out.paste(im.resize((nw, nh), Image.LANCZOS), ((size_px - nw) // 2, (size_px - nh) // 2))
        p = icon_path(j, ASSETS_SRC)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        out.save(p)
        print(f"[OK] {n}.png  {w}x{h} -> {nw}x{nh}  ->  assets/{os.path.relpath(p, ASSETS_SRC)}")


def sync():
    """把 src 里的图标同步到 build/resources/main, 免去跑 Gradle 就能在开发客户端看到。"""
    import shutil
    c = cfg()
    for j in c["jobs"]:
        s = icon_path(j, ASSETS_SRC)
        if not os.path.exists(s):
            print(f"[SKIP] 无源文件: {s}")
            continue
        d = icon_path(j, ASSETS_BUILD)
        os.makedirs(os.path.dirname(d), exist_ok=True)
        shutil.copyfile(s, d)
        print(f"[OK] {j['name']}.png -> assets/{os.path.relpath(d, ASSETS_BUILD)}  {os.path.getsize(d)}B")


def _font(px):
    for p in [r"C:\Windows\Fonts\msyh.ttc", r"C:\Windows\Fonts\arial.ttf"]:
        if os.path.exists(p):
            try:
                from PIL import ImageFont
                return ImageFont.truetype(p, px)
            except Exception:
                pass
    from PIL import ImageFont
    return ImageFont.load_default()


def review():
    from PIL import ImageDraw
    c = cfg()
    jobs = c["jobs"]
    cell, pad, lab_h, row_lab = 300, 16, 40, 130
    f_t, f_c = _font(26), _font(22)
    W = row_lab + len(jobs) * (cell + pad) + pad
    H = lab_h + 2 * (cell + lab_h + pad) + pad
    sheet = Image.new("RGB", (W, H), (250, 250, 252))
    d = ImageDraw.Draw(sheet)
    d.text((pad, 10), f"DragonRise 载具容器图标 · 对照预览 ({c['finalSize']}x{c['finalSize']})", font=f_t, fill=(20, 20, 30))

    def checker():
        im = Image.new("RGB", (cell, cell), (245, 245, 245))
        dd = ImageDraw.Draw(im)
        for y in range(0, cell, 10):
            for x in range(0, cell, 10):
                if ((x // 10) + (y // 10)) % 2:
                    dd.rectangle([x, y, x + 9, y + 9], fill=(220, 220, 220))
        return im

    for r, rl in enumerate(["新生成", "旧图标(参考)"]):
        ry = lab_h + r * (cell + lab_h + pad)
        d.text((pad, ry + cell // 2 - 14), rl, font=f_c, fill=(60, 60, 80))
        for i, j in enumerate(jobs):
            cx = row_lab + pad + i * (cell + pad)
            sheet.paste(checker(), (cx, ry))
            if r == 0:
                d.text((cx, ry - 34), j.get("label", j["name"]), font=f_c, fill=(20, 20, 40))
                path = icon_path(j, ASSETS_SRC)
            else:
                path = os.path.join(REF, j["ref"] + ".png") if j.get("ref") else None
            if path and os.path.exists(path):
                im = Image.open(path).convert("RGBA").resize((cell, cell), Image.LANCZOS)
                sheet.paste(im, (cx, ry), im)
            elif r == 1:
                d.text((cx + 70, ry + cell // 2 - 12), "无参考", font=f_c, fill=(150, 150, 160))
    out = os.path.join(T, "icon_review.png" if stem() == "icon_jobs" else f"icon_review_{stem()}.png")
    sheet.save(out)
    print(f"[OK] {out}  {sheet.size[0]}x{sheet.size[1]}")


if __name__ == "__main__":
    cmd = sys.argv[1] if len(sys.argv) > 1 else ""
    if len(sys.argv) > 2:
        CFG_NAME = sys.argv[2]
    table = {"solve": solve, "check": check, "build": build, "sync": sync, "review": review}
    if cmd not in table:
        print(__doc__)
        sys.exit(2)
    sys.exit(table[cmd]() or 0)
