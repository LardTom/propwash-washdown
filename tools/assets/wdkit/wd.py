import json
import math
import warnings
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFont

import kit
import paint
import render

REPO = Path(__file__).resolve().parents[3]
RES = REPO / "common/src/main/resources"
ASSETS = RES / "assets/washdown"
ART = REPO / "art"
NS = "washdown"
warnings.filterwarnings("ignore", category=RuntimeWarning, message=".*encountered in matmul")
PREVIEW = Path.home() / "Downloads/Propwash/washdown-vorschau"

AMBER = "#ffbb00"
AMBER_DARK = "#cc9400"
INK = "#0f1114"

WD4 = {
    "com_y": 420.0,
    "motor_r": 447.5,
    "arm_angles": (45.0, 135.0, -135.0, -45.0),
    "spins": (1, -1, 1, -1),
    "prop_y": 487.5,
    "prop_d": 533.0,
    "hull_x": 112.5,
    "hull_y": (375.0, 468.75),
    "hull_z": 156.25,
    "rail_x": (112.5, 181.25),
    "rail_y": (412.5, 450.0),
    "rail_z": 250.0,
    "arm_root_r": 200.0,
    "arm_root_y": 437.5,
    "arm_w": 50.0,
    "arm_end_y": 400.0,
    "pod_y": (368.75, 431.25),
    "motor_y": (431.25, 475.0),
    "motor_d": 100.0,
    "leg_x": 146.875,
    "leg_top": 412.5,
    "skid_z": 218.75,
    "box_x": 78.125,
    "box_y": (162.5, 312.5),
    "box_z": (-75.0, 112.5),
    "hose_port": (0.0, 120.0, 0.0),
    "pivot": (0.0, 140.0, -50.0),
    "lance_len": 800.0,
    "nozzle": (0.0, 140.0, -850.0),
    "tilt": (-40.0, 20.0),
    "nav_cam": (0.0, 359.375, -171.875),
    "fpv": (100.0, 270.0, 100.0),
}


def wd4_arm_point(angle_deg, r=None):
    r = WD4["motor_r"] if r is None else r
    a = math.radians(angle_deg)
    return r * math.sin(a), -r * math.cos(a)


def wd4_rotors():
    out = []
    for ang, spin in zip(WD4["arm_angles"], WD4["spins"]):
        x, z = wd4_arm_point(ang)
        out.append((x, WD4["prop_y"], z, spin))
    return out


def c(value):
    return paint.hexc(value)


def side_light(region, base, top=1.25, bottom=0.7):
    h, w = region.shape[:2]
    if h >= 3:
        region[0, :, :3] = paint.shade(base, top)
        region[h - 1, :, :3] = paint.shade(base, bottom)


def lacquer(color, speck=0.03):
    base = c(color)

    def painter(region, ctx):
        h, w = region.shape[:2]
        paint.fill(region, base)
        paint.noise(region, ctx, speck)
        if ctx.side == "top":
            if w >= 3 and h >= 3:
                paint.edges(region, paint.shade(base, 1.22), paint.shade(base, 0.74))
        elif ctx.side == "side":
            side_light(region, base)
        else:
            region[..., :3] = paint.shade(region[..., :3], 0.8)

    return painter


def carbon(color="#2c3137"):
    base = c(color)

    def painter(region, ctx):
        h, w = region.shape[:2]
        paint.fill(region, base)
        yy, xx = np.mgrid[0:h, 0:w]
        weave = ((xx + yy) % 2) == 0
        region[weave, :3] = paint.shade(base, 1.12)
        paint.noise(region, ctx, 0.025)
        if ctx.side == "top" and h >= 2:
            region[0, :, :3] = paint.shade(base, 1.45)
        elif ctx.side == "side" and h >= 2:
            region[0, :, :3] = paint.shade(base, 1.4)
            region[h - 1, :, :3] = paint.shade(base, 0.7)
        elif ctx.side == "bottom":
            region[..., :3] = paint.shade(region[..., :3], 0.78)

    return painter


