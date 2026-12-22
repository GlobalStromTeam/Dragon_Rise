"""Review plates from the rendered geometry. Run render.py first."""

from mesh import ART
from PIL import Image, ImageChops, ImageDraw, ImageFont
from render import WORK

paper = "#ebece5"
ink = "#26332e"
soft = "#59665a"
red = "#a43b2c"


def letter(page, xy, text, size, color=ink, face="bahnschrift.ttf"):
    ImageDraw.Draw(page).text(xy, text, font=ImageFont.truetype(face, size), fill=color, anchor="lt")


def rule(page, x, y, w):
    ImageDraw.Draw(page).line((x, y, x + w, y), fill="#bcc1b7", width=2)


def place(page, name, rect, margin=3):
    im = Image.open(WORK / (name + ".png")).convert("RGB")
    crop = im.crop(ImageChops.difference(im, Image.new("RGB", im.size, paper)).getbbox())
    x, y, w, h = rect
    crop.thumbnail((w - margin * 2, h - margin * 2), Image.Resampling.LANCZOS)
    page.paste(crop, (x + (w - crop.width) // 2, y + (h - crop.height) // 2))


def label(page, xy, caption):
    letter(page, xy, caption, 21, soft, "msyh.ttc")


def plates():
    sheet = Image.new("RGB", (1760, 1260), paper)
    letter(sheet, (58, 42), "DRAGON RISE     /     MIL", 25)
    letter(sheet, (1470, 42), "01    AIRFRAMES", 23, red)
    rule(sheet, 58, 92, 1644)
    for i, (name, heading, seats) in enumerate(
        [
            ("mi4", "Mi-4", "双人驾驶舱  /  8 个载员座位"),
            ("mi8", "Mi-8", "双人驾驶舱  /  2 个机枪席  /  10 个载员座位"),
        ]
    ):
        y = 114 + 560 * i
        place(sheet, name + "_hero", (32, y, 1076, 510))
        letter(sheet, (1138, y + 39), heading, 64)
        label(sheet, (1141, y + 130), seats)
        place(sheet, name + "_side", (1127, y + 184, 585, 187))
        letter(
            sheet,
            (1141, y + 410),
            "4 BLADES     /     21.00 M" if not i else "5 BLADES     /     21.30 M",
            23,
            soft,
        )
        if i == 0:
            rule(sheet, 58, y + 531, 1644)
    rule(sheet, 58, 1206, 1644)
    letter(sheet, (58, 1226), "FORGE    /    1.20.1", 15, soft)
    letter(sheet, (1498, 1226), "OFFLINE MODEL REVIEW", 15, soft)
    sheet.save(ART / "overview.png")
    sheet = Image.new("RGB", (1760, 1470), paper)
    letter(sheet, (58, 42), "DRAGON RISE     /     MIL", 25)
    letter(sheet, (1470, 42), "02    INTERIORS", 23, red)
    rule(sheet, 58, 92, 1644)
    for i, name in enumerate(["mi4", "mi8"]):
        x = 58 + 846 * i
        letter(sheet, (x, 128), ["Mi-4", "Mi-8"][i], 42)
        label(sheet, (x + 140, 142), "驾驶舱与运输舱剖视")
        place(sheet, name + "_deck", (x, 191, 790, 378))
        place(sheet, name + "_cabin", (x, 599, 790, 453))
    rule(sheet, 58, 1087, 1644)
    place(sheet, "pkm", (42, 1103, 870, 336))
    letter(sheet, (964, 1173), "Mi-8    /    PKM", 44)
    label(sheet, (967, 1256), "第 3 席操作左枪，第 4 席操作右枪。")
    label(sheet, (967, 1306), "每挺 100 发，独立瞄准、射击与装填。")
    label(sheet, (967, 1356), "每侧水平转动 ±56°，俯角 42°，仰角 23°。")
    sheet.save(ART / "interiors.png")
    for name in ["overview", "interiors"]:
        im = Image.open(ART / (name + ".png"))
        im.thumbnail((860, 770))
        im.save(WORK / (name + ".png"))


if __name__ == "__main__":
    plates()
