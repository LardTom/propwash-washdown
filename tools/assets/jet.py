import json
from pathlib import Path

import numpy as np
from PIL import Image

W = 16
H = 64
SEED = 71
OUT = Path(__file__).resolve().parents[2] / "common/src/main/resources/assets/washdown/textures/entity/jet.png"


def periodic(rng, length, harmonics):
    t = np.arange(length) / length
    out = np.zeros(length)
    for k in range(1, harmonics + 1):
        out += rng.normal() / k * np.sin(2 * np.pi * (k * t + rng.random()))
    span = out.max() - out.min()
    return (out - out.min()) / span if span > 0 else out


def render():
    rng = np.random.default_rng(SEED)
    u = (np.arange(W) + 0.5) / W
    edge = np.clip(1.0 - np.abs(u - 0.5) * 2.0, 0.0, 1.0)
    profile = edge ** 0.8 * (0.55 + 0.45 * edge ** 3)
    img = np.zeros((H, W, 4))
    for x in range(W):
        streak = periodic(rng, H, 6)
        core = 1.0 - abs(u[x] - 0.5) * 2.0
        bright = 0.78 + 0.22 * streak * (0.4 + 0.6 * core)
        alpha = profile[x] * (0.72 + 0.28 * periodic(rng, H, 4))
        img[:, x, 0] = bright
        img[:, x, 1] = bright
        img[:, x, 2] = np.minimum(1.0, bright + 0.04)
        img[:, x, 3] = alpha
    return Image.fromarray(np.round(np.clip(img, 0.0, 1.0) * 255).astype(np.uint8), "RGBA")


def generate():
    OUT.parent.mkdir(parents=True, exist_ok=True)
    render().save(OUT, format="PNG", optimize=True)
    OUT.with_name(OUT.name + ".mcmeta").write_text(json.dumps({"texture": {"blur": True}}, indent=2) + "\n")


if __name__ == "__main__":
    generate()
    print(OUT)
