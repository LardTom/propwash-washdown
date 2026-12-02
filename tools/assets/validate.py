import json
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

sys.path.insert(0, str(Path(__file__).resolve().parent / "wdkit"))

import kit
import wd

ASSETS = wd.ASSETS
NS = wd.NS
U = 62.5
DENSITY_EXEMPT = ("wd4_scene",)
BUDGETS = {"pump": 60, "dirt_cannon": 40, "job_marker": 20, "wd4_body": 120, "wd4_prop_cw": 12, "wd4_prop_ccw": 12,
           "wd4_prop_blur": 8, "wd4_lance": 16, "wd4_icon": 70}
COPLANAR = ("wd4_body", "wd4_prop_cw", "wd4_prop_ccw", "wd4_prop_blur", "wd4_lance", "wd4_icon")
KINDS = ("dirt", "soot", "moss", "algae", "lime", "rust")
DECAL = 16 * 8

errors = []
warnings = []


def err(text):
    errors.append(text)


def warn(text):
    warnings.append(text)


def rel(path):
    return str(Path(path).relative_to(wd.REPO))


def load(path):
    try:
        return json.loads(Path(path).read_text(encoding="utf-8"))
    except Exception as exc:
        err(f"{rel(path)}: kein JSON ({exc})")
        return None


def sprite_of(value):
    return value["sprite"] if isinstance(value, dict) else value


def texture_file(sprite):
    ns, path = sprite.split(":", 1)
    return ASSETS / "textures" / f"{path}.png"


def face_extent(el, d):
    f, t = el["from"], el["to"]
    dx, dy, dz = (abs(t[i] - f[i]) for i in range(3))
    if d in ("north", "south"):
        return dx, dy
    if d in ("east", "west"):
        return dz, dy
    return dx, dz


def check_model(path):
    data = load(path)
    if data is None:
        return None
    name = path.stem
    textures = data.get("textures", {})
    images = {}
    for key, value in textures.items():
        sprite = sprite_of(value)
        if not sprite.startswith(NS + ":"):
            continue
        tfile = texture_file(sprite)
        if not tfile.exists():
            err(f"{rel(path)}: Textur {sprite} fehlt")
            continue
        if path.parent.name == "block" and not sprite.split(":", 1)[1].startswith("block/"):
            err(f"{rel(path)}: Blockmodell nutzt {sprite} außerhalb von textures/block")
        images[key] = np.asarray(Image.open(tfile).convert("RGBA"))
    elements = data.get("elements", [])
    faces = 0
    off = 0
    for el in elements:
        for axis in range(3):
            for v in (el["from"][axis], el["to"][axis]):
                if v < -16 or v > 32:
                    err(f"{rel(path)}: {el.get('name')} außerhalb −16…32 ({v})")
        for d, face in el.get("faces", {}).items():
            ref = face.get("texture", "").lstrip("#")
            if ref not in textures:
                err(f"{rel(path)}: {el.get('name')}/{d} zeigt auf unbekannte Textur #{ref}")
                continue
            uv = face.get("uv")
            if uv is None or min(uv) < -1e-6 or max(uv) > 16 + 1e-6:
                err(f"{rel(path)}: UV fehlt oder außerhalb 0…16 bei {el.get('name')}/{d}")
                continue
            if name in DENSITY_EXEMPT or ref not in images:
                continue
            w, h = face_extent(el, d)
            if min(w, h) < 1.0:
                continue
            img = images[ref]
            us = abs(uv[2] - uv[0]) / 16 * img.shape[1]
            vs = abs(uv[3] - uv[1]) / 16 * img.shape[0]
            if face.get("rotation") in (90, 270):
                us, vs = vs, us
            faces += 1
            if abs(us / w - 1.0) > 0.06 or abs(vs / h - 1.0) > 0.06:
                off += 1
                if "-v" in sys.argv:
                    print("  Dichte", name, el.get("name"), d, round(w, 3), round(h, 3), round(us, 3), round(vs, 3))
    if faces and off:
        err(f"{rel(path)}: {off} von {faces} Flächen nicht 1 Texel je Einheit (16 px je Block)")
    budget = BUDGETS.get(name)
    if budget is not None and len(elements) > budget:
        err(f"{rel(path)}: {len(elements)} Elemente, Obergrenze {budget}")
    return data


