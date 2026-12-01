import base64
import io
import json
import math
import uuid

import numpy as np
from PIL import Image

import paint

ANCHOR_V = np.array([8.0, 0.0, 8.0])
DIRS = ("north", "south", "east", "west", "up", "down")
NAMESPACE = "washdown"


def rot_matrix_xyz(x, y, z):
    rx, ry, rz = (math.radians(a) for a in (x, y, z))
    cx, sx = math.cos(rx), math.sin(rx)
    cy, sy = math.cos(ry), math.sin(ry)
    cz, sz = math.cos(rz), math.sin(rz)
    mx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    my = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    mz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
    return mx, my, mz


def element_matrix(x, y, z):
    mx, my, mz = rot_matrix_xyz(x, y, z)
    return mz @ my @ mx


def display_matrix(x, y, z):
    mx, my, mz = rot_matrix_xyz(x, y, z)
    return mx @ my @ mz


class FaceSpec:
    def __init__(self, material, decal=None, key=None, uv_rotation=0):
        self.material = material
        self.decal = decal
        self.key = key
        self.uv_rotation = uv_rotation
        self.uv = None
        self.texture = "0"
        self.tint = None


class Element:
    def __init__(self, name, frm, to, faces, rotation=None):
        self.name = name
        self.frm = frm
        self.to = to
        self.faces = faces
        self.rotation = rotation

    def corners(self):
        (x0, y0, z0), (x1, y1, z1) = self.frm, self.to
        pts = np.array([[x, y, z] for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)], dtype=float)
        if self.rotation:
            origin, rx, ry, rz = self.rotation
            m = element_matrix(rx, ry, rz)
            pts = (pts - np.array(origin)) @ m.T + np.array(origin)
        return pts


def face_size(frm, to, direction):
    dx, dy, dz = (abs(to[i] - frm[i]) for i in range(3))
    if direction in ("north", "south"):
        return dx, dy
    if direction in ("east", "west"):
        return dz, dy
    return dx, dz


def side_of(direction):
    return "top" if direction == "up" else "bottom" if direction == "down" else "side"


