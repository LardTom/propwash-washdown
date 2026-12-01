import sys
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent / "wdkit"))

import kit
import wd

N = 16
TILE = 8
T = N * TILE
KINDS = ("dirt", "soot", "moss", "algae", "lime", "rust")
COVERAGE = (0.14, 0.38, 0.66, 0.97)
ALPHA = (0.55, 0.72, 0.86, 0.96)


def hexa(v):
    return wd.c(v)


_FIELDS = {}


def periodic(seed, fx, fy, octaves, size=T):
    key = (seed, fx, fy, octaves, size)
    if key in _FIELDS:
        return _FIELDS[key]
    rng = np.random.default_rng(seed)
    f = np.fft.fftfreq(size, 1.0 / size)
    kx, ky = np.meshgrid(f, f)
    k = np.hypot(kx / max(fx, 1), ky / max(fy, 1))
    keep = (k <= 1.0001) & ~((kx == 0) & (ky == 0))
    amp = rng.normal(size=(size, size)) / (0.35 + k) ** octaves
    phase = rng.uniform(0, 2 * np.pi, (size, size))
    out = np.real(np.fft.ifft2(np.where(keep, amp * np.exp(1j * phase), 0)))
    out -= out.min()
    out /= max(out.max(), 1e-9)
    _FIELDS[key] = out
    return out


def block(seed, fx, fy, octaves):
    return periodic(seed, fx * TILE, fy * TILE, octaves)


def rank(field):
    flat = field.ravel()
    order = flat.argsort().argsort()
    return (order / (flat.size - 1)).reshape(field.shape)


def palette_pick(colors, t):
    t = np.clip(t, 0, 0.9999)
    idx = (t * len(colors)).astype(int)
    return np.array([hexa(colors[i]) for i in range(len(colors))])[idx]


def neighbours(mask):
    up = np.roll(mask, 1, axis=0)
    left = np.roll(mask, 1, axis=1)
    down = np.roll(mask, -1, axis=0)
    right = np.roll(mask, -1, axis=1)
    return up, left, down, right


def shade_edges(rgb, mask, light=1.15, dark=0.78):
    up, left, down, right = neighbours(mask)
    out = rgb.copy()
    top = mask & ~up
    bottom = mask & ~down
    out[top] = np.clip(out[top] * light, 0, 255)
    out[bottom] = np.clip(out[bottom] * dark, 0, 255)
    return out


def macro(seed):
    return periodic(seed, 3, 3, 1.0)


def dirt(stage):
    field = block(101, 3, 3, 1.3) * 0.55 + block(102, 5, 5, 0.6) * 0.2 + macro(105) * 0.25
    tone = block(103, 4, 4, 0.8) * 0.7 + macro(106) * 0.3
    level = rank(field)
    mask = level >= 1.0 - COVERAGE[stage]
    cols = ("#4a3220", "#5b3f26", "#6b4a2c", "#7c5a37", "#8a6a45")
    t = np.clip(tone * 0.7 + (level - 0.5) * 0.6 + 0.15, 0, 1)
    rgb = palette_pick(cols, t)
    rgb = shade_edges(rgb, mask, 1.12, 0.8)
    a = ALPHA[stage] * (0.8 + 0.2 * rank(tone))
    speck = rank(block(104, 5, 5, 0.4)) > 0.9
    rgb[speck] = hexa("#3a2616")
    return finish(rgb, mask, a)


def soot(stage):
    field = block(201, 3, 3, 1.6) * 0.65 + block(202, 5, 5, 0.8) * 0.12 + macro(204) * 0.23
    tone = block(203, 4, 4, 1.0)
    level = rank(field)
    mask = level >= 1.0 - COVERAGE[stage]
    cols = ("#0c0c0e", "#141416", "#1c1c1f", "#26262a", "#323238")
    depth = np.clip((level - (1.0 - COVERAGE[stage])) / COVERAGE[stage], 0, 1)
    t = np.clip(0.8 - depth * 0.7 + (tone - 0.5) * 0.25, 0, 1)
    rgb = palette_pick(cols, t)
    a = ALPHA[stage] * (0.4 + 0.6 * np.sqrt(depth))
    return finish(rgb, mask, np.clip(a, 0, 1))