def metal(color, brushed=True):
    base = c(color)

    def painter(region, ctx):
        h, w = region.shape[:2]
        paint.fill(region, base)
        if brushed:
            for y in range(h):
                region[y, :, :3] = paint.shade(base, 1.0 + 0.06 * ctx.rng.normal())
        paint.noise(region, ctx, 0.02)
        if ctx.side == "top" and w >= 3 and h >= 3:
            paint.edges(region, paint.shade(base, 1.25), paint.shade(base, 0.72))
        elif ctx.side == "side":
            side_light(region, base, 1.3, 0.68)
        elif ctx.side == "bottom":
            region[..., :3] = paint.shade(region[..., :3], 0.78)

    return painter


def rubber(color="#26272a"):
    base = c(color)

    def painter(region, ctx):
        paint.fill(region, base)
        paint.noise(region, ctx, 0.07)
        if ctx.side == "side":
            side_light(region, base, 1.35, 0.8)

    return painter


def hazard(region, ctx):
    h, w = region.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w]
    band = ((xx + yy) // 2) % 2 == 0
    paint.fill(region, c(INK))
    region[band, :3] = c(AMBER)
    paint.noise(region, ctx, 0.03)


def lamp(color, core="#ffffff"):
    base = c(color)
    hot = c(core)

    def painter(region, ctx):
        h, w = region.shape[:2]
        paint.fill(region, base)
        if w >= 3 and h >= 3:
            region[h // 2, w // 2, :3] = paint.mix(base, hot, 0.7)
        elif ctx.side != "bottom":
            region[0, 0, :3] = paint.mix(base, hot, 0.45)

    return painter


def glass(color="#152434"):
    base = c(color)

    def painter(region, ctx):
        h, w = region.shape[:2]
        paint.fill(region, base)
        for y in range(h):
            region[y, :, :3] = paint.shade(base, 1.25 - 0.4 * y / max(1, h - 1))
        if w >= 2 and h >= 2:
            region[0, 0, :3] = c("#9fd4ff")

    return painter


def hdpe(color="#dfe3e0"):
    base = c(color)

    def painter(region, ctx):
        h, w = region.shape[:2]
        paint.fill(region, base)
        paint.noise(region, ctx, 0.025)
        if ctx.side == "side":
            side_light(region, base, 1.06, 0.82)
        elif ctx.side == "top" and w >= 3 and h >= 3:
            paint.edges(region, paint.shade(base, 1.05), paint.shade(base, 0.82))

    return painter


def dirt_fill(region, ctx):
    h, w = region.shape[:2]
    cols = [c("#5b3f26"), c("#6f4d2e"), c("#4a3220"), c("#7c5a37")]
    for y in range(h):
        for x in range(w):
            region[y, x, :3] = cols[int(ctx.rng.integers(0, 4))]
    region[..., 3] = 255


MATERIALS = {
    "hull": lacquer("#3a3f47"),
    "hull_dark": lacquer("#24282e"),
    "hull_mid": lacquer("#4b525c"),
    "hull_light": lacquer("#7c8692"),
    "amber": lacquer(AMBER, 0.025),
    "amber_dark": lacquer(AMBER_DARK, 0.025),
    "carbon": carbon(),
    "carbon_light": carbon("#3d434b"),
    "steel": metal("#b4bcc5"),
    "steel_dark": metal("#6b737d"),
    "brass": metal("#c9a24a"),
    "rubber": rubber(),
    "rubber_light": rubber("#3a3b3f"),
    "hazard": hazard,
    "lamp_red": lamp("#ff3b30", "#ffd0c8"),
    "lamp_green": lamp("#2ee06d", "#d8ffe4"),
    "lamp_white": lamp("#eef2f6", "#ffffff"),
    "lamp_amber": lamp("#ffb000", "#fff0b8"),
    "lens": glass("#0e1a2a"),
    "glass": glass(),
    "radar": lacquer("#d4dae1", 0.02),
    "white": lacquer("#e8eaec", 0.02),
    "hdpe": hdpe(),
    "dirt": dirt_fill,
    "panel": lacquer("#1d2127", 0.02),
    "signal_red": lacquer("#d8453c", 0.03),
    "signal_green": lacquer("#2fae6a", 0.03),
}

for _name, _painter in MATERIALS.items():
    paint.register(_name, _painter)


def named(name, fn):
    fn.__name__ = "wd_" + name
    return fn


def combo(name, *fns):
    def fn(region, ctx):
        for f in fns:
            f(region, ctx)

    return named(name, fn)


def pixels(name, points):
    def fn(region, ctx):
        h, w = region.shape[:2]
        for fx, fy, color in points:
            x = min(w - 1, max(0, int(round(fx * (w - 1)))))
            y = min(h - 1, max(0, int(round(fy * (h - 1)))))
            region[y, x, :3] = c(color)
            region[y, x, 3] = 255

    return named(name, fn)


def row(name, fy, color, x0=0.0, x1=1.0):
    def fn(region, ctx):
        h, w = region.shape[:2]
        y = min(h - 1, max(0, int(round(fy * (h - 1)))))
        a, b = int(round(x0 * w)), max(int(round(x0 * w)) + 1, int(round(x1 * w)))
        region[y, a:b, :3] = c(color)
        region[y, a:b, 3] = 255

    return named(name, fn)


def col(name, fx, color, y0=0.0, y1=1.0):
    def fn(region, ctx):
        h, w = region.shape[:2]
        x = min(w - 1, max(0, int(round(fx * (w - 1)))))
        a, b = int(round(y0 * h)), max(int(round(y0 * h)) + 1, int(round(y1 * h)))
        region[a:b, x, :3] = c(color)
        region[a:b, x, 3] = 255

    return named(name, fn)


def model_path(model_id):
    ns, path = model_id.split(":", 1)
    return ASSETS / "models" / f"{path}.json"


def texture_path(sprite):
    ns, path = sprite.split(":", 1)
    return ASSETS / "textures" / f"{path}.png"


def write_model(model, display=None, bbmodel=None, gui_light="side"):
    if model.image is None and not model.extra_textures:
        model.pack()
    if not model.extra_textures:
        kit.save_png(texture_path(model.texture_id), model.image)
    kit.dump_json(model_path(model.model_id), model.to_json(display, gui_light))
    if bbmodel:
        ART.mkdir(parents=True, exist_ok=True)
        (ART / f"{bbmodel}.bbmodel").write_text(json.dumps(model.to_bbmodel(display, bbmodel), indent=1) + "\n",
                                                 encoding="utf-8")
    render.clear_cache()


def model_node(model_id):
    return {"type": "minecraft:model", "model": model_id}


def scaled_node(model_id, pre):
    node = model_node(model_id)
    if abs(pre - 1.0) > 1e-6:
        t = round(0.5 - 0.5 * pre, 5)
        node["transformation"] = {
            "left_rotation": [0.0, 0.0, 0.0, 1.0],
            "right_rotation": [0.0, 0.0, 0.0, 1.0],
            "scale": [pre, pre, pre],
            "translation": [t, t, t],
        }
    return node


def write_item(name, model_id, pre=1.0, cases=None):
    node = scaled_node(model_id, pre)
    if cases:
        node = {"type": "minecraft:select", "property": "minecraft:display_context",
                "cases": [{"when": when, "model": model_node(mid)} for when, mid in cases], "fallback": node}
    kit.dump_json(ASSETS / "items" / f"{name}.json", {"model": node})


def write_render_item(name, model_id):
    kit.dump_json(ASSETS / "items" / "render" / f"{name}.json", {"model": model_node(model_id)})


def item_pre(name):
    path = ASSETS / "items" / f"{name}.json"
    if not path.exists():
        return 1.0
    node = json.loads(path.read_text())["model"]
    if node.get("type") == "minecraft:select":
        node = node["fallback"]
    t = node.get("transformation")
    return t["scale"][0] if t else 1.0


HAND = {
    "thirdperson_righthand": ((70, 45, 0), (0, 2.5, 0.5)),
    "thirdperson_lefthand": ((70, 225, 0), (0, 2.5, 0.5)),
    "firstperson_righthand": ((10, 45, 0), (1.13, 3.2, 1.13)),
    "firstperson_lefthand": ((10, 225, 0), (1.13, 3.2, 1.13)),
}


def display_for(model, gui_rotation=(30, 225, 0), gui_px=15.0, targets=None, rotations=None, offsets=None):
    pts = np.concatenate([el.corners() for el in model.elements])
    lo, hi = pts.min(axis=0), pts.max(axis=0)
    center = (lo + hi) / 2.0
    tg = {"gui": gui_px, "ground": 8.0, "fixed": 14.0, "head": 12.0,
          "thirdperson_righthand": 10.0, "thirdperson_lefthand": 10.0,
          "firstperson_righthand": 11.0, "firstperson_lefthand": 11.0}
    tg.update(targets or {})
    rots = {"gui": tuple(gui_rotation), "ground": (0, 0, 0), "fixed": (0, 180, 0), "head": (0, 0, 0)}
    offs = {"head": (0, 13, 0)}
    for k, (r, o) in HAND.items():
        rots[k] = r
        offs[k] = o
    rots.update(rotations or {})
    offs.update(offsets or {})
    scales = {}
    for ctx, rot in rots.items():
        ext = kit.rotated_extent(pts - center, rot)
        if ctx in ("ground", "head"):
            scales[ctx] = tg[ctx] / max(ext)
        else:
            scales[ctx] = tg[ctx] / max(ext[0], ext[1], 1e-3)
    pre = round(max(1.0, max(scales.values()) / 3.9), 3)
    display = {}
    for ctx, rot in rots.items():
        s = scales[ctx] / pre
        m = kit.display_matrix(*rot)
        shift = -(m @ ((center - 8.0) * s * pre))
        off = offs.get(ctx, (0, 0, 0))
        t = [shift[i] + off[i] for i in range(3)]
        display[ctx] = {"rotation": kit.r4(rot), "translation": kit.r4([max(-80, min(80, v)) for v in t]),
                        "scale": kit.r4([round(s, 4)] * 3)}
    return display, pre


BLOCK_DISPLAY = {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 0, 0], "scale": [0.625, 0.625, 0.625]},
    "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "thirdperson_lefthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
    "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
}

