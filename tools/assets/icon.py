import math
import sys
from pathlib import Path

from PIL import Image, ImageDraw

SIZE = 128
SUPER = 4
OUT = Path(__file__).resolve().parents[2] / "common/src/main/resources/assets/washdown/icon.png"

BG = "#1b1d21"
GRID = "#23262b"
EDGE = "#30343a"
ARM = "#2b2e34"
ARM_EDGE = "#3d4148"
PROP = "#2a2d33"
RING = "#2ec4b6"
HUB = "#c9cdd2"
BODY = "#22252a"
BOX = "#3a3e45"
LANCE = "#d8dce1"
TIP = "#ffbb00"
WATER = "#8fdcff"
WATER_LIGHT = "#e6f6ff"


def c(value, alpha=255):
    value = value.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4)) + (alpha,)


def s(*values):
    return [v * SUPER for v in values]


def rounded(draw, box, radius, fill, outline=None, width=0):
    draw.rounded_rectangle(s(*box), radius=radius * SUPER, fill=c(fill), outline=c(outline) if outline else None, width=width * SUPER)


def arm(draw, x0, y0, x1, y1, width):
    draw.line(s(x0, y0, x1, y1), fill=c(ARM_EDGE), width=int((width + 2) * SUPER))
    draw.line(s(x0, y0, x1, y1), fill=c(ARM), width=int(width * SUPER))


def prop(draw, cx, cy, r):
    draw.ellipse(s(cx - r, cy - r, cx + r, cy + r), fill=c(PROP))
    draw.ellipse(s(cx - r, cy - r, cx + r, cy + r), outline=c(RING), width=int(3.2 * SUPER))
    for k in range(2):
        a = math.radians(35 + 180 * k)
        draw.line(s(cx, cy, cx + math.cos(a) * (r - 5), cy + math.sin(a) * (r - 5)), fill=c("#3a3e45"), width=int(4 * SUPER))
    draw.ellipse(s(cx - 5, cy - 5, cx + 5, cy + 5), fill=c(HUB))
    draw.ellipse(s(cx - 2, cy - 2, cx + 2, cy + 2), fill=c("#5c6168"))


def jet(draw, x, y):
    draw.polygon(s(x - 1.6, y, x + 1.6, y, x + 9, y - 22, x - 9, y - 22), fill=c(WATER, 150))
    draw.polygon(s(x - 0.9, y, x + 0.9, y, x + 4, y - 20, x - 4, y - 20), fill=c(WATER_LIGHT, 230))
    for dx, dy, r in ((-10, -24, 2.2), (-4, -27, 2.6), (3, -26, 2.4), (9, -23, 2.0), (-7, -30, 1.6), (6, -30, 1.7), (0, -32, 1.9)):
        draw.ellipse(s(x + dx - r, y + dy - r, x + dx + r, y + dy + r), fill=c(WATER_LIGHT if r > 2.1 else WATER))


def render():
    big = SIZE * SUPER
    img = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    rounded(draw, (2, 2, SIZE - 2, SIZE - 2), 20, BG, EDGE, 1)
    for i in range(1, 8):
        v = i * SIZE / 8
        draw.line(s(v, 6, v, SIZE - 6), fill=c(GRID), width=SUPER)
        draw.line(s(6, v, SIZE - 6, v), fill=c(GRID), width=SUPER)
    props = [(31, 62), (97, 62), (31, 110), (97, 110)]
    centre = (64, 86)
    for px, py in props:
        prop(draw, px, py, 16)
    for px, py in props:
        arm(draw, centre[0], centre[1], px, py, 8)
        draw.ellipse(s(px - 6, py - 6, px + 6, py + 6), fill=c("#3a3e45"))
        draw.ellipse(s(px - 3.5, py - 3.5, px + 3.5, py + 3.5), fill=c(HUB))
    rounded(draw, (52, 70, 76, 104), 5, BODY, BOX, 1)
    rounded(draw, (55, 78, 73, 96), 3, BOX)
    draw.line(s(59, 100, 69, 100), fill=c(RING), width=int(2 * SUPER))
    draw.line(s(64, 70, 64, 44), fill=c("#9aa0a8"), width=int(4.6 * SUPER))
    draw.line(s(64, 70, 64, 44), fill=c(LANCE), width=int(3 * SUPER))
    rounded(draw, (60.5, 39, 67.5, 45), 1.5, TIP)
    jet(draw, 64, 39)
    return img.resize((SIZE, SIZE), Image.LANCZOS)


def main():
    out = Path(sys.argv[1]) if len(sys.argv) > 1 else OUT
    out.parent.mkdir(parents=True, exist_ok=True)
    render().save(out, format="PNG", optimize=True)
    print(out)


if __name__ == "__main__":
    main()