def check_png(path):
    try:
        img = Image.open(path)
    except Exception as exc:
        err(f"{rel(path)}: kein PNG ({exc})")
        return
    w, h = img.size
    sub = path.relative_to(ASSETS / "textures").parts[0]
    if sub in ("block", "item", "entity"):
        if w % 16 or h % 16 or w > 256 or h > 256 or (w & (w - 1)) or (h & (h - 1)):
            err(f"{rel(path)}: Größe {w}×{h} (16…256, Zweierpotenz)")
    if sub == "particle" and (w, h) != (8, 8):
        err(f"{rel(path)}: Partikel {w}×{h}, erwartet 8×8")


def wrap_ratio(img):
    a = img.astype(float)
    inner_x = np.abs(a[:, 1:] - a[:, :-1]).mean(axis=0).max()
    inner_y = np.abs(a[1:, :] - a[:-1, :]).mean(axis=1).max()
    edge_x = np.abs(a[:, 0] - a[:, -1]).mean()
    edge_y = np.abs(a[0, :] - a[-1, :]).mean()
    return edge_x / max(inner_x, 1e-6), edge_y / max(inner_y, 1e-6)


def check_decals():
    for kind in KINDS:
        prev = None
        prev_mask = None
        for stage in range(4):
            path = ASSETS / "textures/dirt" / f"{kind}_{stage}.png"
            if not path.exists():
                err(f"{rel(path)} fehlt")
                continue
            img = Image.open(path)
            if img.size != (DECAL, DECAL) or img.mode != "RGBA":
                err(f"{rel(path)}: {img.size} {img.mode}, erwartet {DECAL}×{DECAL} RGBA")
                continue
            a = np.asarray(img)[..., 3]
            mask = a > 0
            cover = mask.mean()
            if mask.all():
                warn(f"{rel(path)}: ganz deckend")
            if not (a < 255).any():
                err(f"{rel(path)}: ohne Alpha")
            if prev is not None and cover <= prev:
                err(f"{rel(path)}: Abdeckung {cover:.2f} nicht größer als Stufe {stage - 1} ({prev:.2f})")
            if prev_mask is not None and (prev_mask & ~mask).any():
                err(f"{rel(path)}: Stufe {stage} enthält nicht alle Pixel der Stufe {stage - 1}")
            rx, ry = wrap_ratio(np.asarray(img)[..., 3])
            if cover >= 0.3 and (rx > 1.5 or ry > 1.5):
                err(f"{rel(path)}: Kanten nicht kachelbar (Sprung {rx:.2f}/{ry:.2f})")
            prev = cover
            prev_mask = mask
    for name in ("foam",):
        path = ASSETS / "textures/dirt" / f"{name}.png"
        if not path.exists():
            err(f"{rel(path)} fehlt")
            continue
        img = Image.open(path)
        if img.size != (DECAL, DECAL) or img.mode != "RGBA":
            err(f"{rel(path)}: {img.size} {img.mode}")


def element_center_mm(el):
    c = (np.array(el["from"], dtype=float) + np.array(el["to"], dtype=float)) / 2
    return (c - kit.ANCHOR_V) * U


def named(data, name):
    return [el for el in data["elements"] if el.get("name") == name]


def near(value, want, tol, label):
    if abs(value - want) > tol:
        err(f"§10 {label}: {value:.1f} mm, erwartet {want:.1f} ± {tol}")


def el_rot(el):
    r = el.get("rotation")
    if not r:
        return np.eye(3), np.zeros(3)
    if "axis" in r:
        ang = {"x": (r["angle"], 0, 0), "y": (0, r["angle"], 0), "z": (0, 0, r["angle"])}[r["axis"]]
    else:
        ang = (r.get("x", 0), r.get("y", 0), r.get("z", 0))
    return kit.element_matrix(*ang), np.array(r["origin"], dtype=float)