SHEET_BG = (30, 33, 38, 255)
SCENE_BG = (104, 114, 128, 255)
SHEET_TEXT = (220, 224, 230, 255)
SHEET_RULE = (255, 187, 0, 255)
INVENTORY_GREY = (139, 139, 139, 255)
FONTS = ("/System/Library/Fonts/Helvetica.ttc", "/System/Library/Fonts/Supplemental/Arial.ttf",
         "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")


def font(size):
    for path in FONTS:
        if Path(path).exists():
            return ImageFont.truetype(path, size)
    return ImageFont.load_default(size=size)


class Board:
    def __init__(self, width, title):
        self.width = width
        self.title = title
        self.rows = []

    def section(self, text):
        self.rows.append(("section", text, None))

    def row(self, cells, height=None):
        self.rows.append(("row", cells, height))

    def image(self):
        title, head, small = font(20), font(15), font(12)
        heights = []
        for r in self.rows:
            if r[0] == "section":
                heights.append(34)
            else:
                heights.append(r[2] or max(img.height for img, _ in r[1]) + 24)
        out = Image.new("RGBA", (self.width, 52 + sum(heights) + 12), SHEET_BG)
        d = ImageDraw.Draw(out)
        d.text((14, 14), self.title, fill=SHEET_TEXT, font=title)
        y = 52
        for r, h in zip(self.rows, heights):
            if r[0] == "section":
                d.line((12, y + 3, self.width - 12, y + 3), fill=SHEET_RULE, width=2)
                d.text((14, y + 10), r[1], fill=SHEET_TEXT, font=head)
            else:
                x = 12
                for img, label in r[1]:
                    out.alpha_composite(img, (x, y))
                    if label:
                        d.text((x + 2, y + img.height + 5), label, fill=(200, 204, 210, 255), font=small)
                    x += img.width + 12
            y += h
        return out