class Model:
    def __init__(self, key, folder="item", sub=None, tex=64, unit_mm=62.5, density=1.0, anchor=(8.0, 0.0, 8.0),
                 translucent=False, seed=1):
        self.key = key
        self.folder = folder
        self.sub = sub
        self.tex = tex
        self.unit_mm = unit_mm
        self.density = density
        self.anchor = np.array(anchor, dtype=float)
        self.translucent = translucent
        self.seed = seed
        self.elements = []
        self.image = None
        self.extra_textures = {}
        self.override_id = None

    @property
    def model_id(self):
        if self.override_id:
            return self.override_id
        return f"{NAMESPACE}:{self.folder}/{self.key}"

    @property
    def texture_id(self):
        path = f"{self.folder}/{self.sub}/{self.key}" if self.sub else f"{self.folder}/{self.key}"
        return f"{NAMESPACE}:{path}"

    def pos3(self, values):
        return [round(float(self.anchor[i] + values[i] / self.unit_mm), 4) for i in range(3)]

    def box(self, x0, y0, z0, x1, y1, z1, material, name="", skip=(), only=None, faces=None, decals=None,
            rot=None, origin=None, keys=None, uv_rot=None):
        lo = [min(x0, x1), min(y0, y1), min(z0, z1)]
        hi = [max(x0, x1), max(y0, y1), max(z0, z1)]
        floor = 0.05 * self.unit_mm
        for i in range(3):
            if hi[i] - lo[i] < floor:
                hi[i] = lo[i] + floor
        frm = self.pos3(lo)
        to = self.pos3(hi)
        specs = {}
        for d in (only if only is not None else DIRS):
            if d in skip:
                continue
            mat = faces.get(d, material) if faces else material
            if mat is None:
                continue
            specs[d] = FaceSpec(mat, decals.get(d) if decals else None, keys.get(d) if keys else None,
                                (uv_rot or {}).get(d, 0))
        rotation = None
        if rot is not None and any(abs(a) > 1e-6 for a in rot):
            o = origin if origin is not None else ((lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2)
            rotation = (self.pos3(o), rot[0], rot[1], rot[2])
        el = Element(name, frm, to, specs, rotation)
        self.elements.append(el)
        return el

    def cbox(self, cx, y0, cz, w, h, d, material, **kw):
        return self.box(cx - w / 2, y0, cz - d / 2, cx + w / 2, y0 + h, cz + d / 2, material, **kw)

    def octa_y(self, cx, cz, y0, y1, d, material, name="octa", faces=None, phase=0.0, k=0.62, **kw):
        a = d * k
        o = (cx, (y0 + y1) / 2, cz)
        r0 = (0, phase, 0) if phase else None
        e = 0.02 * self.unit_mm
        self.box(cx - d / 2, y0, cz - a / 2, cx + d / 2, y1, cz + a / 2, material, name=name, faces=faces, rot=r0,
                 origin=o, **kw)
        self.box(cx - a / 2, y0 + e, cz - d / 2, cx + a / 2, y1 - e, cz + d / 2, material, name=name, faces=faces,
                 rot=r0, origin=o, **kw)

    def octa_x(self, cx, cy, cz, length, d, material, name="octa", faces=None, k=0.62, **kw):
        a = d * k
        x0, x1 = cx - length / 2, cx + length / 2
        e = 0.02 * self.unit_mm
        self.box(x0, cy - d / 2, cz - a / 2, x1, cy + d / 2, cz + a / 2, material, name=name, faces=faces, **kw)
        self.box(x0 + e, cy - a / 2, cz - d / 2, x1 - e, cy + a / 2, cz + d / 2, material, name=name, faces=faces, **kw)

    def octa_z(self, cx, cy, cz, length, d, material, name="octa", faces=None, k=0.62, **kw):
        a = d * k
        z0, z1 = cz - length / 2, cz + length / 2
        e = 0.02 * self.unit_mm
        self.box(cx - d / 2, cy - a / 2, z0, cx + d / 2, cy + a / 2, z1, material, name=name, faces=faces, **kw)
        self.box(cx - a / 2, cy - d / 2, z0 + e, cx + a / 2, cy + d / 2, z1 - e, material, name=name, faces=faces, **kw)

    def round_x(self, cx, cy, cz, length, d, material, name="round", faces=None, **kw):
        x0, x1 = cx - length / 2, cx + length / 2
        for i, (a, b) in enumerate(((d * 0.8, d * 0.8), (d, d * 0.5), (d * 0.5, d))):
            e = 0.02 * i * self.unit_mm
            self.box(x0 + e, cy - a / 2, cz - b / 2, x1 - e, cy + a / 2, cz + b / 2, material, name=name, faces=faces,
                     **kw)

    def round_z(self, cx, cy, cz, length, d, material, name="round", faces=None, **kw):
        z0, z1 = cz - length / 2, cz + length / 2
        for i, (a, b) in enumerate(((d * 0.8, d * 0.8), (d, d * 0.5), (d * 0.5, d))):
            e = 0.02 * i * self.unit_mm
            self.box(cx - a / 2, cy - b / 2, z0 + e, cx + a / 2, cy + b / 2, z1 - e, material, name=name, faces=faces,
                     **kw)

    def pack(self):
        entries = {}
        self._face_keys = []
        for el in self.elements:
            for d, fs in el.faces.items():
                w, h = face_size(el.frm, el.to, d)
                uw, uh = w * self.density, h * self.density
                if fs.uv_rotation in (90, 270):
                    uw, uh = uh, uw
                tw, th = max(1, int(math.ceil(uw - 0.03))), max(1, int(math.ceil(uh - 0.03)))
                mat = fs.material if isinstance(fs.material, str) else fs.material.__name__
                dec = fs.decal.__name__ if callable(fs.decal) else fs.decal
                key = (mat, side_of(d), tw, th, dec, fs.key)
                entries.setdefault(key, (tw, th))
                self._face_keys.append((el, d, key, min(uw, tw), min(uh, th)))
        size = 16
        placed = shelf_pack(entries, size, size)
        while placed is None and size < self.tex:
            size *= 2
            placed = shelf_pack(entries, size, size)
        if placed is None:
            raise RuntimeError(f"Textur zu klein für {self.key} ({size})")
        img = np.zeros((size, size, 4), dtype=np.uint8)
        rng = np.random.default_rng(self.seed)
        mm_px = self.unit_mm / self.density
        for key, (x, y, w, h) in sorted(placed.items(), key=lambda kv: str(kv[0])):
            material, side = key[0], key[1]
            region = np.zeros((h, w, 4), dtype=np.float64)
            ctx = paint.Ctx(w, h, side, rng, mm_per_px=mm_px)
            painter = paint.MATERIALS[material] if isinstance(material, str) else material
            painter(region, ctx)
            img[y:y + h, x:x + w] = np.clip(region, 0, 255).astype(np.uint8)
        done = set()
        for el, d, key, uw, uh in self._face_keys:
            x, y, w, h = placed[key]
            fs = el.faces[d]
            if fs.decal is not None and key not in done:
                region = img[y:y + h, x:x + w].astype(np.float64)
                fs.decal(region, paint.Ctx(w, h, side_of(d), rng, mm_per_px=mm_px))
                img[y:y + h, x:x + w] = np.clip(region, 0, 255).astype(np.uint8)
                done.add(key)
            fs.uv = [x * 16.0 / size, y * 16.0 / size, (x + uw) * 16.0 / size, (y + uh) * 16.0 / size]
        self.image = img

    def bounds(self):
        pts = np.concatenate([el.corners() for el in self.elements])
        return pts.min(axis=0), pts.max(axis=0)

    def texture_map(self):
        if self.extra_textures:
            return self.extra_textures
        return {"0": (self.texture_id, self.image)}

    def to_json(self, display=None, gui_light="side"):
        tex = {k: v[0] for k, v in self.texture_map().items()}
        textures = {}
        for k, v in tex.items():
            textures[k] = {"sprite": v, "force_translucent": True} if self.translucent and k == "0" else v
        textures["particle"] = tex["0"]
        elements = []
        for el in self.elements:
            e = {"name": el.name or "part", "from": r4(el.frm), "to": r4(el.to)}
            if el.rotation:
                origin, rx, ry, rz = el.rotation
                nz = [(ax, a) for ax, a in (("x", rx), ("y", ry), ("z", rz)) if abs(a) > 1e-6]
                if len(nz) == 1:
                    e["rotation"] = {"angle": round(nz[0][1], 4), "axis": nz[0][0], "origin": r4(origin)}
                else:
                    e["rotation"] = {"x": round(rx, 4), "y": round(ry, 4), "z": round(rz, 4), "origin": r4(origin)}
            faces = {}
            for d in DIRS:
                if d in el.faces:
                    fs = el.faces[d]
                    f = {"uv": r4(fs.uv), "texture": "#" + fs.texture}
                    if fs.uv_rotation:
                        f["rotation"] = fs.uv_rotation
                    if fs.tint is not None:
                        f["tintindex"] = fs.tint
                    faces[d] = f
            e["faces"] = faces
            elements.append(e)
        first = self.texture_map()["0"][1]
        out = {
            "credit": "Propwash: Washdown - generated by tools/assets",
            "texture_size": [int(first.shape[1]), int(first.shape[0])],
            "textures": textures,
            "elements": elements,
            "gui_light": gui_light,
        }
        if display:
            out["display"] = display
        return out

    def to_bbmodel(self, display=None, name=None):
        tex_map = self.texture_map()
        keys = sorted(tex_map.keys(), key=lambda k: int(k))
        index = {k: i for i, k in enumerate(keys)}
        textures = []
        for k in keys:
            sprite, img = tex_map[k]
            png = io.BytesIO()
            Image.fromarray(img, "RGBA").save(png, format="PNG")
            ns, path = sprite.split(":", 1)
            folder, file = path.rsplit("/", 1)
            textures.append({
                "path": "", "name": file + ".png", "folder": folder, "namespace": ns, "id": k,
                "width": img.shape[1], "height": img.shape[0], "uv_width": img.shape[1], "uv_height": img.shape[0],
                "particle": k == "0", "render_mode": "default", "visible": True, "internal": True, "saved": True,
                "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, sprite)),
                "source": "data:image/png;base64," + base64.b64encode(png.getvalue()).decode("ascii"),
            })
        elements = []
        outliner = []
        for i, el in enumerate(self.elements):
            eid = str(uuid.uuid5(uuid.NAMESPACE_URL, f"{self.model_id}#{i}"))
            origin = el.rotation[0] if el.rotation else [(el.frm[k] + el.to[k]) / 2 for k in range(3)]
            rotation = [el.rotation[1], el.rotation[2], el.rotation[3]] if el.rotation else [0, 0, 0]
            faces = {}
            for d in DIRS:
                if d in el.faces:
                    fs = el.faces[d]
                    _, img = tex_map[fs.texture]
                    su, sv = img.shape[1] / 16.0, img.shape[0] / 16.0
                    uv = [fs.uv[0] * su, fs.uv[1] * sv, fs.uv[2] * su, fs.uv[3] * sv]
                    faces[d] = {"uv": r4(uv), "texture": index[fs.texture], "rotation": fs.uv_rotation}
                else:
                    faces[d] = {"uv": [0, 0, 0, 0], "texture": None}
            elements.append({
                "name": el.name or "part", "box_uv": False, "rescale": False, "locked": False,
                "render_order": "default", "allow_mirror_modeling": True,
                "from": r4(el.frm), "to": r4(el.to), "autouv": 0, "color": i % 8,
                "origin": r4(origin), "rotation": r4(rotation), "faces": faces, "type": "cube", "uuid": eid,
            })
            outliner.append(eid)
        first = tex_map[keys[0]][1]
        return {
            "meta": {"format_version": "4.10", "model_format": "java_block", "box_uv": False},
            "name": name or self.key,
            "parent": "",
            "ambientocclusion": True,
            "front_gui_light": False,
            "visible_box": [1, 1, 0],
            "variable_placeholders": "",
            "variable_placeholder_buttons": [],
            "unhandled_root_fields": {},
            "resolution": {"width": first.shape[1], "height": first.shape[0]},
            "elements": elements,
            "outliner": outliner,
            "textures": textures,
            "display": display or {},
        }


def r4(values):
    out = []
    for v in values:
        rv = round(float(v), 4)
        if rv == int(rv):
            rv = int(rv)
        out.append(rv)
    return out


def shelf_pack(entries, width, height):
    items = sorted(entries.items(), key=lambda kv: (-kv[1][1] * kv[1][0], -kv[1][1], -kv[1][0], str(kv[0])))
    sky = np.zeros(width, dtype=int)
    placed = {}
    for key, (w, h) in items:
        if w > width or h > height:
            return None
        best = None
        for x in range(0, width - w + 1):
            y = int(sky[x:x + w].max())
            if y + h > height:
                continue
            score = (y + h, x)
            if best is None or score < best[0]:
                best = (score, x, y)
        if best is None:
            return None
        _, x, y = best
        sky[x:x + w] = y + h
        placed[key] = (x, y, w, h)
    return placed


def rotated_extent(pts, rotation):
    m = display_matrix(*rotation)
    p = pts @ m.T
    ext = p.max(axis=0) - p.min(axis=0)
    return float(ext[0]), float(ext[1]), float(ext[2])


def euler_zyx(m):
    y = math.degrees(math.asin(max(-1.0, min(1.0, -m[2, 0]))))
    if abs(m[2, 0]) < 0.999999:
        x = math.degrees(math.atan2(m[2, 1], m[2, 2]))
        z = math.degrees(math.atan2(m[1, 0], m[0, 0]))
    else:
        x = math.degrees(math.atan2(-m[1, 2], m[1, 1]))
        z = 0.0
    return x, y, z


def rotation_json(rot, origin):
    x, y, z = euler_zyx(rot)
    if not np.allclose(element_matrix(x, y, z), rot, atol=1e-6):
        raise RuntimeError("Drehung nicht darstellbar")
    nz = [(ax, a) for ax, a in (("x", x), ("y", y), ("z", z)) if abs(a) > 1e-6]
    if len(nz) == 1:
        return {"angle": round(nz[0][1], 4), "axis": nz[0][0], "origin": r4(origin)}
    return {"x": round(x, 4), "y": round(y, 4), "z": round(z, 4), "origin": r4(origin)}


def place_elements(data, texture, yaw, at_units, scale, anchor):
    out = []
    r_turn = element_matrix(0, yaw, 0)
    for el in data["elements"]:
        frm, to = np.array(el["from"], dtype=float), np.array(el["to"], dtype=float)
        rot = el.get("rotation")
        if rot:
            ang = {"x": (rot["angle"], 0, 0), "y": (0, rot["angle"], 0), "z": (0, 0, rot["angle"])}[rot["axis"]] \
                if "axis" in rot else (rot.get("x", 0), rot.get("y", 0), rot.get("z", 0))
            r_el = element_matrix(*ang)
            origin = np.array(rot["origin"], dtype=float)
        else:
            r_el = np.eye(3)
            origin = (frm + to) / 2
        moved = at_units + r_turn @ (origin - anchor)
        total = r_turn @ r_el
        new_origin = anchor + scale * (moved - anchor)
        e = {"name": el.get("name", "part"), "from": r4(new_origin + scale * (frm - origin)),
             "to": r4(new_origin + scale * (to - origin))}
        if not np.allclose(total, np.eye(3), atol=1e-9):
            e["rotation"] = rotation_json(total, new_origin)
        e["faces"] = {d: dict(f, texture=texture) for d, f in el["faces"].items()}
        out.append(e)
    return out


def dump_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")


def save_png(path, img):
    path.parent.mkdir(parents=True, exist_ok=True)
    Image.fromarray(img, "RGBA").save(path, format="PNG", optimize=True)
