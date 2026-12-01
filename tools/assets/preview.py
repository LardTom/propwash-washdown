import io
import json
import math
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image

HERE = Path(__file__).resolve().parent
sys.path.insert(0, str(HERE / "wdkit"))
sys.path.insert(0, str(HERE))

import drone
import kit
import render
import wd

WIDTH = 1400
JAR = Path.home() / ".gradle/caches/neoformruntime/artifacts/minecraft_26.3_client.jar"
HL_ARM = 2330.0 * 0.5 / math.sqrt(2.0)
HL_ARMS = ((1, -1, 1), (-1, -1, -1), (-1, 1, 1), (1, 1, -1))
PW_UNIT = 8.0
PW_ANCHOR = np.array([8.0, 8.0, 8.0])
SIDE = 90.0
VIEWS = (("schräg vorn", (28, 140, 0)), ("vorn", (0, 180, 0)), ("seitlich", (0, -90, 0)), ("oben", (90, 0, 0)),
         ("schräg hinten", (24, -35, 0)), ("von unten", (-35, 150, 0)))


def wd4(blur=False, phase=0.0, yaw=0.0, off=(0, 0, 0), tilt=0.0):
    parts = [("washdown:item/wd4_body", yaw, off)]
    rot = kit.element_matrix(0, yaw, 0)
    for part in drone.scene_parts(blur, phase, tilt):
        mid, pyaw, pos = part[:3]
        p = rot @ np.array(pos, dtype=float) + np.array(off, dtype=float)
        parts.append((mid, pyaw + yaw, tuple(p)) + tuple(part[3:]))
    return parts


def hl80(yaw=0.0, off=(0, 0, 0)):
    rot = kit.element_matrix(0, yaw, 0)
    parts = [("heavylift:item/hl80_body", yaw, off)]
    for i, (sx, sz, spin) in enumerate(HL_ARMS):
        for y, s in ((860.0, spin), (600.0, -spin)):
            mid = "heavylift:item/rotor_ccw" if s > 0 else "heavylift:item/rotor_cw"
            p = rot @ np.array([sx * HL_ARM, y, sz * HL_ARM]) + np.array(off, dtype=float)
            parts.append((mid, 37.0 * i + (61.0 if y < 700 else 0.0) + yaw, tuple(p)))
    return parts


def propwash5(yaw=0.0, off=(0, 0, 0)):
    layout = json.loads((render.ROOTS["propwash"] / "assets/propwash/drone_layout.json").read_text())
    frame = layout["frames"]["freestyle_5"]
    rot = kit.element_matrix(0, yaw, 0)
    base = np.array(off, dtype=float) + np.array([0, 6.0, 0])
    parts = [("propwash:part/frame/freestyle_5", yaw, tuple(base), PW_UNIT, PW_ANCHOR)]
    for (x, y, z), spin in zip(frame["motors"], frame["motor_spin"]):
        p = rot @ np.array([x, y, z]) + base
        parts.append(("propwash:part/motor/m2207_1750", yaw, tuple(p), PW_UNIT, PW_ANCHOR))
        q = rot @ np.array([x, y + frame["prop_height"], z]) + base
        prop = "propwash:part/prop/p51_3b" + ("_ccw" if spin == "ccw" else "")
        parts.append((prop, yaw + 25.0, tuple(q), PW_UNIT, PW_ANCHOR))
    bx, by, bz = frame["battery"]
    parts.append(("propwash:part/battery/b6s_1100", yaw, tuple(rot @ np.array([bx, by, bz]) + base), PW_UNIT, PW_ANCHOR))
    return parts


def figure():
    m = kit.Model("figure", tex=64, seed=5)
    m.box(-250, 0, -60, -10, 690, 60, "hull_light", name="leg")
    m.box(10, 0, -60, 250, 690, 60, "hull_light", name="leg")
    m.box(-250, 690, -120, 250, 1350, 120, "hull_light", name="torso")
    m.box(-370, 760, -60, -250, 1350, 60, "hull_light", name="arm")
    m.box(250, 760, -60, 370, 1350, 60, "hull_light", name="arm")
    m.box(-220, 1350, -220, 220, 1800, 220, "hull_light", name="head")
    return render.quads_from(m)


