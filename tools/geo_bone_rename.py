#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""按 SuperbWarfare 命名规范重命名 geo.json 中的骨骼（同时修正 parent 引用）。
用法:
    py tools/geo_bone_rename.py <geo.json> Old=New [Old2=New2 ...] [--dry]

只做文本级替换，命中形如 "name": "Old" / "parent": "Old" 的键值，不改动文件其它格式。
"""
import re
import shutil
import sys


def main():
    args = [a for a in sys.argv[1:] if a != "--dry"]
    dry = "--dry" in sys.argv
    path = args[0]
    pairs = []
    for a in args[1:]:
        if "=" not in a:
            print("跳过非法参数:", a)
            continue
        old, new = a.split("=", 1)
        pairs.append((old, new))

    src = open(path, encoding="utf-8").read()
    out = src
    report = []
    for old, new in pairs:
        n_name = len(re.findall(r'"name"\s*:\s*"%s"' % re.escape(old), out))
        n_parent = len(re.findall(r'"parent"\s*:\s*"%s"' % re.escape(old), out))
        out = re.sub(r'("name"\s*:\s*")%s(")' % re.escape(old), r"\g<1>%s\g<2>" % new, out)
        out = re.sub(r'("parent"\s*:\s*")%s(")' % re.escape(old), r"\g<1>%s\g<2>" % new, out)
        report.append("  %-26s -> %-28s (name x%d, parent x%d)" % (old, new, n_name, n_parent))

    if out == src:
        print("没有任何改动:", path)
        return
    if dry:
        print("(dry-run) 将要修改", path)
    else:
        shutil.copyfile(path, path + ".bak")
        open(path, "w", encoding="utf-8").write(out)
        print("已写入", path, " 备份:", path + ".bak")
    for line in report:
        print(line)


if __name__ == "__main__":
    main()