def moss(stage):
    field = block(301, 3, 3, 1.6) * 0.5 + block(302, 8, 8, 0.4) * 0.28 + macro(304) * 0.22
    tone = block(303, 7, 7, 0.5)
    level = rank(field)
    mask = level >= 1.0 - COVERAGE[stage]
    cols = ("#2a4318", "#365a1f", "#467027", "#5a8530", "#7a9c3e")
    depth = np.clip((level - (1.0 - COVERAGE[stage])) / COVERAGE[stage], 0, 1)
    t = np.clip(0.25 + depth * 0.35 + (tone - 0.5) * 0.7, 0, 1)
    rgb = palette_pick(cols, t)
    up, left, down, right = neighbours(mask)
    rgb[mask & ~up] = hexa("#8aa64a")
    rgb[mask & ~down] = hexa("#22381a")
    tips = mask & (rank(tone) > 0.9)
    rgb[tips] = hexa("#a3b552")
    return finish(rgb, mask, np.full((T, T), min(1.0, ALPHA[stage] + 0.04)))


def algae(stage):
    field = block(401, 6, 2, 1.2) * 0.55 + block(402, 8, 4, 0.5) * 0.25 + periodic(405, 4, 2, 1.0) * 0.2
    tone = block(403, 7, 3, 0.7)
    level = rank(field)
    mask = level >= 1.0 - COVERAGE[stage]
    cols = ("#1d5530", "#256638", "#33793d", "#468b3b", "#63a03c")
    depth = np.clip((level - (1.0 - COVERAGE[stage])) / COVERAGE[stage], 0, 1)
    t = np.clip(0.2 + depth * 0.5 + (tone - 0.5) * 0.5, 0, 1)
    rgb = palette_pick(cols, t)
    a = (ALPHA[stage] - 0.08) * (0.65 + 0.35 * depth)
    spots = mask & (rank(block(404, 8, 8, 0.2)) > 0.9)
    rgb[spots] = hexa("#123a1f")
    return finish(rgb, mask, np.clip(a, 0, 1))


LIME_COUNT = (2, 4, 6, 8)


def lime_rings():
    rng = np.random.default_rng(503)
    count = LIME_COUNT[-1] * TILE * TILE
    xy = rng.uniform(0, T, (count, 2))
    r = rng.uniform(1.5, 3.1, count)
    return [(xy[i, 0], xy[i, 1], r[i]) for i in range(count)]


LIME_RINGS = lime_rings()


def lime(stage):
    yy, xx = np.mgrid[0:T, 0:T]
    rims = np.zeros((T, T), dtype=bool)
    inside = np.zeros((T, T), dtype=bool)
    for cx, cy, r in LIME_RINGS[:LIME_COUNT[stage] * TILE * TILE]:
        x0, x1 = int(np.floor(cx - r - 1)), int(np.ceil(cx + r + 1))
        y0, y1 = int(np.floor(cy - r - 1)), int(np.ceil(cy + r + 1))
        xs = np.arange(x0, x1 + 1)
        ys = np.arange(y0, y1 + 1)
        gx, gy = np.meshgrid(xs, ys)
        d = np.hypot(gx + 0.5 - cx, gy + 0.5 - cy)
        rim = (d > r - 0.85) & (d <= r + 0.15)
        ins = d <= r - 0.85
        rims[gy[rim] % T, gx[rim] % T] = True
        inside[gy[ins] % T, gx[ins] % T] = True
    tone = block(502, 7, 7, 0.4)
    crust = rank(block(501, 3, 3, 1.5) * 0.7 + macro(504) * 0.3) >= 1.0 - (0.0, 0.0, 0.12, 0.35)[stage]
    haze = inside & (stage >= 2)
    mask = rims | haze | crust
    cols = ("#c4c0b2", "#d6d3c8", "#e6e4dc", "#f3f2ec")
    rgb = palette_pick(cols, np.clip(0.45 + (tone - 0.5) * 0.7, 0, 1))
    rgb[rims] = palette_pick(cols, np.clip(0.75 + (tone - 0.5) * 0.4, 0, 1))[rims]
    a = np.where(rims, ALPHA[stage] + 0.03, np.where(crust, ALPHA[stage] * 0.8, 0.32 + 0.06 * stage))
    return finish(rgb, mask, np.clip(a, 0, 1))