def metre_block():
    m = kit.Model("metre", tex=64, seed=6)
    m.box(-500, 0, -500, 500, 1000, 500, "concrete_block", name="block")
    return render.quads_from(m)


def concrete(region, ctx):
    import paint
    paint.fill(region, wd.c("#9aa0a6"))
    paint.noise(region, ctx, 0.05)
    h, w = region.shape[:2]
    region[0, :, :3] = wd.c("#c3c8cd")
    region[:, 0, :3] = wd.c("#c3c8cd")
    region[h - 1, :, :3] = wd.c("#6f757b")
    region[:, w - 1, :3] = wd.c("#6f757b")


def vanilla(name):
    try:
        with zipfile.ZipFile(JAR) as z:
            img = Image.open(io.BytesIO(z.read(f"assets/minecraft/textures/block/{name}.png"))).convert("RGBA")
            return img.crop((0, 0, 16, 16))
    except Exception:
        return Image.new("RGBA", (16, 16), (128, 128, 128, 255))


def tiled(decal, background, reps=2, scale=4, backdrop=None):
    canvas = Image.new("RGBA", (16 * reps, 16 * reps))
    for i in range(reps):
        for j in range(reps):
            b = Image.new("RGBA", (16, 16), backdrop or (0, 0, 0, 0))
            b.alpha_composite(background)
            b.alpha_composite(decal)
            canvas.paste(b, (16 * i, 16 * j))
    return canvas.resize((16 * reps * scale, 16 * reps * scale), Image.NEAREST)


def tex(sprite):
    return Image.open(wd.texture_path(sprite)).convert("RGBA")


def icon_cells(items, size=104):
    cells = []
    for name, mid, label in items:
        big = wd.framed(wd.upscale(wd.gui_icon(name, mid, 1), 6), 1, (60, 60, 60, 255))
        cells.append((wd.cell(big, size, size), f"{label} 1× (6×)"))
        cells.append((wd.cell(wd.framed(wd.gui_icon(name, mid, 2), 1, (60, 60, 60, 255)), 60, size), "2×"))
        cells.append((wd.cell(wd.framed(wd.gui_icon(name, mid, 4), 1, (60, 60, 60, 255)), 80, size), "4×"))
    return cells


