import json
import math
import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent / "wdkit"))

import kit
import paint
import wd

U = 62.5
P = wd.WD4
ICON_VIEW = (55, 135, 0)
ICON_TILT = -18.0
SCENE_SCALE = 0.5
OBSOLETE = (
    "models/item/hl80_body.json",
    "models/item/hl80_rotor.json",
    "models/item/hl80_rotor_blur.json",
    "items/render/hl80_body.json",
    "items/render/hl80_rotor.json",
    "items/render/hl80_rotor_blur.json",
    "items/hl80.json",
    "textures/item/rotor_blur.png",
)
MODELS = ("wd4_body", "wd4_prop_cw", "wd4_prop_ccw", "wd4_prop_blur", "wd4_lance")


def motor_bell(region, ctx):
    h, w = region.shape[:2]
    base = wd.c("#2b2f35")
    paint.fill(region, base)
    if ctx.side == "side":
        for x in range(w):
            region[:, x, :3] = paint.shade(base, 1.25 if x % 2 == 0 else 0.8)
        if h >= 2:
            region[0, :, :3] = wd.c("#8a929c")
    else:
        region[..., :3] = paint.shade(base, 0.9)
        if w >= 2 and h >= 2:
            region[h // 2, w // 2, :3] = wd.c("#9ea7b2")
    paint.noise(region, ctx, 0.02)


def blade(region, ctx):
    h, w = region.shape[:2]
    base = wd.c("#202429")
    paint.fill(region, base)
    yy, xx = np.mgrid[0:h, 0:w]
    region[((xx + yy) % 2) == 0, :3] = wd.c("#2a2f35")
    if ctx.side == "side":
        region[..., :3] = paint.shade(region[..., :3], 1.25)
    if ctx.side == "bottom":
        region[..., :3] = paint.shade(region[..., :3], 0.85)
    paint.noise(region, ctx, 0.03)


def blur_disc(region, ctx):
    h, w = region.shape[:2]
    r = P["prop_d"] / U / 2
    yy, xx = np.mgrid[0:h, 0:w]
    d = np.hypot(xx + 0.5 - r, yy + 0.5 - r) / r
    region[..., :3] = np.array([92.0, 96.0, 102.0])
    a = np.where(d <= 1.02, 0.2 + 0.1 * np.clip(1 - d, 0, 1), 0.0)
    a[d < 0.2] = 0.32
    ring = (d > 0.84) & (d <= 1.02)
    region[ring, :3] = np.array([150.0, 128.0, 60.0])
    a[ring] = 0.26
    region[..., 3] = np.clip(a, 0, 1) * 255


def battery(region, ctx):
    h, w = region.shape[:2]
    base = wd.c("#4a5058")
    paint.fill(region, base)
    paint.noise(region, ctx, 0.03)
    if ctx.side == "side":
        if h >= 3:
            region[0, :, :3] = paint.shade(base, 1.45)
            region[1:3, :, :3] = paint.shade(base, 1.12)
            region[h - 1, :, :3] = paint.shade(base, 0.7)
    elif ctx.side == "top" and w >= 2 and h >= 2:
        paint.edges(region, paint.shade(base, 1.3), paint.shade(base, 0.72))


def sensor(region, ctx):
    h, w = region.shape[:2]
    base = wd.c("#10161e")
    paint.fill(region, base)
    for y in range(h):
        region[y, :, :3] = paint.shade(base, 1.3 - 0.4 * y / max(1, h - 1))
    if ctx.side == "side" and w >= 3:
        for x in (0, w - 1):
            region[h // 2, x, :3] = wd.c("#8fc4f0")


def register():
    for name, painter in (("wd4_motor", motor_bell), ("wd4_blade", blade), ("wd4_blur", blur_disc),
                          ("wd4_battery", battery), ("wd4_sensor", sensor), ("wd4_hull", wd.lacquer("#5f6771")),
                          ("wd4_frame", wd.lacquer("#454b53")), ("wd4_bay", wd.lacquer("#6c747e")), ("wd4_carbon", wd.carbon("#40464e"))):
        paint.register(name, painter)


def yaw_for(angle):
    return 90.0 - angle


def beam(m, p0, p1, w, h, material, name, **kw):
    p0 = np.array(p0, dtype=float)
    p1 = np.array(p1, dtype=float)
    d = p1 - p0
    length = float(np.linalg.norm(d))
    flat = math.hypot(d[0], d[2])
    tilt = math.degrees(math.atan2(d[1], flat))
    yaw = math.degrees(math.atan2(-d[2], d[0]))
    rot = kit.element_matrix(0, yaw, 0) @ kit.element_matrix(0, 0, tilt)
    angles = kit.euler_zyx(rot)
    mid = (p0 + p1) / 2
    return m.box(mid[0] - length / 2, mid[1] - h / 2, mid[2] - w / 2, mid[0] + length / 2, mid[1] + h / 2,
                 mid[2] + w / 2, material, name=name, rot=angles, origin=tuple(mid), **kw)


def level(m, angle, r0, r1, y0, y1, half, material, name, **kw):
    x0, z0 = wd.wd4_arm_point(angle, (r0 + r1) / 2)
    return m.box(x0 - (r1 - r0) / 2, y0, z0 - half, x0 + (r1 - r0) / 2, y1, z0 + half, material, name=name,
                 rot=(0, yaw_for(angle), 0), origin=(x0, (y0 + y1) / 2, z0), **kw)


def arm_at(angle, r):
    r0, r1 = P["arm_root_r"], P["motor_r"]
    y = P["arm_root_y"] + (P["arm_end_y"] - P["arm_root_y"]) * (r - r0) / (r1 - r0)
    x, z = wd.wd4_arm_point(angle, r)
    return x, y, z


def lamp_for(angle):
    if abs(angle) > 90:
        return "lamp_white"
    return "lamp_green" if angle > 0 else "lamp_red"


def build_hull(m):
    hx = P["hull_x"]
    hy0, hy1 = P["hull_y"]
    hz = P["hull_z"]
    m.box(-hx, hy0, -hz, hx, hy1, hz, "wd4_hull", name="hull_core")
    rx0, rx1 = P["rail_x"]
    ry0, ry1 = P["rail_y"]
    rz = P["rail_z"]
    for s in (-1, 1):
        m.box(s * rx0, ry0, -rz, s * rx1, ry1, rz, "wd4_frame", name="rail", faces={"up": "amber"})
    front = wd.pixels("wd4_sensor_eyes", ((0.15, 0.5, "#9fd4ff"), (0.85, 0.5, "#9fd4ff")))
    m.box(-75, 406.25, -hz - 6.25, 75, 443.75, -hz, "wd4_sensor", name="sensor_front", skip=("south",),
          decals={"north": front})
    m.box(-75, 406.25, hz, 75, 443.75, hz + 6.25, "wd4_sensor", name="sensor_back", skip=("north",),
          decals={"south": front})
    for s, n in ((1, "sensor_right"), (-1, "sensor_left")):
        m.box(s * rx1, 418.75, -62.5, s * (rx1 + 6.25), 443.75, 62.5, "wd4_sensor", name=n,
              skip=("west" if s > 0 else "east",), decals={"east" if s > 0 else "west": front})
    m.box(-18.75, 450, hz, 18.75, 462.5, hz + 6.25, "lamp_amber", name="status_lamp", skip=("north",))
    nx, ny, nz = P["nav_cam"]
    m.box(-31.25, 343.75, -hz - 12.5, 31.25, hy0, -hz + 37.5, "hull_dark", name="nav_housing")
    m.box(-18.75, ny - 9.375, nz - 3.125, 18.75, ny + 9.375, -hz - 12.5, "lens", name="nav_lens", skip=("south",))


def build_top(m):
    hy1 = P["hull_y"][1]
    m.box(-106.25, hy1, -143.75, 106.25, 493.75, -18.75, "wd4_bay", name="battery_bay", skip=("down",))
    for s in (-1, 1):
        m.box(s * 12.5, 493.75, -137.5, s * 100, 581.25, -25, "wd4_battery", name="battery", skip=("down",))
        m.box(s * 25, 581.25, -112.5, s * 87.5, 593.75, -50, "amber", name="battery_latch", skip=("down",))
    m.box(-93.75, hy1, -6.25, 93.75, 481.25, 137.5, "wd4_bay", name="deck", skip=("down",))
    m.octa_y(0, 100, 481.25, 531.25, 31.25, "steel_dark", name="gnss_mast", skip=("down",))
    dot = wd.pixels("wd4_gnss_dot", ((0.5, 0.5, wd.AMBER),))
    m.box(-56.25, 531.25, 56.25, 56.25, 550, 143.75, "radar", name="gnss", decals={"up": dot})
    for s in (-1, 1):
        m.box(s * 78.125, 468.75, 112.5, s * 109.375, 600, 131.25, "rubber", name="antenna", skip=("down",))


def build_arms(m):
    w = P["arm_w"]
    py0, py1 = P["pod_y"]
    my0, my1 = P["motor_y"]
    for angle in P["arm_angles"]:
        beam(m, arm_at(angle, P["arm_root_r"]), arm_at(angle, P["motor_r"] - 25), w, w, "wd4_carbon", "arm")
        beam(m, arm_at(angle, 240), arm_at(angle, 290), w + 12.5, w + 12.5, "steel_dark", "arm_lock")
        level(m, angle, P["motor_r"] - 43.75, P["motor_r"] + 43.75, py0, py1, 37.5, "wd4_frame", "motor_pod")
        level(m, angle, P["motor_r"] + 43.75, P["motor_r"] + 50, 381.25, 400, 18.75, lamp_for(angle), "arm_led",
              skip=("west",))
        mx, mz = wd.wd4_arm_point(angle)
        m.octa_y(mx, mz, my0, my1, P["motor_d"], "wd4_motor", name="motor", phase=yaw_for(angle) % 45)


def build_legs(m):
    lx = P["leg_x"]
    top = P["leg_top"]
    sz = P["skid_z"]
    for s in (-1, 1):
        x = s * lx
        m.box(x - 31.25, top - 31.25, -37.5, x + 31.25, top, 37.5, "amber", name="leg_mount", skip=("up",))
        m.box(x - 18.75, 56.25, -18.75, x + 18.75, top - 31.25, 18.75, "wd4_carbon", name="leg", skip=("up", "down"))
        m.box(x - 25, 31.25, -43.75, x + 25, 56.25, 43.75, "steel_dark", name="leg_foot")
        m.box(x - 18.75, 0, -sz, x + 18.75, 31.25, sz, "steel_dark", name="skid", faces={"down": "rubber"})
        for f in (-1, 1):
            m.box(x - 21.875, 0, f * sz, x + 21.875, 37.5, f * (sz + 18.75), "rubber", name="skid_cap",
                  skip=("north" if f > 0 else "south",))


def build_kit(m):
    bx = P["box_x"]
    by0, by1 = P["box_y"]
    bz0, bz1 = P["box_z"]
    hy0 = P["hull_y"][0]
    m.octa_y(0, 18.75, 325, hy0, 75, "steel_dark", name="kit_neck")
    m.box(-62.5, by1, -31.25, 62.5, 325, 68.75, "wd4_carbon", name="kit_plate")
    side = wd.combo("wd4_box_side", wd.row("wd4_box_stripe", 0.34, wd.AMBER))
    m.box(-bx, by0, bz0, bx, by1, bz1, "wd4_hull", name="valve_box", decals={"east": side, "west": side})
    m.box(bx, 206.25, 0, bx + 31.25, 262.5, 62.5, "hull_dark", name="valve", skip=("west",))
    m.box(bx + 31.25, 218.75, 12.5, bx + 43.75, 250, 50, "amber", name="valve_knob", skip=("west",))
    px, py, pz = P["pivot"]
    m.box(-43.75, 115.625, pz - 31.25, 43.75, by0, pz + 31.25, "hull_dark", name="lance_mount", skip=("up",))
    m.octa_x(0, py, pz, 112.5, 43.75, "amber", name="tilt_axle")
    fx, fy, fz = P["fpv"]
    bz0 = P["box_z"][0]
    m.box(fx - 25.0, fy - 25.0, fz + 6.25, fx + 25.0, fy + 25.0, bz0, "hull_dark", name="fpv_housing", skip=("south",))
    m.box(fx - 12.5, fy - 12.5, fz - 6.25, fx + 12.5, fy + 12.5, fz + 6.25, "lens", name="fpv_lens", skip=("south",))
    hx, hy, hz = P["hose_port"]
    m.octa_y(0, 0, 143.75, by0, 31.25, "steel_dark", name="hose_stem", skip=("up",))
    hole = wd.pixels("wd4_port_hole", ((0.5, 0.5, "#0b0c0e"),))
    m.octa_y(0, 0, hy, 143.75, 37.5, "amber", name="hose_coupling", faces=None, decals={"down": hole})


def build_body():
    m = kit.Model("wd4_body", sub="drone", tex=64, seed=41)
    build_hull(m)
    build_top(m)
    build_arms(m)
    build_legs(m)
    build_kit(m)
    return m


def build_lance(m=None, origin=(0.0, 0.0, 0.0)):
    own = m is None
    if own:
        m = kit.Model("wd4_lance", sub="drone", tex=32, seed=43)
    ox, oy, oz = origin
    length = P["lance_len"]
    m.octa_x(ox, oy, oz, 75, 37.5, "steel_dark", name="lance_hub")
    m.box(ox - 20, oy - 20, oz - length + 100, ox + 20, oy + 20, oz + 12.5, "steel", name="lance_tube")
    for z in (250.0, 525.0):
        m.box(ox - 28.125, oy - 28.125, oz - z - 15.625, ox + 28.125, oy + 28.125, oz - z + 15.625, "amber",
              name="lance_clamp")
    m.octa_z(ox, oy, oz - length + 62.5, 75, 75, "brass", name="nozzle")
    face = wd.pixels("wd4_nozzle_face", ((0.5, 0.5, "#0b0c0e"),))
    m.box(ox - 21.875, oy - 21.875, oz - length, ox + 21.875, oy + 21.875, oz - length + 25, "steel_dark",
          name="nozzle_tip", skip=("south",), decals={"north": face})
    return m


def build_prop(ccw):
    m = kit.Model("wd4_prop_ccw" if ccw else "wd4_prop_cw", sub="drone", tex=32, seed=21)
    m.octa_y(0, 0, -12.5, 18.75, 75, "hull_dark", name="hub")
    m.box(-87.5, -10, -20, 87.5, 10, 20, "steel_dark", name="fold_yoke")
    m.box(-18.75, 18.75, -18.75, 18.75, 37.5, 18.75, "amber" if ccw else "steel", name="prop_nut", skip=("down",))
    spin = -1 if ccw else 1
    r = P["prop_d"] / 2
    for k in range(2):
        yaw = 180.0 * k
        for r0, r1, chord, pitch, mat in ((75, 175, 62.5, 12, "wd4_blade"), (175, 237.5, 50, 8, "wd4_blade"),
                                          (237.5, r, 43.75, 6, "amber")):
            m.box(r0, -7.5, -chord / 2, r1, 7.5, chord / 2, mat, name="blade",
                  rot=(-spin * pitch, yaw, 0), origin=(0, 0, 0))
    return m


def build_blur():
    m = kit.Model("wd4_prop_blur", sub="drone", tex=32, translucent=True, seed=22)
    r = P["prop_d"] / 2
    m.box(-r, -3, -r, r, 3, r, "wd4_blur", name="blur_disc", only=("up", "down"))
    m.octa_y(0, 0, -12.5, 18.75, 75, "hull_dark", name="hub")
    m.box(-18.75, 18.75, -18.75, 18.75, 37.5, 18.75, "steel", name="prop_nut", skip=("down",))
    return m


def build_icon():
    m = kit.Model("wd4_icon", sub="drone", tex=64, seed=61)
    m.box(-140, 360, -190, 140, 480, 190, "wd4_hull", name="hull")
    for s in (-1, 1):
        m.box(s * 140, 395, -290, s * 215, 465, 290, "wd4_frame", name="rail", faces={"up": "amber"})
        m.box(s * 15, 480, -170, s * 120, 640, -30, "wd4_battery", name="battery", skip=("down",))
        m.box(s * 35, 640, -140, s * 100, 665, -60, "amber", name="latch", skip=("down",))
        m.box(s * 180 - 35, 60, -40, s * 180 + 35, 395, 40, "wd4_carbon", name="leg")
        m.box(s * 180 - 40, 0, -270, s * 180 + 40, 60, 270, "steel_dark", name="skid")
    m.box(-70, 480, 40, 70, 560, 160, "radar", name="gnss")
    ay0, ay1 = 440.0, 400.0
    for angle in P["arm_angles"]:
        x0, z0 = wd.wd4_arm_point(angle, 180)
        x1, z1 = wd.wd4_arm_point(angle, P["motor_r"])
        beam(m, (x0, ay0, z0), (x1, ay1, z1), 75, 75, "wd4_carbon", "arm")
        mx, mz = x1, z1
        m.cbox(mx, 360, mz, 130, 75, 130, "wd4_frame", name="pod")
        m.cbox(mx, 435, mz, 120, 70, 120, "wd4_motor", name="motor")
        m.cbox(mx, 505, mz, 70, 30, 70, "amber", name="cap")
        prop_yaw = yaw_for(angle) + 90.0
        m.box(mx - 200, 490, mz - 40, mx + 200, 520, mz + 40, "wd4_blade", name="prop", rot=(0, prop_yaw, 0),
              origin=(mx, 505, mz))
        for e in (-1, 1):
            m.box(mx + e * 200, 490, mz - 35, mx + e * 270, 520, mz + 35, "amber", name="prop_tip",
                  rot=(0, prop_yaw, 0), origin=(mx, 505, mz))
    m.box(-90, 170, -80, 90, 330, 120, "wd4_hull", name="box")
    m.box(-55, 120, -110, 55, 175, -30, "hull_dark", name="mount")
    m.box(-35, 100, -35, 35, 170, 35, "amber", name="port")
    pivot = np.array([0.0, 145.0, -70.0])
    t = math.radians(ICON_TILT)
    tip = pivot + 600.0 * np.array([0.0, math.sin(t), -math.cos(t)])
    beam(m, tuple(pivot), tuple(tip), 60, 60, "steel", "lance")
    nz = tip + 40.0 * np.array([0.0, math.sin(t), -math.cos(t)])
    beam(m, tuple(tip - 20.0 * np.array([0.0, math.sin(t), -math.cos(t)])), tuple(nz), 110, 110, "brass",
         "nozzle")
    return m


def scene_parts(blur=False, phase=0.0, tilt=0.0):
    parts = []
    for i, (x, y, z, spin) in enumerate(wd.wd4_rotors()):
        mid = "washdown:item/wd4_prop_blur" if blur else (
            "washdown:item/wd4_prop_ccw" if spin > 0 else "washdown:item/wd4_prop_cw")
        parts.append((mid, phase + 23.0 + 41.0 * i, (x, y, z)))
    parts.append(("washdown:item/wd4_lance", 0.0, P["pivot"], U, kit.ANCHOR_V, tilt))
    return parts


def write_scene():
    body = json.loads(wd.model_path("washdown:item/wd4_body").read_text())
    names = ("wd4_prop_cw", "wd4_prop_ccw", "wd4_lance")
    subs = {n: json.loads(wd.model_path(f"washdown:item/{n}").read_text()) for n in names}
    slots = {"wd4_prop_cw": "#1", "wd4_prop_ccw": "#2", "wd4_lance": "#3"}
    textures = {"0": body["textures"]["0"], "particle": body["textures"]["0"]}
    for n, slot in slots.items():
        textures[slot[1:]] = subs[n]["textures"]["0"]
    anchor = kit.ANCHOR_V
    elements = kit.place_elements(body, "#0", 0.0, anchor, SCENE_SCALE, anchor)
    for part in scene_parts():
        mid, yaw, (x, y, z) = part[:3]
        name = mid.split("/")[-1]
        at = anchor + np.array([x, y, z]) / U
        elements += kit.place_elements(subs[name], slots[name], yaw, at, SCENE_SCALE, anchor)
    data = {"credit": body["credit"], "texture_size": body["texture_size"], "textures": textures,
            "elements": elements, "gui_light": "side",
            "display": {"ground": {"rotation": [0, 0, 0], "translation": [0, 1.0, 0], "scale": [0.5, 0.5, 0.5]}}}
    kit.dump_json(wd.model_path("washdown:item/wd4_scene"), data)
    return "washdown:item/wd4_scene"


def built():
    register()
    return dict(
        wd4_body=build_body(),
        wd4_prop_cw=build_prop(False),
        wd4_prop_ccw=build_prop(True),
        wd4_prop_blur=build_blur(),
        wd4_lance=build_lance(),
        wd4_icon=build_icon(),
    )


def generate():
    models = built()
    for name in MODELS:
        wd.write_model(models[name], bbmodel=name)
        wd.write_render_item(name, models[name].model_id)
    icon = models["wd4_icon"]
    display, pre = wd.display_for(icon, ICON_VIEW, 15.5)
    wd.write_model(icon, display, bbmodel="wd4_icon")
    scene_id = write_scene()
    wd.write_item("wd4", icon.model_id, pre, cases=[("ground", scene_id)])
    for rel in OBSOLETE:
        path = wd.ASSETS / rel
        if path.exists():
            path.unlink()
    for path in (wd.ASSETS / "textures/item").glob("paint_*.png"):
        path.unlink()
    return models


if __name__ == "__main__":
    generate()
