#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""把浏览器"网页另存为"的 .htm/.html 抽成纯文本（供 grep/阅读）。
用法:
    py html_text_dump.py <file.htm> [out.txt]                 # 全文转文本
    py html_text_dump.py <file.htm> --grep "68mm|12.7" [span] # 只打印含关键词的片段
"""
import html
import re
import sys


def load(path):
    raw = open(path, "rb").read()
    for enc in ("utf-8", "utf-8-sig", "gbk", "big5", "latin-1"):
        try:
            return raw.decode(enc)
        except UnicodeDecodeError:
            continue
    return raw.decode("utf-8", errors="replace")


def to_text(doc):
    doc = re.sub(r"(?is)<(script|style|noscript)[^>]*>.*?</\1>", " ", doc)
    doc = re.sub(r"(?is)<!--.*?-->", " ", doc)
    # 块级标签转换行，单元格用制表符，便于保留表格结构
    doc = re.sub(r"(?i)</(tr|div|p|li|h1|h2|h3|h4|table|section)>", "\n", doc)
    doc = re.sub(r"(?i)</(td|th)>", "\t", doc)
    doc = re.sub(r"(?i)<br\s*/?>", "\n", doc)
    doc = re.sub(r"(?s)<[^>]+>", "", doc)
    doc = html.unescape(doc)
    doc = re.sub(r"[ \t\u00a0]+", " ", doc)
    doc = re.sub(r"\n\s*\n\s*\n+", "\n\n", doc)
    lines = [ln.strip() for ln in doc.splitlines()]
    return "\n".join(ln for ln in lines if ln)


def main():
    path = sys.argv[1]
    text = to_text(load(path))
    if len(sys.argv) > 2 and sys.argv[2] == "--grep":
        pat = sys.argv[3]
        span = int(sys.argv[4]) if len(sys.argv) > 4 else 300
        rx = re.compile(pat, re.I)
        hits = 0
        for m in rx.finditer(text):
            s = max(0, m.start() - span // 2)
            e = min(len(text), m.end() + span)
            print("----- [%d] -----" % hits)
            print(text[s:e].replace("\n", " | "))
            hits += 1
            if hits >= 30:
                break
        print("\n[命中 %d 处]" % hits)
        return
    out = sys.argv[2] if len(sys.argv) > 2 else path + ".txt"
    open(out, "w", encoding="utf-8").write(text)
    print("写出", out, len(text), "字符")


if __name__ == "__main__":
    main()