def corners_mm(el):
    f, t = np.array(el["from"], dtype=float), np.array(el["to"], dtype=float)
    pts = np.array([[x, y, z] for x in (f[0], t[0]) for y in (f[1], t[1]) for z in (f[2], t[2])])
    m, o = el_rot(el)
    if el.get("rotation"):
        pts = (pts - o) @ m.T + o
    return (pts - kit.ANCHOR_V) * U


def span(els, axis):
    pts = np.concatenate([corners_mm(el) for el in els])
    return float(pts[:, axis].min()), float(pts[:, axis].max())


def axis_ends(el):
    m, o = el_rot(el)
    f, t = np.array(el["from"], dtype=float), np.array(el["to"], dtype=float)
    c = (f + t) / 2
    half = (t[0] - f[0]) / 2
    a = (np.array([c[0] - half, c[1], c[2]]) - o) @ m.T + o
    b = (np.array([c[0] + half, c[1], c[2]]) - o) @ m.T + o
    return (a - kit.ANCHOR_V) * U, (b - kit.ANCHOR_V) * U


def rect_distance(x0, x1, z0, z1, cx, cz):
    dx = max(x0 - cx, 0.0, cx - x1)
    dz = max(z0 - cz, 0.0, cz - z1)
    return math.hypot(dx, dz)


def prop_radius(prop):
    radius = 0.0
    for el in prop["elements"]:
        if el.get("name") != "blade":
            continue
        for q in corners_mm(el):
            radius = max(radius, math.hypot(q[0], q[2]))
    return radius