def placement(yaw_deg=0.0, offset_mm=(0, 0, 0), pitch_deg=0.0):
    return kit.element_matrix(pitch_deg, yaw_deg, 0), np.array(offset_mm, dtype=float)


def scene(parts, size, rotation, extra=(), pad=0.06, background=SHEET_BG, scale=None, width=None, pivot=None):
    width = width or size
    sets = []
    pts = []
    for part in parts:
        mid, yaw, off = part[:3]
        unit = part[3] if len(part) > 3 else 62.5
        anchor = part[4] if len(part) > 4 else kit.ANCHOR_V
        pitch = part[5] if len(part) > 5 else 0.0
        if isinstance(mid, list):
            quads, translucent = mid, False
        else:
            quads, translucent, _ = render.load_model(mid)
        place = placement(yaw, off, pitch)
        sets.append((quads, translucent, place, unit, anchor))
        p = np.concatenate([q[0] for q in quads])
        pts.append(((p - anchor) * unit) @ place[0].T + place[1])
    for quads in extra:
        sets.append((quads, False, None, 62.5, kit.ANCHOR_V))
        pts.append((np.concatenate([q[0] for q in quads]) - kit.ANCHOR_V) * 62.5)
    allp = np.concatenate(pts)
    if pivot is None:
        pivot = (allp.min(axis=0) + allp.max(axis=0)) / 2
    m = kit.display_matrix(*rotation)
    proj = (allp - pivot) @ m.T
    ex = max(abs(proj[:, 0].max()), abs(proj[:, 0].min())) * 2
    ey = max(abs(proj[:, 1].max()), abs(proj[:, 1].min())) * 2
    if scale is None:
        scale = min(width * (1 - 2 * pad) / max(ex, 1e-3), size * (1 - 2 * pad) / max(ey, 1e-3))
    canvas = render.Canvas(width, size, background)
    for quads, translucent, place, unit, anchor in sets:
        tf = render.ViewTransform(rotation, scale, (width / 2, size / 2), placement=place, pivot=pivot,
                                  unit_mm=unit, anchor=anchor)
        canvas.draw(quads, tf, translucent)
    canvas.flush()
    return canvas.image(), scale


def gui_icon(item_name, model_id, px=4, background=INVENTORY_GREY, ctx="gui"):
    quads, translucent, display = render.load_model(model_id)
    canvas = render.Canvas(16 * px, 16 * px, background)
    gt = render.GuiTransform(display, item_pre(item_name), px, (8 * px, 8 * px), ctx)
    canvas.draw(quads, gt, translucent)
    canvas.flush()
    return canvas.image()


def upscale(img, factor):
    return img.resize((img.width * factor, img.height * factor), Image.NEAREST)


def framed(img, border=2, colour=(55, 55, 55, 255)):
    out = Image.new("RGBA", (img.width + 2 * border, img.height + 2 * border), colour)
    out.alpha_composite(img, (border, border))
    return out


def cell(img, width, height=None, background=SHEET_BG):
    out = Image.new("RGBA", (width, height or img.height), background)
    out.alpha_composite(img, ((width - img.width) // 2, ((height or img.height) - img.height) // 2))
    return out


def atlas(sprite, px=1, background=(24, 26, 30, 255)):
    img = Image.open(texture_path(sprite)).convert("RGBA")
    bg = Image.new("RGBA", img.size, background)
    bg.alpha_composite(img)
    return framed(upscale(bg, px) if px > 1 else bg)