def sheet_wd4():
    b = wd.Board(WIDTH, "Propwash: Washdown – WD-4 Reinigungs-Quad mit Sprühkit (tools/assets/drone.py), 16 px je Block")
    b.section("WD-4 ruhend, Lanze 0°, Props an den Rotorpunkten aus DESIGN §10 (Diagonale 0,895 m, Props 533 mm)")
    cells = [(wd.scene(wd4(), 320, rot, background=wd.SCENE_BG, width=450)[0], label) for label, rot in VIEWS]
    b.row(cells[:3])
    b.row(cells[3:])
    b.section("Düsenneigung im Flug per Servo (wd4_lance dreht um die Achse an der Ventilbox), schwebend, seitlich")
    tilts = []
    for tilt in (20.0, 0.0, -40.0):
        img, _ = wd.scene(wd4(True, 15.0, SIDE, tilt=tilt), 300, (6, 0, 0), background=wd.SCENE_BG, width=440,
                          scale=0.25, pivot=np.array([-150.0, 150.0, 0.0]))
        tilts.append((img, f"Lanze {tilt:+.0f}°".replace("+0°", "0°").replace("-", "−")))
    b.row(tilts)
    b.section("Größenvergleich, seitlich, gleicher Maßstab: Spieler 1,8 m, 1 Block = 1 m, WD-4 am Boden (Lanze 0°)")
    fig = (figure(), 0.0, (-1900, 0, 0))
    blk = (metre_block(), 0.0, (-800, 0, 0))
    parts = [fig, blk] + wd4(yaw=SIDE, off=(800, 0, 0))
    img, _ = wd.scene(parts, 330, (8, 0, 0), background=wd.SCENE_BG, width=WIDTH - 24, pad=0.05)
    b.row([(img, "von links: Spieler, Block, WD-4 (Lanze links)")])
    b.section("Schwebend (Unschärfe ab rotorSpeed 0,45), Teile einzeln: cw / ccw / Unschärfe / Lanze")
    prop = lambda mid: [(mid, 0.0, (0, 0, 0))]
    b.row([
        (wd.scene(wd4(True, 15.0, tilt=-20.0), 260, (24, 140, 0), background=wd.SCENE_BG, width=330)[0],
         "schwebend schräg, Lanze −20°"),
        (wd.scene(wd4(True, 15.0), 260, (0, 180, 0), background=wd.SCENE_BG, width=300)[0], "schwebend vorn"),
        (wd.scene(prop("washdown:item/wd4_prop_cw"), 200, (35, 150, 0), background=wd.SCENE_BG, width=170)[0],
         "wd4_prop_cw 533 mm"),
        (wd.scene(prop("washdown:item/wd4_prop_ccw"), 200, (35, 150, 0), background=wd.SCENE_BG, width=170)[0],
         "wd4_prop_ccw (spin +1)"),
        (wd.scene(prop("washdown:item/wd4_prop_blur"), 200, (35, 150, 0), background=wd.SCENE_BG, width=170)[0],
         "wd4_prop_blur"),
        (wd.scene(prop("washdown:item/wd4_lance"), 200, (25, 120, 0), background=wd.SCENE_BG, width=170)[0],
         "wd4_lance 0,8 m"),
    ])
    b.section("Inventar-Symbol (3D, schräg von oben) auf Inventar-Grau, Boden-Modell, Texturen 16 px je Block")
    cells = icon_cells([("wd4", "washdown:item/wd4_icon", "WD-4")])
    cells.append((wd.cell(wd.scene([("washdown:item/wd4_scene", 0.0, (0, 0, 0))], 104, (30, 135, 0),
                                   background=wd.SCENE_BG, width=150)[0], 150, 104), "wd4_scene (Boden)"))
    for sprite, label, px in (("washdown:item/drone/wd4_body", "wd4_body", 3), ("washdown:item/drone/wd4_prop_cw", "Prop", 4),
                              ("washdown:item/drone/wd4_prop_blur", "Unschärfe", 4),
                              ("washdown:item/drone/wd4_lance", "Lanze", 4), ("washdown:item/drone/wd4_icon", "Symbol", 3)):
        size = Image.open(wd.texture_path(sprite)).size[0]
        cells.append((wd.atlas(sprite, px), f"{label} {size}²"))
    b.row(cells)
    return b.image()


def sheet_equipment():
    b = wd.Board(WIDTH, "Propwash: Washdown – Pumpe, Dreckkanone, Auftragsstab (tools/assets/equipment.py)")
    views = (("schräg", (30, 225, 0)), ("schräg hinten", (28, 45, 0)), ("vorn", (0, 180, 0)), ("seitlich", (0, 90, 0)))
    for mid, title in (("washdown:block/pump", "Hochdruckpumpe washdown:pump (Block, Blickrichtung = facing, vorn Bedienfeld "
                                                 "mit Manometer, hinten Schlauchtrommel, oben Wassertank)"),
                       ("washdown:item/dirt_cannon", "Dreckkanone washdown:dirt_cannon (Trichter mit Dreck, Glocke, "
                                                     "Druckluftflasche, Griff)"),
                       ("washdown:item/job_marker", "Auftragsstab washdown:job_marker (Warnstab, Kopf mit Ecken-Winkel "
                                                    "und Lampe, Wimpel)")):
        b.section(title)
        part = [(mid, 0.0, (0, 0, 0), 1.0, (0, 0, 0))]
        b.row([(wd.scene(part, 220, rot, background=wd.SCENE_BG, width=250)[0], label) for label, rot in views])
    b.section("Pumpe im Größenvergleich mit Spieler (1,8 m) und WD-4; Inventar-Symbole 1× (6×), 2×, 4×")
    pump = ("washdown:block/pump", 0.0, (900, 0, -500), 62.5, (8.0, 0.0, 8.0))
    fig = (figure(), 25.0, (-300, 0, 0))
    scene_img, _ = wd.scene([fig, pump] + wd4(yaw=-30, off=(2300, 0, 300)), 240, (20, 150, 0),
                            background=wd.SCENE_BG, width=420)
    cells = [(scene_img, "Pumpe, Spieler, WD-4")]
    cells += icon_cells([("pump", "washdown:block/pump", "Pumpe"), ("dirt_cannon", "washdown:item/dirt_cannon", "Kanone"),
                         ("job_marker", "washdown:item/job_marker", "Stab")])[:9]
    b.row(cells)
    b.section("Texturen (16 px je Block, eigene UV je Fläche)")
    cells = []
    for sprite, px in (("washdown:block/pump", 4), ("washdown:item/dirt_cannon", 4), ("washdown:item/job_marker", 5)):
        size = Image.open(wd.texture_path(sprite)).size[0]
        cells.append((wd.atlas(sprite, px), f"{sprite.split(':')[1]} {size}²"))
    b.row(cells)
    return b.image()