def check_wd4():
    body = load(ASSETS / "models/item/wd4_body.json")
    prop = load(ASSETS / "models/item/wd4_prop_cw.json")
    blur = load(ASSETS / "models/item/wd4_prop_blur.json")
    lance = load(ASSETS / "models/item/wd4_lance.json")
    if not body or not prop or not blur or not lance:
        return
    p = wd.WD4
    com = p["com_y"]
    motors = named(body, "motor")[::2]
    if len(motors) != 4:
        err(f"§10: {len(motors)} Motoren statt 4")
        return
    centers = []
    angles = []
    for el in motors:
        x, y, z = element_center_mm(el)
        near(math.hypot(x, z), 447.5, 2.0, "Motorabstand zur Mitte")
        angles.append(round(math.degrees(math.atan2(x, -z))))
        centers.append((x, z))
    if sorted(angles) != [-135, -45, 45, 135]:
        err(f"§10: Armwinkel {sorted(angles)}, erwartet X-Lage ±45/±135")
    diag = max(math.hypot(a[0] - b[0], a[1] - b[1]) for a in centers for b in centers)
    near(diag, 895.0, 4.0, "Diagonale Motor zu Motor")
    motor_bottom = min(span([e], 1)[0] for e in named(body, "motor"))
    motor_top = max(span([e], 1)[1] for e in named(body, "motor"))
    pods = named(body, "motor_pod")
    if len(pods) != 4:
        err(f"§10: {len(pods)} Motorträger statt 4")
    else:
        near(motor_bottom, max(span([e], 1)[1] for e in pods), 2.0, "Motor sitzt oben auf dem Träger")
    arms = named(body, "arm")
    if len(arms) != 4:
        err(f"§10: {len(arms)} Arme statt 4")
    for el in arms:
        a, b = axis_ends(el)
        inner, outer = (a, b) if math.hypot(a[0], a[2]) < math.hypot(b[0], b[2]) else (b, a)
        run = math.hypot(outer[0] - inner[0], outer[2] - inner[2])
        drop = math.degrees(math.atan2(inner[1] - outer[1], run))
        if not 3.0 <= drop <= 15.0:
            err(f"§10: Arm um {drop:.1f}° geneigt, erwartet leicht nach unten (3…15°)")
        if outer[1] + 25 > motor_bottom + 1:
            err("§10: Motor sitzt nicht über dem Arm")
    r = prop_radius(prop)
    near(2 * r, 533.0, 20.0, "Prop-Durchmesser 21″ (Spitze inkl. Blatttiefe)")
    disc = max(abs(el["to"][0] - el["from"][0]) for el in named(blur, "blur_disc")) * U
    near(disc, 533.0, 2.0, "Unschärfe-Scheibe")
    hub_bottom = min(span([e], 1)[0] for e in named(prop, "hub"))
    rotors = wd.wd4_rotors()
    for x, y, z, spin in rotors:
        near(y + hub_bottom, motor_top, 3.0, "Nabe auf dem Motor")
    if sorted(s for *_, s in rotors) != [-1, -1, 1, 1]:
        err("§10: Drehrichtungen nicht paarweise")
    blade_band = max(abs(q[1]) for el in named(prop, "blade") for q in corners_mm(el)) + 2.0
    skip = {"motor", "motor_pod", "arm", "arm_lock", "arm_led"}
    for el in body["elements"]:
        if el.get("name") in skip:
            continue
        pts = corners_mm(el)
        if pts[:, 1].max() < p["prop_y"] - blade_band or pts[:, 1].min() > p["prop_y"] + blade_band:
            continue
        for x, y, z, spin in rotors:
            gap = rect_distance(pts[:, 0].min(), pts[:, 0].max(), pts[:, 2].min(), pts[:, 2].max(), x, z) - r
            if gap < 3.0:
                err(f"§10: {el.get('name')} ragt in den Propkreis ({gap:.1f} mm Abstand)")
    if abs(min(corners_mm(el)[:, 1].min() for el in body["elements"])) > 0.5:
        err("§10: Füße nicht bei y = 0")
    legs = named(body, "leg")
    skids = named(body, "skid")
    if len(legs) != 2 or len(skids) != 2:
        err(f"§10: {len(legs)} Landebeine / {len(skids)} Kufen statt 2 / 2")
    else:
        if any(el.get("rotation") for el in legs):
            err("§10: Landebeine nicht senkrecht")
        if abs(sum(element_center_mm(el)[0] for el in legs)) > 1.0:
            err("§10: Landebeine nicht symmetrisch")
        near(max(span(named(body, "leg_mount"), 1)), 400.0, 25.0, "Landebeine (Höhe bis zum Rumpf)")
        for el in skids:
            z0, z1 = span([el], 2)
            if z1 - z0 < 300 or span([el], 1)[0] > 0.5:
                err("§10: Kufe nicht längs am Boden")
    core = named(body, "hull_core")[0]
    cz0, cz1 = span([core], 2)
    cy0, cy1 = span([core], 1)
    rails = named(body, "rail")
    if len(rails) != 2 or any(span([el], 2)[1] - span([el], 2)[0] < cz1 - cz0 + 100 for el in rails):
        err("§10: Rumpf nicht in H-Form (zwei Längsträger länger als der Kern)")
    batts = named(body, "battery")
    if len(batts) != 2:
        err(f"§10: {len(batts)} Akkus statt 2")
    for el in batts:
        x, y, z = element_center_mm(el)
        if span([el], 1)[0] < cy1 - 1 or z >= 0:
            err("§10: Akku nicht oben vorn")
    rail_x = max(span(rails, 0))
    for name, test in (("sensor_front", lambda q: q[:, 2].max() <= cz0 + 0.5),
                       ("sensor_back", lambda q: q[:, 2].min() >= cz1 - 0.5),
                       ("sensor_left", lambda q: q[:, 0].max() <= -rail_x + 0.5),
                       ("sensor_right", lambda q: q[:, 0].min() >= rail_x - 0.5)):
        els = named(body, name)
        if not els or not test(corners_mm(els[0])):
            err(f"§10: Hindernissensor {name} fehlt oder liegt nicht außen")
    cam = named(body, "fpv_lens")
    lens = corners_mm(cam[0]) if cam else None
    if lens is None or lens[:, 2].max() > p["box_z"][0] + 0.5 or abs(lens[:, 0].mean()) > 0.5 or lens[:, 1].min() <= p["pivot"][1]:
        err("§10: FPV-Kamera nicht mittig vorn an der Box über dem Lanzengelenk")
    elif lens[:, 2].max() > p["pivot"][2] - 25.0:
        err("§10: FPV-Kamera nicht vor dem Lanzengelenk (Gelenk wäre im Bild)")
    nav = named(body, "nav_lens")
    if not nav or corners_mm(nav[0])[:, 2].min() > cz0:
        err("§10: Navigationskamera nicht vorn")
    hx, hy, hz = p["hose_port"]
    port = named(body, "hose_coupling")
    near(span(port, 1)[0], hy, 2.0, "Schlauchanschluss y (unten an der Box)")
    near(hy - com, -300.0, 0.1, "Schlauchanschluss ab Schwerpunkt")
    pc = np.mean([element_center_mm(el) for el in port], axis=0)
    near(math.hypot(pc[0], pc[2]), 0.0, 1.0, "Schlauchanschluss mittig")
    box = named(body, "valve_box")[0]
    bc = element_center_mm(box)
    near(bc[0], 0.0, 1.0, "Ventilbox x")
    if abs(bc[2]) > 40 or span([box], 1)[1] > cy0:
        err("§10: Ventilbox nicht mittig unter dem Rumpf")
    if span(port, 1)[1] < span([box], 1)[0] - 25:
        err("§10: Schlauchanschluss sitzt nicht unten an der Box")
    pivot = np.array(p["pivot"])
    axle = np.mean([element_center_mm(el) for el in named(body, "tilt_axle")], axis=0)
    for i, label in enumerate("xyz"):
        near(axle[i], pivot[i], 1.0, f"Kippachse {label}")
    mount = element_center_mm(named(body, "lance_mount")[0])
    if np.linalg.norm(mount[[0, 2]] - pivot[[0, 2]]) > 2 or abs(mount[1] - pivot[1]) > 5:
        err("§10: Servohalter der Lanze sitzt nicht an der Kippachse")
    tip = named(lance, "nozzle_tip")[0]
    tc = element_center_mm(tip)
    front = (tip["from"][2] - kit.ANCHOR_V[2]) * U
    near(front, -800.0, 2.0, "Lanze Drehpunkt bis Düse")
    near(abs(tc[0]) + abs(tc[1]), 0.0, 1.0, "Düse auf der Lanzenachse")
    nozzle = axle + np.array([0.0, 0.0, front]) - np.array([0.0, com, 0.0])
    for i, (label, want) in enumerate(zip("xyz", (0.0, -280.0, -850.0))):
        near(nozzle[i], want, 2.0, f"Düse {label} ab Schwerpunkt")
    lpts = np.concatenate([corners_mm(el) for el in lance["elements"]])
    leg_inner = min(abs(span([el], 0)[0]) if span([el], 0)[0] > 0 else abs(span([el], 0)[1]) for el in legs + skids)
    if np.abs(lpts[:, 0]).max() > leg_inner - 10:
        err("§10: Lanze zu breit für den Raum zwischen den Landebeinen")
    solid = [el for el in body["elements"] if not el.get("rotation")
             and el.get("name") not in ("lance_mount", "tilt_axle", "valve_box", "hose_stem", "hose_coupling")]
    t0, t1 = p["tilt"]
    for tilt in np.arange(t0, t1 + 0.1, 5.0):
        m = kit.element_matrix(float(tilt), 0, 0)
        world = lpts @ m.T + pivot
        for x, y, z, spin in rotors:
            near_disc = np.abs(world[:, 1] - y) < blade_band
            if near_disc.any() and (np.hypot(world[near_disc, 0] - x, world[near_disc, 2] - z) < r + 5).any():
                err(f"§10: Lanze bei {tilt:+.0f}° im Propkreis")
        for zz in np.arange(-120.0, -p["lance_len"], -20.0):
            q = m @ np.array([0.0, 0.0, zz]) + pivot
            for el in solid:
                lo = (np.array(el["from"], dtype=float) - kit.ANCHOR_V) * U
                hi = (np.array(el["to"], dtype=float) - kit.ANCHOR_V) * U
                if np.all(q >= lo - 20) and np.all(q <= hi + 20):
                    err(f"§10: Lanze bei {tilt:+.0f}° trifft {el.get('name')}")
                    break
    if (lpts[:, 1] + pivot[1]).min() < 0:
        err("§10: Lanze bei 0° unter den Füßen")


