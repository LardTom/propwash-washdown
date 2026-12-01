import json
import math
from pathlib import Path

import numpy as np
from PIL import Image

import kit

REPO = Path(__file__).resolve().parents[3]
HOME = Path.home()
ROOTS = {
    "washdown": REPO / "common/src/main/resources",
    "heavylift": HOME / "Documents/propwash-heavylift-wt/dev/common/src/main/resources",
    "propwash": HOME / "Documents/propwash-public/common/src/main/resources",
}

_texture_cache = {}


def resource(ns, kind, path, ext):
    return ROOTS.get(ns, ROOTS["washdown"]) / f"assets/{ns}/{kind}/{path}.{ext}"


def texture(sprite_id, frame=0):
    if isinstance(sprite_id, dict):
        sprite_id = sprite_id["sprite"]
    if ":" not in sprite_id:
        sprite_id = "minecraft:" + sprite_id
    ns, path = sprite_id.split(":", 1)
    file = resource(ns, "textures", path, "png")
    key = (file, frame)
    if key not in _texture_cache:
        img = np.asarray(Image.open(file).convert("RGBA"), dtype=np.float64)
        meta = Path(str(file) + ".mcmeta")
        if meta.exists():
            side = min(img.shape[0], img.shape[1])
            count = max(1, img.shape[0] // side)
            index = frame % count
            img = img[index * side:(index + 1) * side]
        _texture_cache[key] = img
    return _texture_cache[key]


def clear_cache():
    _texture_cache.clear()


def model_file(model_id):
    ns, path = model_id.split(":", 1)
    return resource(ns, "models", path, "json")


def resolve(textures, ref, depth=0):
    value = textures.get(ref)
    if isinstance(value, str) and value.startswith("#") and depth < 8:
        return resolve(textures, value[1:], depth + 1)
    return value


def load_model(model_id):
    data = json.loads(model_file(model_id).read_text())
    textures = dict(data.get("textures", {}))
    parent = data.get("parent")
    while parent and "elements" not in data:
        pid = parent if ":" in parent else "minecraft:" + parent
        if not model_file(pid).exists():
            break
        pdata = json.loads(model_file(pid).read_text())
        for k, v in pdata.get("textures", {}).items():
            textures.setdefault(k, v)
        if "elements" in pdata:
            data = dict(data, elements=pdata["elements"])
        parent = pdata.get("parent")
    translucent = any(isinstance(v, dict) and v.get("force_translucent") for v in textures.values())
    quads = []
    for el in data.get("elements", []):
        f = np.array(el["from"], dtype=float)
        t = np.array(el["to"], dtype=float)
        rot = el.get("rotation")
        m = np.eye(3)
        origin = np.zeros(3)
        if rot:
            origin = np.array(rot["origin"], dtype=float)
            if "axis" in rot:
                ang = {"x": (rot["angle"], 0, 0), "y": (0, rot["angle"], 0), "z": (0, 0, rot["angle"])}[rot["axis"]]
            else:
                ang = (rot.get("x", 0), rot.get("y", 0), rot.get("z", 0))
            m = kit.element_matrix(*ang)
        for d, face in el["faces"].items():
            p0, u, v = face_frame(f, t, d)
            tex = texture(resolve(textures, face["texture"].lstrip("#")))
            corners = np.array([p0, p0 + u, p0 + v, p0 + u + v])
            corners = (corners - origin) @ m.T + origin
            uv = face.get("uv")
            if uv is None:
                uv = auto_uv(f, t, d)
            quads.append((corners, uv, tex, face.get("rotation", 0)))
    return quads, translucent, data.get("display", {})


def quads_from(model):
    if model.image is None:
        model.pack()
    data = model.to_json()
    img = model.image.astype(np.float64)
    quads = []
    for el in data["elements"]:
        f = np.array(el["from"], dtype=float)
        t = np.array(el["to"], dtype=float)
        rot = el.get("rotation")
        m = np.eye(3)
        origin = np.zeros(3)
        if rot:
            origin = np.array(rot["origin"], dtype=float)
            ang = {"x": (rot["angle"], 0, 0), "y": (0, rot["angle"], 0), "z": (0, 0, rot["angle"])}[rot["axis"]] \
                if "axis" in rot else (rot.get("x", 0), rot.get("y", 0), rot.get("z", 0))
            m = kit.element_matrix(*ang)
        for d, face in el["faces"].items():
            p0, u, v = face_frame(f, t, d)
            corners = np.array([p0, p0 + u, p0 + v, p0 + u + v])
            corners = (corners - origin) @ m.T + origin
            quads.append((corners, face["uv"], img, face.get("rotation", 0)))
    return quads


def auto_uv(f, t, d):
    x0, y0, z0 = f
    x1, y1, z1 = t
    if d in ("north", "south"):
        return [x0, 16 - y1, x1, 16 - y0]
    if d in ("east", "west"):
        return [z0, 16 - y1, z1, 16 - y0]
    return [x0, z0, x1, z1]


def face_frame(f, t, d):
    x0, y0, z0 = f
    x1, y1, z1 = t
    dx, dy, dz = t - f
    if d == "north":
        return np.array([x1, y1, z0]), np.array([-dx, 0, 0]), np.array([0, -dy, 0])
    if d == "south":
        return np.array([x0, y1, z1]), np.array([dx, 0, 0]), np.array([0, -dy, 0])
    if d == "west":
        return np.array([x0, y1, z0]), np.array([0, 0, dz]), np.array([0, -dy, 0])
    if d == "east":
        return np.array([x1, y1, z1]), np.array([0, 0, -dz]), np.array([0, -dy, 0])
    if d == "up":
        return np.array([x0, y1, z0]), np.array([dx, 0, 0]), np.array([0, 0, dz])
    return np.array([x0, y0, z1]), np.array([dx, 0, 0]), np.array([0, 0, -dz])


LIGHT0 = np.array([0.2, 1.0, -0.7]) / np.linalg.norm([0.2, 1.0, -0.7])
LIGHT1 = np.array([-0.2, 1.0, 0.7]) / np.linalg.norm([-0.2, 1.0, 0.7])


def rotate_uv(s, t, rotation):
    if rotation == 90:
        return t, 1 - s
    if rotation == 180:
        return 1 - s, 1 - t
    if rotation == 270:
        return 1 - t, s
    return s, t


class Canvas:
    def __init__(self, w, h, background=(0, 0, 0, 0)):
        self.w = w
        self.h = h
        self.color = np.zeros((h, w, 4), dtype=np.float64)
        self.color[..., :] = background
        self.depth = np.full((h, w), -1e9)
        self.translucent = []

    def draw(self, quads, transform, translucent=False):
        for corners, uv, tex, uv_rot in quads:
            pts = transform(corners)
            e1 = pts[1] - pts[0]
            e2 = pts[2] - pts[0]
            normal = np.cross(e1, e2)
            if normal[2] <= 1e-9:
                continue
            world = transform.world(corners)
            wn = np.cross(world[2] - world[0], world[1] - world[0])
            n_len = np.linalg.norm(wn)
            wn = wn / n_len if n_len > 0 else wn
            light = min(1.0, 0.45 + 0.55 * (max(0.0, wn @ LIGHT0) + max(0.0, wn @ LIGHT1)))
            if translucent:
                self.translucent.append((pts, uv, tex, light, uv_rot))
            else:
                self._raster(pts, uv, tex, light, False, uv_rot)

    def flush(self):
        self.translucent.sort(key=lambda q: q[0][:, 2].mean())
        for pts, uv, tex, light, uv_rot in self.translucent:
            self._raster(pts, uv, tex, light, True, uv_rot)
        self.translucent = []

    def _raster(self, pts, uv, tex, light, blend, uv_rot=0):
        xs = pts[:, 0]
        ys = pts[:, 1]
        x0 = max(0, int(math.floor(xs.min())))
        x1 = min(self.w - 1, int(math.ceil(xs.max())))
        y0 = max(0, int(math.floor(ys.min())))
        y1 = min(self.h - 1, int(math.ceil(ys.max())))
        if x1 < x0 or y1 < y0:
            return
        a = pts[1, :2] - pts[0, :2]
        b = pts[2, :2] - pts[0, :2]
        det = a[0] * b[1] - a[1] * b[0]
        if abs(det) < 1e-9:
            return
        yy, xx = np.mgrid[y0:y1 + 1, x0:x1 + 1]
        px_ = xx + 0.5 - pts[0, 0]
        py_ = yy + 0.5 - pts[0, 1]
        s = (px_ * b[1] - py_ * b[0]) / det
        t = (a[0] * py_ - a[1] * px_) / det
        inside = (s >= -1e-6) & (s <= 1 + 1e-6) & (t >= -1e-6) & (t <= 1 + 1e-6)
        if not inside.any():
            return
        z = pts[0, 2] + s * (pts[1, 2] - pts[0, 2]) + t * (pts[2, 2] - pts[0, 2])
        th, tw = tex.shape[:2]
        u0, v0, u1, v1 = uv
        sc, tc = rotate_uv(np.clip(s, 0, 1), np.clip(t, 0, 1), uv_rot)
        uu = (u0 + sc * (u1 - u0)) / 16.0 * tw
        vv = (v0 + tc * (v1 - v0)) / 16.0 * th
        umax = max(u0, u1) / 16.0 * tw - 1e-4
        vmax = max(v0, v1) / 16.0 * th - 1e-4
        ui = np.clip(np.floor(np.minimum(uu, umax)).astype(int), 0, tw - 1)
        vi = np.clip(np.floor(np.minimum(vv, vmax)).astype(int), 0, th - 1)
        texel = tex[vi, ui]
        region_depth = self.depth[yy, xx]
        mask = inside & (z > region_depth)
        if blend:
            mask &= texel[..., 3] > 1
        else:
            mask &= texel[..., 3] > 25
        if not mask.any():
            return
        col = texel[..., :3] * light
        if blend:
            alpha = texel[..., 3:4] / 255.0
            cur = self.color[yy, xx]
            out = cur.copy()
            out[..., :3] = cur[..., :3] * (1 - alpha) + col * alpha
            out[..., 3] = np.maximum(cur[..., 3], texel[..., 3])
            self.color[yy[mask], xx[mask]] = out[mask]
        else:
            self.color[yy[mask], xx[mask], :3] = col[mask]
            self.color[yy[mask], xx[mask], 3] = 255
            self.depth[yy[mask], xx[mask]] = z[mask]

    def image(self):
        return Image.fromarray(np.clip(self.color, 0, 255).astype(np.uint8), "RGBA")


class ViewTransform:
    def __init__(self, rotation, scale, center_px, placement=None, pivot=None, unit_mm=62.5, anchor=kit.ANCHOR_V):
        self.m = kit.display_matrix(*rotation)
        self.scale = scale
        self.center_px = np.array(center_px, dtype=float)
        self.placement = placement
        self.pivot = np.zeros(3) if pivot is None else np.asarray(pivot, dtype=float)
        self.unit_mm = unit_mm
        self.anchor = np.asarray(anchor, dtype=float)

    def world(self, corners_units):
        mm = (corners_units - self.anchor) * self.unit_mm
        if self.placement is not None:
            rot, offset = self.placement
            mm = mm @ rot.T + offset
        return mm

    def __call__(self, corners_units):
        mm = self.world(corners_units) - self.pivot
        v = mm @ self.m.T * self.scale
        out = np.empty_like(v)
        out[:, 0] = self.center_px[0] + v[:, 0]
        out[:, 1] = self.center_px[1] - v[:, 1]
        out[:, 2] = v[:, 2]
        return out


class GuiTransform:
    def __init__(self, display, pre_scale, px_size, center_px, ctx="gui"):
        d = display.get(ctx, {})
        self.rot = kit.display_matrix(*d.get("rotation", [0, 0, 0]))
        self.scale = np.array(d.get("scale", [1, 1, 1]), dtype=float)
        self.translation = np.array(d.get("translation", [0, 0, 0]), dtype=float) / 16.0
        self.pre = pre_scale
        self.px = px_size
        self.center_px = np.array(center_px, dtype=float)

    def world(self, corners_units):
        return self._block(corners_units)

    def _block(self, corners_units):
        p = corners_units / 16.0
        p = 0.5 + (p - 0.5) * self.pre
        p = p - 0.5
        p = p * self.scale
        p = p @ self.rot.T
        return p + self.translation

    def __call__(self, corners_units):
        b = self._block(corners_units) * 16.0 * self.px
        out = np.empty_like(b)
        out[:, 0] = self.center_px[0] + b[:, 0]
        out[:, 1] = self.center_px[1] - b[:, 1]
        out[:, 2] = b[:, 2]
        return out
