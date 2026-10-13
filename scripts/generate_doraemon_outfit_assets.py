"""Create new pixel textures in vanilla armor UVs; original image/ artwork is never modified."""
from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
TEXTURES = ROOT / "src/main/resources/assets/doraemon_gadgets/textures"
COLORS = {".": (0, 0, 0, 0), "B": (0, 151, 216, 255), "D": (0, 85, 142, 255),
          "L": (68, 192, 235, 255), "W": (250, 251, 245, 255), "S": (182, 213, 223, 255),
          "R": (221, 39, 37, 255), "Y": (255, 210, 47, 255), "K": (28, 38, 44, 255)}

ICONS = {
    "doraemon_hood": [
        ".....DDDDDD.....", "...DDBBLLBBDD...", "..DBBBBBBBBBBD..", ".DBBWWWWWWWWBBD.",
        ".DBWWKWWWWKWWBD.", "DBBWWKWWWWKWWBBD", "DBWWWWWRRWWWWWBD", "DBKKWWWRRWWWKKBD",
        "DBWWWKKKKKKWWWBD", "DBKKWWWWWWWWKKBD", ".DBWWKWWWWKWWBD.", ".DBWWWKKKKWWWBD.",
        "..DBWWWWWWWWBD..", "...DDBBBBBBDD...", ".....RRRRRR.....", "......YYY......."],
    "doraemon_chestplate": [
        "...DBD....DBD...", "..DBBBRRRRBBBD..", ".DBBBBRYYRBBBBD.", "DBBBBBWYYWBBBBBD",
        "DBBBWWWWWWWWBBBD", "DBBBWWSWWWWWWBBD", "DBBBWWWWWWWWWBBD", "DWWBWWWKKKWWWBWD",
        "DSWBBWWWWWWSBWSD", ".DDBBWWWWWWBBDD.", "...BBWWWWWWBB...", "...BBWWWWSWBB...",
        "...BBBWSSWBBB...", "...BBBBBBBBBB...", "...DBBBBBBBBD...", "....DDDDDDDD...."],
    "doraemon_leggings": [
        "...DDDDDDDDDD...", "...DBBLLLLBBD...", "...DBBBBBBBBD...", "...DBBBBBBBBD...",
        "...DBBBDDBBBD...", "...DBBD..DBBD...", "...DBBD..DBBD...", "...DBBD..DBBD...",
        "...DBBD..DBBD...", "...DBBD..DBBD...", "...DBBD..DBBD...", "...DBBD..DBBD...",
        "...DBBD..DBBD...", "...DBBD..DBBD...", "...DBBD..DBBD...", "...DDDD..DDDD..."],
    "doraemon_boots": [
        "................", "................", "....DDD..DDD....", "....DWD..DWD....",
        "....DWD..DWD....", "....DWD..DWD....", "....DWD..DWD....", "....DWD..DWD....",
        "...DWWD..DWWD...", "..DWWWDD.DWWWD..", ".DWWWWWD.DWWWWD.", ".DWWWWWDDWWWWWD.",
        ".DSSSSSDDSSSSSD.", "..DDDDD..DDDDD..", "................", "................"]}


def save(image, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    print(path.relative_to(ROOT))


def generate():
    for name, rows in ICONS.items():
        assert len(rows) == 16 and all(len(row) == 16 for row in rows), name
        image = Image.new("RGBA", (16, 16))
        image.putdata([COLORS[pixel] for row in rows for pixel in row])
        save(image, TEXTURES / "item" / (name + ".png"))
    armor = Image.new("RGBA", (128, 64))
    draw = ImageDraw.Draw(armor)
    draw.rectangle((0, 0, 63, 31), fill=COLORS["B"])
    draw.rectangle((16, 0, 31, 15), fill=COLORS["L"])
    draw.ellipse((17, 17, 30, 31), fill=COLORS["W"])
    draw.rectangle((20, 19, 23, 24), fill=COLORS["W"])
    draw.rectangle((25, 19, 28, 24), fill=COLORS["W"])
    draw.rectangle((22, 21, 23, 24), fill=COLORS["K"])
    draw.rectangle((25, 21, 26, 24), fill=COLORS["K"])
    draw.rectangle((23, 24, 26, 26), fill=COLORS["R"])
    draw.line((24, 27, 24, 29), fill=COLORS["K"])
    draw.line((20, 29, 28, 29), fill=COLORS["K"])
    for y in (26, 28):
        draw.line((17, y, 21, y), fill=COLORS["K"])
        draw.line((27, y, 30, y), fill=COLORS["K"])
    draw.rectangle((32, 32, 79, 63), fill=COLORS["B"])
    draw.rectangle((32, 40, 79, 43), fill=COLORS["R"])
    draw.ellipse((41, 44, 54, 62), fill=COLORS["W"])
    draw.arc((44, 53, 52, 60), 0, 180, fill=COLORS["S"], width=1)
    draw.ellipse((46, 43, 50, 48), fill=COLORS["Y"])
    draw.line((46, 46, 50, 46), fill=COLORS["K"])
    draw.rectangle((48, 47, 48, 48), fill=COLORS["K"])
    draw.rectangle((80, 32, 111, 63), fill=COLORS["B"])
    draw.rectangle((80, 59, 111, 63), fill=COLORS["W"])
    draw.rectangle((0, 56, 31, 63), fill=COLORS["W"])
    draw.rectangle((0, 62, 31, 63), fill=COLORS["S"])
    save(armor, TEXTURES / "models/armor/doraemon_layer_1.png")
    leggings = Image.new("RGBA", (128, 64))
    draw = ImageDraw.Draw(leggings)
    draw.rectangle((0, 32, 31, 63), fill=COLORS["B"])
    draw.rectangle((32, 56, 79, 63), fill=COLORS["B"])
    draw.rectangle((0, 40, 31, 41), fill=COLORS["D"])
    save(leggings, TEXTURES / "models/armor/doraemon_layer_2.png")


if __name__ == "__main__":
    generate()