def face_rect(f, t, d):
    axis = {"east": 0, "west": 0, "up": 1, "down": 1, "south": 2, "north": 2}[d]
    plane = t[axis] if d in ("east", "up", "south") else f[axis]
    others = [i for i in range(3) if i != axis]
    return axis, plane, [(f[i], t[i]) for i in others]


def check_coplanar(path):
    data = load(path)
    if not data:
        return
    els = data.get("elements", [])
    found = []
    for i in range(len(els)):
        for j in range(i + 1, len(els)):
            a, b = els[i], els[j]
            ma, oa = el_rot(a)
            mb, ob = el_rot(b)
            if not np.allclose(ma, mb, atol=1e-6):
                continue
            shift = (ma.T - np.eye(3)) @ (ob - oa) if a.get("rotation") else np.zeros(3)
            fa, ta = np.array(a["from"], dtype=float), np.array(a["to"], dtype=float)
            fb, tb = np.array(b["from"], dtype=float) + shift, np.array(b["to"], dtype=float) + shift
            for d in set(a.get("faces", {})) & set(b.get("faces", {})):
                ax, pa, ra = face_rect(fa, ta, d)
                _, pb, rb = face_rect(fb, tb, d)
                if abs(pa - pb) > 1e-3:
                    continue
                if all(min(ra[k][1], rb[k][1]) - max(ra[k][0], rb[k][0]) > 1e-3 for k in range(2)):
                    found.append(f"{a.get('name')}/{b.get('name')} {d}")
    if found:
        err(f"{rel(path)}: {len(found)} deckungsgleiche Flächen (Z-Fighting), z. B. {', '.join(found[:4])}")


