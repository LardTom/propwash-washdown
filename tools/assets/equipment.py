import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent / "wdkit"))

import kit
import paint
import wd


def hose_coil(region, ctx):
    h, w = region.shape[:2]
    dark = wd.c("#1c1d20")
    mid = wd.c("#2e3034")
    paint.fill(region, mid)
    if ctx.side == "side":
        for x in range(w):
            region[:, x, :3] = mid if x % 2 == 0 else dark
            if x % 4 == 1:
                region[h // 2, x, :3] = wd.c(wd.AMBER_DARK)
    else:
        for y in range(h):
            region[y, :, :3] = mid if y % 2 == 0 else dark
    paint.noise(region, ctx, 0.04)


def gauge(region, ctx):
    h, w = region.shape[:2]
    paint.fill(region, wd.c("#eef1f4"))
    if ctx.side == "side" and w >= 3 and h >= 3:
        paint.edges(region, wd.c("#9aa1aa"), wd.c("#6e747c"))
        cx, cy = w // 2, h // 2
        region[cy, cx, :3] = wd.c(INK_DARK)
        region[max(0, cy - 1), min(w - 1, cx + 1), :3] = wd.c("#d8453c")
    else:
        region[..., :3] = wd.c("#9aa1aa")


INK_DARK = "#14161a"


def vent(region, ctx):
    h, w = region.shape[:2]
    base = wd.c("#24282e")
    paint.fill(region, base)
    for y in range(0, h, 2):
        region[y, :, :3] = wd.c("#3b414a")


def hazard_bands(region, ctx):
    h, w = region.shape[:2]
    paint.fill(region, wd.c(wd.INK))
    if ctx.side == "side":
        for y in range(h):
            if (y // 2) % 2 == 0:
                region[y, :, :3] = wd.c(wd.AMBER)
        region[:, w - 1:, :3] = paint.shade(region[:, w - 1:, :3], 0.8)
    else:
        region[..., :3] = wd.c(wd.AMBER)
    paint.noise(region, ctx, 0.02)


def bell_mouth(region, ctx):
    h, w = region.shape[:2]
    paint.fill(region, wd.c("#1a1410"))
    if w >= 3 and h >= 3:
        region[1:h - 1, 1:w - 1, :3] = wd.c("#5b3f26")
        region[h // 2, w // 2, :3] = wd.c("#7c5a37")
        region[h // 2 - 1, w // 2 + 1, :3] = wd.c("#4a3220")


def register():
    for name, painter in (("wd_hose_coil", hose_coil), ("wd_gauge", gauge), ("wd_vent", vent),
                          ("wd_hazard_bands", hazard_bands), ("wd_bell_mouth", bell_mouth)):
        paint.register(name, painter)


def px_model(key, folder, tex=64, seed=3):
    return kit.Model(key, folder=folder, tex=tex, unit_mm=1.0, anchor=(0.0, 0.0, 0.0), seed=seed)


def build_pump():
    m = px_model("pump", "block", tex=64, seed=61)
    for z0, z1 in ((1, 2.5), (13.5, 15)):
        m.box(0.5, 0, z0, 15.5, 1, z1, "steel_dark", name="skid_rail")
    for x0, x1 in ((0.5, 2), (14, 15.5)):
        m.box(x0, 0, 2.5, x1, 1, 13.5, "steel_dark", name="skid_cross", skip=("north", "south"))
    side_vent = wd.combo("pump_side", wd.row("pump_vent_a", 0.4, "#24282e", 0.25, 0.75),
                         wd.row("pump_vent_b", 0.65, "#24282e", 0.25, 0.75))
    m.box(1.5, 1, 1.5, 9.5, 9, 8.5, "amber", name="pump_housing", decals={"west": side_vent, "north": side_vent})
    m.box(0.5, 2, 3, 1.5, 6, 7, "brass", name="pump_head", skip=("east",))
    m.box(0, 3.5, 4.5, 0.5, 4.5, 5.5, "steel", name="pump_outlet", skip=("east",))
    level = wd.combo("tank_level", wd.col("tank_window", 0.8, "#4aa3ff", 0.25, 0.9))
    m.box(1.5, 9, 1.5, 9.5, 14, 8.5, "hdpe", name="water_tank", decals={"west": level, "north": level})
    m.box(4.5, 14, 4, 6.5, 15, 6, "amber", name="tank_cap")
    m.box(9.5, 1, 1.5, 15, 10.5, 4.5, "panel", name="control_panel")
    m.box(10.5, 6, 0.75, 13.5, 9, 1.5, "wd_gauge", name="manometer", skip=("south",))
    m.box(10, 2.5, 1, 11, 3.5, 1.5, "signal_green", name="button_start", skip=("south",))
    m.box(12, 2.5, 1, 13, 3.5, 1.5, "signal_red", name="button_stop", skip=("south",))
    m.box(13.75, 2.5, 0.75, 14.75, 4.5, 1.5, "amber", name="pressure_knob", skip=("south",))
    m.box(9.5, 1, 4.5, 15, 7, 8.5, "hull", name="motor_box", decals={"east": side_vent})
    m.round_x(2.5, 7, 12, 1, 8, "steel_dark", name="reel_flange")
    m.round_x(13.5, 7, 12, 1, 8, "steel_dark", name="reel_flange")
    m.round_x(8, 7, 12, 10, 6.5, "wd_hose_coil", name="reel_drum")
    m.box(1, 6.5, 11.5, 15, 7.5, 12.5, "steel", name="reel_axle", skip=("north", "south"))
    for x0, x1 in ((1, 2), (14, 15)):
        m.box(x0, 1, 11, x1, 6.5, 13, "steel_dark", name="reel_support")
    m.box(15, 7, 11.5, 16, 10, 12.5, "steel", name="crank_arm")
    m.box(15.25, 9.5, 10.5, 16, 10.5, 11.5, "rubber", name="crank_knob")
    m.box(7.25, 10.25, 7.5, 8.75, 11.25, 9.25, "rubber", name="hose_lead")
    m.box(7, 10, 6.5, 9, 11.5, 7.5, "amber", name="hose_coupling")
    for x0, x1 in ((0.5, 1.5), (14.5, 15.5)):
        m.box(x0, 1, 14.5, x1, 14, 15.5, "steel_dark", name="handle_post")
    m.box(0.5, 14, 14.25, 15.5, 15, 15.75, "rubber", name="handle_grip")
    return m


def build_cannon():
    m = px_model("dirt_cannon", "item", tex=64, seed=71)
    cx, cy = 8.0, 9.0
    m.round_z(cx, cy, 1.25, 2.5, 7.5, "amber", name="muzzle_bell", decals={"north": bell_mouth_decal()})
    m.round_z(cx, cy, 6.5, 8, 5, "steel_dark", name="barrel")
    m.round_z(cx, cy, 6.0, 1.2, 5.6, "amber_dark", name="barrel_band")
    gauge_side = wd.combo("cannon_gauge", wd.pixels("cannon_gauge_px", ((0.5, 0.4, "#eef1f4"), (0.62, 0.3, "#d8453c"))))
    m.box(4.5, 5, 10, 11.5, 12, 16, "hull", name="breech", decals={"east": gauge_side})
    m.box(5, 12, 9.5, 11, 13.5, 15.5, "amber_dark", name="hopper_neck")
    m.box(4, 13.5, 8.5, 12, 16, 16.5, "amber", name="hopper", skip=("up",))
    m.box(4.5, 15.25, 9, 11.5, 15.75, 16, "dirt", name="hopper_dirt", only=("up",))
    for x, z, s in ((6, 11, 1.5), (9, 13, 2), (7.5, 14.5, 1)):
        m.box(x, 15.75, z, x + s, 15.75 + s * 0.75, z + s, "dirt", name="dirt_clump", skip=("down",))
    m.box(2.5, 6.5, 10.5, 4.5, 9.5, 15.5, "hull_light", name="air_tank")
    m.box(2.75, 9.5, 12.5, 3.75, 10.5, 13.5, "amber", name="air_valve")
    m.box(6.5, 1, 12, 9.5, 5, 15, "rubber", name="grip", rot=(-15, 0, 0), origin=(8, 5, 13.5))
    m.box(7.5, 3.5, 10.5, 8.5, 5, 11.25, "steel", name="trigger")
    m.box(7, 3.5, 4, 9, 6.5, 6, "rubber", name="foregrip")
    m.box(5.5, 6, 16, 10.5, 11, 17.5, "rubber", name="butt_pad")
    return m


def bell_mouth_decal():
    def fn(region, ctx):
        bell_mouth(region, ctx)

    return wd.named("bell_mouth", fn)


def build_marker():
    m = px_model("job_marker", "item", tex=32, seed=81)
    m.box(7.5, 1, 7.5, 8.5, 13, 8.5, "wd_hazard_bands", name="staff")
    m.box(7, 1.5, 7, 9, 5.5, 9, "rubber", name="grip")
    m.box(7.25, 0, 7.25, 8.75, 1.5, 8.75, "amber", name="pommel")
    lens = wd.combo("marker_lens", wd.pixels("marker_lens_px", ((0.5, 0.5, "#3ddc84"),)))
    m.box(6.5, 13, 6.5, 9.5, 15.5, 9.5, "hull", name="head", decals={"north": lens, "east": lens})
    m.box(6, 15.5, 6, 10, 16.5, 7, "amber", name="corner_a")
    m.box(6, 15.5, 7, 7, 16.5, 10, "amber", name="corner_b")
    flag = wd.combo("marker_flag", wd.pixels("marker_flag_px", ((0.3, 0.5, "#eef1f4"), (0.6, 0.5, "#eef1f4"))))
    m.box(8.5, 10, 7.875, 12.5, 12.5, 8.125, "amber", name="pennant", decals={"north": flag, "south": flag})
    m.box(12.5, 10.5, 7.875, 13.5, 12, 8.125, "amber", name="pennant_tip")
    return m


def marker_display(model):
    display, pre = wd.display_for(model, (20, 30, -40), 15.5, targets={"ground": 7.0, "fixed": 14.0},
                                  rotations={"thirdperson_righthand": (0, 0, 0), "thirdperson_lefthand": (0, 0, 0),
                                             "firstperson_righthand": (0, -10, 10), "firstperson_lefthand": (0, 10, -10),
                                             "fixed": (0, 180, -40), "ground": (0, 0, 0)},
                                  offsets={"thirdperson_righthand": (0, 1, 0.5), "thirdperson_lefthand": (0, 1, 0.5),
                                           "firstperson_righthand": (1.13, 3.2, 1.13),
                                           "firstperson_lefthand": (1.13, 3.2, 1.13)})
    return display, pre


def blockstate():
    variants = {}
    for facing, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270)):
        v = {"model": "washdown:block/pump"}
        if y:
            v["y"] = y
        variants[f"facing={facing}"] = v
    return {"variants": variants}


def built():
    register()
    return dict(pump=build_pump(), dirt_cannon=build_cannon(), job_marker=build_marker())


def generate():
    models = built()
    pump = models["pump"]
    wd.write_model(pump, wd.BLOCK_DISPLAY, bbmodel="pump")
    kit.dump_json(wd.ASSETS / "blockstates" / "pump.json", blockstate())
    wd.write_item("pump", pump.model_id)
    cannon = models["dirt_cannon"]
    display, pre = wd.display_for(cannon, (30, 140, 0), 15.5)
    wd.write_model(cannon, display, bbmodel="dirt_cannon")
    wd.write_item("dirt_cannon", cannon.model_id, pre)
    marker = models["job_marker"]
    display, pre = marker_display(marker)
    wd.write_model(marker, display, bbmodel="job_marker")
    wd.write_item("job_marker", marker.model_id, pre)
    return models


if __name__ == "__main__":
    generate()