def sheet_dirt():
    b = wd.Board(WIDTH, "Propwash: Washdown – Schmutz-Decals, Schaum, Schlauch, Partikel (tools/assets/dirt.py)")
    stone, wall, glass = vanilla("stone"), vanilla("white_concrete"), vanilla("glass")
    names = {"dirt": "Schmutz (Erde/Staub)", "soot": "Ruß", "moss": "Moos", "algae": "Algen", "lime": "Kalk", "rust": "Rost"}
    b.section("Je Art Stufe 0 (Reste) bis 3 (dick), 16×16 mit Alpha, je 2×2 gekachelt; links auf Stein, rechts auf "
              "hellem Beton bzw. Glas (Kalk)")
    for kind in drone_kinds():
        cells = []
        right = glass if kind == "lime" else wall
        backdrop = (58, 78, 98, 255) if kind == "lime" else None
        for stage in range(4):
            cells.append((tiled(tex(f"washdown:dirt/{kind}_{stage}"), stone, 2, 3), f"{kind}_{stage}"))
        for stage in range(4):
            cells.append((tiled(tex(f"washdown:dirt/{kind}_{stage}"), right, 2, 3, backdrop), f"{kind}_{stage}"))
        b.section(names[kind])
        b.row(cells, height=96 + 22)
    b.section("Schaum (foam.png, 2×2 auf Stein und Glas), Schlauch (entity/hose.png 16×32), Partikel spray / splash / drip (8×8)")
    cells = [(tiled(tex("washdown:dirt/foam"), stone, 2, 3), "foam auf Stein"),
             (tiled(tex("washdown:dirt/foam"), glass, 2, 3, (58, 78, 98, 255)), "foam auf Glas"),
             (wd.framed(wd.upscale(tex("washdown:entity/hose"), 4)), "hose")]
    for name, count in (("spray", 4), ("splash", 4), ("drip", 3)):
        for i in range(count):
            bg = Image.new("RGBA", (8, 8), (58, 78, 98, 255))
            bg.alpha_composite(Image.open(wd.ASSETS / "textures/particle" / f"{name}_{i}.png").convert("RGBA"))
            cells.append((wd.framed(wd.upscale(bg, 6)), f"{name}_{i}"))
    b.row(cells)
    return b.image()


def drone_kinds():
    return ("dirt", "soot", "moss", "algae", "lime", "rust")


SHEETS = (("wd4", sheet_wd4), ("ausruestung", sheet_equipment), ("schmutz", sheet_dirt))


def main(names=None):
    import paint
    paint.register("concrete_block", concrete)
    drone.register()
    wd.PREVIEW.mkdir(parents=True, exist_ok=True)
    out = {}
    for name, fn in SHEETS:
        if names and name not in names:
            continue
        img = fn()
        path = wd.PREVIEW / f"washdown-{name}.png"
        img.save(path)
        (wd.ART / "preview").mkdir(parents=True, exist_ok=True)
        img.save(wd.ART / "preview" / f"washdown-{name}.png", optimize=True)
        out[name] = path
        print(f"Vorschau: {path} ({img.width}×{img.height})")
    return out


if __name__ == "__main__":
    main(sys.argv[1:])