def walk_item(node, origin):
    if not isinstance(node, dict):
        return
    if node.get("type") == "minecraft:model":
        mid = node["model"]
        if mid.startswith(NS + ":") and not (ASSETS / "models" / f"{mid.split(':', 1)[1]}.json").exists():
            err(f"{origin}: Modell {mid} fehlt")
    for key in ("model", "fallback"):
        if key in node:
            walk_item(node[key], origin)
    for case in node.get("cases", []):
        walk_item(case.get("model"), origin)


def check_items():
    for path in sorted((ASSETS / "items").rglob("*.json")):
        data = load(path)
        if data:
            walk_item(data.get("model"), rel(path))
    for path in sorted((ASSETS / "blockstates").glob("*.json")):
        data = load(path)
        for key, v in (data or {}).get("variants", {}).items():
            mid = v["model"]
            if not (ASSETS / "models" / f"{mid.split(':', 1)[1]}.json").exists():
                err(f"{rel(path)}: Modell {mid} fehlt")
    for path in sorted((ASSETS / "particles").glob("*.json")):
        data = load(path)
        for sprite in (data or {}).get("textures", []):
            if not (ASSETS / "textures/particle" / f"{sprite.split(':', 1)[1]}.png").exists():
                err(f"{rel(path)}: Partikel-Textur {sprite} fehlt")
    for want in ("wd4", "pump", "dirt_cannon", "job_marker"):
        if not (ASSETS / "items" / f"{want}.json").exists():
            err(f"items/{want}.json fehlt")


def main():
    for path in sorted((ASSETS / "models").rglob("*.json")):
        check_model(path)
    for path in sorted((ASSETS / "textures").rglob("*.png")):
        check_png(path)
    check_decals()
    check_wd4()
    for name in COPLANAR:
        check_coplanar(ASSETS / "models/item" / f"{name}.json")
    check_items()
    for w in warnings:
        print("Warnung:", w)
    for e in errors:
        print("FEHLER:", e)
    print(f"validate: {len(errors)} Fehler, {len(warnings)} Warnungen")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