def rust_streaks():
    rng = np.random.default_rng(601)
    streak = np.zeros((T, T))
    for x in range(T):
        for _ in range(rng.poisson(TILE * 1.1)):
            head = rng.integers(0, T)
            length = rng.uniform(5, 26)
            strength = 0.6 + 0.4 * rng.random()
            run = np.arange(int(np.ceil(length)))
            value = np.clip(1.0 - run / length, 0, 1) * strength
            rows = (head + run) % T
            streak[rows, x] = np.maximum(streak[rows, x], value)
    return streak


RUST_STREAKS = rust_streaks()


def rust(stage):
    blot = block(602, 3, 3, 1.4) * 0.7 + macro(604) * 0.3
    field = 0.72 * RUST_STREAKS + 0.28 * blot
    tone = block(603, 6, 6, 0.6)
    level = rank(field)
    mask = level >= 1.0 - COVERAGE[stage]
    cols = ("#5f2a12", "#7a3818", "#94461d", "#ad5824", "#c2702f")
    depth = np.clip((level - (1.0 - COVERAGE[stage])) / COVERAGE[stage], 0, 1)
    t = np.clip(0.2 + depth * 0.55 + (tone - 0.5) * 0.45, 0, 1)
    rgb = palette_pick(cols, t)
    heads = mask & ~np.roll(mask, 1, axis=0)
    rgb[heads] = hexa("#c97a38")
    a = ALPHA[stage] * (0.7 + 0.3 * depth)
    return finish(rgb, mask, np.clip(a, 0, 1))


def finish(rgb, mask, alpha):
    img = np.zeros((T, T, 4))
    img[..., :3] = rgb
    a = np.broadcast_to(alpha, (T, T))
    img[..., 3] = np.where(mask, a * 255, 0)
    return np.clip(np.round(img), 0, 255).astype(np.uint8)


BUILDERS = {"dirt": dirt, "soot": soot, "moss": moss, "algae": algae, "lime": lime, "rust": rust}


def foam():
    rng = np.random.default_rng(701)
    img = np.zeros((T, T, 4))
    base = block(702, 3, 3, 1.0) * 0.6 + macro(704) * 0.4
    level = rank(base)
    img[..., :3] = wd.c("#f4f7fa")
    img[..., 3] = 150 + 70 * level
    for _ in range(5 * TILE * TILE):
        cx, cy = rng.uniform(0, T, 2)
        r = rng.uniform(1.6, 3.0)
        x0, x1 = int(np.floor(cx - r - 1)), int(np.ceil(cx + r + 1))
        y0, y1 = int(np.floor(cy - r - 1)), int(np.ceil(cy + r + 1))
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
        d = np.hypot(gx - cx + 0.5, gy - cy + 0.5)
        ring = (d > r - 0.7) & (d <= r)
        inner = d <= r - 0.7
        ry, rx = gy[ring] % T, gx[ring] % T
        iy, ix = gy[inner] % T, gx[inner] % T
        img[ry, rx, :3] = wd.c("#c9d6e2")
        img[ry, rx, 3] = 235
        img[iy, ix, :3] = wd.c("#ffffff")
        img[iy, ix, 3] = np.minimum(img[iy, ix, 3], 170)
        hx, hy = int(np.floor(cx - r * 0.4)) % T, int(np.floor(cy - r * 0.4)) % T
        img[hy, hx, :3] = wd.c("#ffffff")
        img[hy, hx, 3] = 255
    holes = rank(block(703, 3, 3, 0.8)) > 0.95
    img[holes, 3] = 40
    return np.clip(img, 0, 255).astype(np.uint8)


def hose():
    w, h = 16, 32
    img = np.zeros((h, w, 4))
    base = wd.c("#1f2023")
    img[..., :3] = base
    img[..., 3] = 255
    rng = np.random.default_rng(801)
    img[..., :3] *= (1 + rng.normal(0, 0.05, (h, w)))[..., None]
    for y in range(0, h, 4):
        img[y, :, :3] = wd.c("#2c2d31")
    img[:, 2:4, :3] = wd.c(wd.AMBER)
    for y in range(0, h, 4):
        img[y, 2:4, :3] = wd.c(wd.AMBER_DARK)
    img[:, 10:11, :3] = wd.c("#34363b")
    return np.clip(img, 0, 255).astype(np.uint8)


def drop(size, cx, cy, r, color, alpha, img):
    yy, xx = np.mgrid[0:size, 0:size]
    d = np.hypot(xx + 0.5 - cx, yy + 0.5 - cy)
    m = d <= r
    img[m, :3] = wd.c(color)
    img[m, 3] = np.maximum(img[m, 3], alpha)
    return m


def spray_frames():
    out = []
    rng = np.random.default_rng(901)
    pts = rng.uniform(1.5, 6.5, (6, 2))
    for f in range(4):
        img = np.zeros((8, 8, 4))
        spread = 1.0 + 0.35 * f
        for i, (x, y) in enumerate(pts[: 6 - f]):
            px = 4 + (x - 4) * spread
            py = 4 + (y - 4) * spread
            if 0 <= px < 8 and 0 <= py < 8:
                img[int(py), int(px), :3] = wd.c("#e6f3ff" if i % 2 else "#bfe0ff")
                img[int(py), int(px), 3] = 230 - 40 * f
        if f == 0:
            img[3:5, 3:5, :3] = wd.c("#d4ecff")
            img[3:5, 3:5, 3] = 200
        out.append(np.clip(img, 0, 255).astype(np.uint8))
    return out


def splash_frames():
    out = []
    for f in range(4):
        img = np.zeros((8, 8, 4))
        if f == 0:
            drop(8, 4, 4, 2.2, "#cfe8ff", 220, img)
            img[3, 3, :3] = wd.c("#ffffff")
        else:
            r = 1.4 + 1.1 * f
            for k in range(6):
                ang = k * np.pi / 3 + 0.3 * f
                x = 4 + r * np.cos(ang)
                y = 4 + r * np.sin(ang) * 0.8
                if 0 <= x < 8 and 0 <= y < 8:
                    img[int(y), int(x), :3] = wd.c("#cfe8ff" if k % 2 else "#a8d2f5")
                    img[int(y), int(x), 3] = 240 - 45 * f
            if f == 1:
                img[4, 3:5, :3] = wd.c("#e6f3ff")
                img[4, 3:5, 3] = 200
        out.append(np.clip(img, 0, 255).astype(np.uint8))
    return out


def drip_frames():
    hang = np.zeros((8, 8, 4))
    hang[0:2, 3:5, :3] = wd.c("#e8e8e8")
    hang[0:2, 3:5, 3] = 220
    drop(8, 4, 3.6, 1.6, "#f0f0f0", 230, hang)
    hang[3, 3, :3] = wd.c("#ffffff")
    fall = np.zeros((8, 8, 4))
    fall[1:3, 4, :3] = wd.c("#e0e0e0")
    fall[1:3, 4, 3] = 150
    drop(8, 4, 4.6, 1.5, "#f0f0f0", 230, fall)
    fall[4, 3, :3] = wd.c("#ffffff")
    land = np.zeros((8, 8, 4))
    land[6:8, 1:7, :3] = wd.c("#e8e8e8")
    land[6:8, 1:7, 3] = 210
    land[5, 2:6, :3] = wd.c("#f6f6f6")
    land[5, 2:6, 3] = 190
    land[4, 1, :3] = wd.c("#f0f0f0")
    land[4, 1, 3] = 160
    land[4, 6, :3] = wd.c("#f0f0f0")
    land[4, 6, 3] = 160
    return [np.clip(x, 0, 255).astype(np.uint8) for x in (hang, fall, land)]


def particle(name, frames):
    ids = []
    for i, img in enumerate(frames):
        kit.save_png(wd.ASSETS / "textures/particle" / f"{name}_{i}.png", img)
        ids.append(f"washdown:{name}_{i}")
    kit.dump_json(wd.ASSETS / "particles" / f"{name}.json", {"textures": ids})


def generate():
    for kind in KINDS:
        for stage in range(4):
            kit.save_png(wd.ASSETS / "textures/dirt" / f"{kind}_{stage}.png", BUILDERS[kind](stage))
    kit.save_png(wd.ASSETS / "textures/dirt/foam.png", foam())
    kit.save_png(wd.ASSETS / "textures/entity/hose.png", hose())
    particle("spray", spray_frames())
    particle("splash", splash_frames())
    particle("drip", drip_frames())


if __name__ == "__main__":
    generate()
