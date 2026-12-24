#!/usr/bin/env python3
"""Builds the Dungeon Crawl look: 3D item models, textures and sounds, and the resource pack zip.

    python3 tools/make_look.py path/to/minecraft-client.jar

Needs Python with numpy and Pillow, and ffmpeg for the sounds. The client jar is only read for the game's
own item definitions (crossbow.json and so on), which stay as the fallback for ordinary items.

Everything is drawn by this script; nothing is copied from anyone's art. It writes
  src/main/resources/assets/...              the look itself (players who have the mod get it from the jar)
  downloads/look/dungeon-crawl-look-N.zip    the same files as a resource pack, offered to everyone else
  src/main/resources/dungeoncrawl/look.json  where the pack is and its checksum, read by Look.java

Bump LOOK_VERSION whenever the look changes after a release: servers that run an older jar still point at
the older zip, so a released zip must never change or be deleted.
"""
import hashlib, json, math, pathlib, subprocess, sys, tempfile, wave, zipfile, zlib
import numpy as np
from PIL import Image

LOOK_VERSION = 1
BASE_URL = "https://raw.githubusercontent.com/aaron-securemed-services/Minecraft-dungeon-crawler/main/downloads/look/"

ROOT = pathlib.Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src/main/resources/assets"
OURS = ASSETS / "dungeoncrawl"
PX = 2          # texture pixels per model unit


# ------------------------------------------------------------------ materials

def rgb(h):
    return np.array([(h >> 16) & 255, (h >> 8) & 255, h & 255], float)


def noise(rng, w, h, cell=1):
    n = rng.random((h // cell + 2, w // cell + 2))
    return np.repeat(np.repeat(n, cell, 0), cell, 1)[:h, :w]


def paint(material, w, h, rng):
    """One face of a box as an h x w RGB array: a base pattern plus lit and shaded edges."""
    kind, color = material
    base = rgb(color)
    v = np.ones((h, w))
    if kind == "metal":
        v += (noise(rng, w, h, 2) - .5) * .16 + (noise(rng, w, h) - .5) * .10
        v[rng.random((h, w)) > .97] -= .18
    elif kind == "wood":
        long_x = w >= h
        grain = np.sin(np.arange(h if long_x else w) * 1.9 + rng.random() * 6) * .10
        v += (grain[:, None] if long_x else grain[None, :])
        v += (noise(rng, w, h) - .5) * .12
    elif kind == "cloth":
        yy, xx = np.mgrid[:h, :w]
        v += np.where((xx + yy) % 4 < 2, .08, -.08) + (noise(rng, w, h) - .5) * .08
    elif kind == "clay":
        v += (noise(rng, w, h, 3) - .5) * .20 + (noise(rng, w, h) - .5) * .06
    elif kind == "goo":
        v += (noise(rng, w, h, 2) - .5) * .30
        v[rng.random((h, w)) > .93] += .45
    elif kind == "scales":
        yy, xx = np.mgrid[:h, :w]
        v += np.where((xx + (yy // 2) * 2) % 4 == 0, -.22, .05) + np.where(yy % 2 == 0, .06, -.04)
    elif kind == "glow":
        yy, xx = np.mgrid[:h, :w]
        d = np.hypot((xx + .5) / w - .5, (yy + .5) / h - .5)
        v += .45 - d * .9
        out = np.clip(base * v[..., None], 0, 255)
        white = np.clip(.55 - d * 1.5, 0, 1)[..., None]
        return out * (1 - white) + 255 * white
    if min(w, h) >= 3:
        v[0, :] += .28
        v[:, 0] += .14
        v[-1, :] -= .26
        v[:, -1] -= .16
    if kind == "metal" and min(w, h) >= 8:   # rivets
        for y, x in ((2, 2), (2, w - 3), (h - 3, 2), (h - 3, w - 3)):
            v[y, x] += .35
            v[y + 1 if y < h // 2 else y, x] -= .1
    # Shadows lean cold and lights lean warm, which reads richer than plain darker and lighter.
    shift = (v - 1)[..., None] * np.array([14, 4, -16])
    return np.clip(base * v[..., None] + shift, 0, 255)


IRON, STEEL, BRASS = ("metal", 0x3E4250), ("metal", 0x9AA3B2), ("metal", 0xC8963E)
WOOD, DARKWOOD, LEATHER = ("wood", 0x7A4A2B), ("wood", 0x4A2E20), ("cloth", 0x6B4430)


# ------------------------------------------------------------------ models

class Model:
    """Boxes in Minecraft's model format, all painted onto one sheet."""

    def __init__(self, name, sheet=128):
        self.name, self.size = name, sheet      # each model has its own texture sheet, this many pixels square
        self.elements = []
        self.sheet = np.zeros((sheet, sheet, 4), np.uint8)
        self.x = self.y = self.row = 0
        self.rng = np.random.default_rng(zlib.crc32(name.split("_cooling")[0].encode()))
        self.textures = {"sheet": f"dungeoncrawl:item/{name}", "particle": f"dungeoncrawl:item/{name}"}

    def face(self, material, w, h):
        pw, ph = max(1, min(48, round(w * PX))), max(1, min(48, round(h * PX)))
        if self.x + pw + 2 > self.size:
            self.x, self.y, self.row = 0, self.y + self.row, 0
        if self.y + ph + 2 > self.size:
            raise SystemExit(f"{self.name}: the {self.size}px sheet is full")
        art = np.pad(paint(material, pw, ph, self.rng), ((1, 1), (1, 1), (0, 0)), mode="edge")
        self.sheet[self.y:self.y + ph + 2, self.x:self.x + pw + 2, :3] = art
        self.sheet[self.y:self.y + ph + 2, self.x:self.x + pw + 2, 3] = 255
        u, v = self.x + 1, self.y + 1
        self.x += pw + 2
        self.row = max(self.row, ph + 2)
        k = 16 / self.size
        return [u * k, v * k, (u + pw) * k, (v + ph) * k]

    def box(self, a, b, material, rot=None, origin=None, emit=None):
        """A box from corner a to corner b. rot is (x, y, z) degrees around origin (default: its middle)."""
        dx, dy, dz = (b[i] - a[i] for i in range(3))
        faces = {}
        sides = self.face(material, dz, dy), self.face(material, dx, dy), self.face(material, dx, dz)
        for name, uv in (("east", sides[0]), ("west", sides[0]), ("north", sides[1]), ("south", sides[1]),
                         ("up", sides[2]), ("down", sides[2])):
            faces[name] = {"uv": [round(c, 4) for c in uv], "texture": "#sheet"}
        self.add(a, b, faces, rot, origin, 15 if emit is None and material[0] == "glow" else emit or 0)

    def add(self, a, b, faces, rot=None, origin=None, emit=0):
        e = {"from": [round(c, 3) for c in a], "to": [round(c, 3) for c in b], "faces": faces}
        if rot:
            o = origin or [(a[i] + b[i]) / 2 for i in range(3)]
            turned = [i for i in range(3) if rot[i]]
            e["rotation"] = {"origin": [round(c, 3) for c in o]}
            if len(turned) == 1:
                e["rotation"].update(axis="xyz"[turned[0]], angle=rot[turned[0]])
            else:
                e["rotation"].update(x=rot[0], y=rot[1], z=rot[2])
        if emit:
            e["light_emission"] = emit
            e["shade"] = False
        self.elements.append(e)

    def hexagon(self, z0, z1, cx, cy, apothem, material):
        """A six-sided bar along z, made of three crossed boxes."""
        s = apothem * math.tan(math.pi / 6)
        for turn in (0, 60, -60):
            self.box((cx - s, cy - apothem, z0), (cx + s, cy + apothem, z1), material, (0, 0, turn) if turn else None)

    def save(self, display):
        used = self.y + self.row
        write_png(f"item/{self.name}", Image.fromarray(self.sheet))
        write_json(OURS / f"models/item/{self.name}.json",
                   {"gui_light": "side", "textures": self.textures, "elements": self.elements, "display": display})
        print(f"  {self.name}: {len(self.elements)} boxes, sheet {used}/{self.size}px")


def write_json(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(data, indent=1)
    if "elements" in data:      # one box to a line keeps the model files short
        boxes = data["elements"]
        text = json.dumps({**data, "elements": ["@"]}, indent=1).replace('"@"', ",\n  ".join(json.dumps(b) for b in boxes))
    path.write_text(text + "\n")


def write_png(name, image, animation=None):
    path = OURS / f"textures/{name}.png"
    path.parent.mkdir(parents=True, exist_ok=True)
    image.save(path)
    if animation:
        write_json(path.with_suffix(".png.mcmeta"), {"animation": animation})


def view(rotation, translation, scale):
    return {"rotation": list(rotation), "translation": list(translation), "scale": [scale] * 3}


def displays(gui, first, third, ground=.5, fixed=None):
    out = {"gui": view(*gui), "ground": view((0, 0, 0), (0, 3, 0), ground),
           "fixed": view(*(fixed or ((0, 90, 0), (0, 0, 0), .9)))}
    for hand in ("righthand", "lefthand"):
        out["firstperson_" + hand] = view(*first)
        out["thirdperson_" + hand] = view(*third)
    return out


# ------------------------------------------------------------------ magic weapons

def hexbore(cooling):
    m = Model("hexbore" + ("_cooling" if cooling else ""), 256)
    glow = ("metal", 0x4B3A6B) if cooling else ("glow", 0xA05CFF)
    cx, cy = 8, 8.4
    # Six barrels round a glowing core: seven bores for seven pellets.
    for i in range(6):
        a = math.radians(60 * i + 30)
        x, y = cx + 2.15 * math.cos(a), cy + 2.15 * math.sin(a)
        m.box((x - .85, y - .85, -11), (x + .85, y + .85, 4), IRON, (0, 0, 60 * i % 90) if 60 * i % 90 else None)
        m.box((x - .5, y - .5, -11.15), (x + .5, y + .5, -10.5), glow, (0, 0, 60 * i % 90) if 60 * i % 90 else None)
    m.box((cx - .8, cy - .8, -11.3), (cx + .8, cy + .8, 4), glow, (0, 0, 45))
    for z in (-9.6, -2.2, 3.2):
        m.hexagon(z, z + 1.1, cx, cy, 3.25, BRASS)
    # Body, with a rune slot down each side.
    m.box((5.6, 5.6, 4.2), (10.4, 11, 12.6), IRON)
    m.box((5.35, 7.3, 5.4), (10.65, 9.3, 11.4), BRASS)
    m.box((5.2, 7.9, 6), (10.8, 8.7, 8), glow)
    m.box((5.2, 7.9, 8.8), (10.8, 8.7, 10.8), glow)
    # The hex crystal on top, held by brass claws.
    m.box((6.9, 10.9, 6.2), (9.1, 13.1, 10.6), glow, (0, 0, 45))
    for z in (5.4, 10.4):
        m.box((6.2, 10.6, z), (9.8, 12.2, z + .9), BRASS)
        m.box((6.2, 12, z), (7, 13.6, z + .9), BRASS, (0, 0, -18))
        m.box((9, 12, z), (9.8, 13.6, z + .9), BRASS, (0, 0, 18))
    # Pump, grip, trigger and stock.
    m.box((6.1, 3.7, -7), (9.9, 6.2, -.6), WOOD)
    for z in (-6, -4.2, -2.4):
        m.box((5.95, 3.55, z), (10.05, 5.4, z + .7), DARKWOOD)
    m.box((7, .4, 9.8), (9, 6.4, 12.4), WOOD, (-20, 0, 0), (8, 6, 11))
    m.box((7.6, 3.5, 6.2), (8.4, 4.1, 10), BRASS)
    m.box((7.6, 3.5, 6), (8.4, 5.8, 6.6), BRASS)
    m.box((7.7, 4.2, 8), (8.3, 5.8, 8.5), STEEL, (15, 0, 0))
    m.box((6.7, 5.4, 12.4), (9.3, 9.2, 17), WOOD, (-8, 0, 0), (8, 8, 12.4))
    m.box((6.6, 4, 15.5), (9.4, 9.4, 21), WOOD, (-8, 0, 0), (8, 8, 12.4))
    m.box((6.4, 3.7, 21), (9.6, 9.7, 22), BRASS, (-8, 0, 0), (8, 8, 12.4))
    m.save(displays(((20, 125, 0), (.6, -.6, 0), .5), ((0, 0, 0), (0, 3.4, -1.5), .62), ((62, 0, 0), (0, 3.4, -1), .72),
                    fixed=((0, 90, 0), (0, 0, 0), .6)))


def saw_blade():
    """The spinning disc: teeth, slots and a hot rim, one frame per step of the turn."""
    size, teeth, big = 32, 12, 4
    for name, frames, blur in (("ripsaw_blade", 4, 1), ("ripsaw_blade_fast", 4, 5)):
        strip = np.zeros((size * frames, size, 4), np.uint8)
        n = size * big
        yy, xx = np.mgrid[:n, :n]
        x, y = (xx + .5) / n * 2 - 1, (yy + .5) / n * 2 - 1
        r, a = np.hypot(x, y), np.arctan2(y, x)
        for f in range(frames):
            total, cover = np.zeros((n, n, 3)), np.zeros((n, n))
            for b in range(blur):
                turn = (f + b / blur) / frames * 2 * math.pi / teeth * (3 if blur > 1 else 1)
                phase = ((a + turn) * teeth / (2 * math.pi)) % 1
                inside = r < .78 + .20 * phase
                shade = 158 + 40 * np.cos(2 * a + .8) - 26 * (np.abs(r - .52) < .025)
                col = np.stack([shade, shade * 1.03, shade * 1.10], -1)
                slot = (((a + turn) * 4 / (2 * math.pi)) % 1 < .16) & (r > .56) & (r < .72)
                col[slot] = (52, 50, 60)
                edge = r > .76
                hot = np.array([255, 150, 60] if blur > 1 else [226, 226, 236], float)
                col[edge] = col[edge] * .35 + hot * .65
                col[r < .22] = (200, 150, 62)
                total += col * inside[..., None]
                cover += inside
            col = total / np.maximum(cover, 1)[..., None]
            small = cover.reshape(size, big, size, big).mean((1, 3)) / blur
            rgb_ = (col * (cover > 0)[..., None]).reshape(size, big, size, big, 3).sum((1, 3))
            rgb_ /= np.maximum((cover > 0).reshape(size, big, size, big).sum((1, 3)), 1)[..., None]
            strip[f * size:(f + 1) * size, :, :3] = np.clip(rgb_, 0, 255)
            strip[f * size:(f + 1) * size, :, 3] = np.where(small > .45, 255, 0)
        write_png(f"item/{name}", Image.fromarray(strip), {"frametime": 1 if blur > 1 else 3})


def ripsaw(cooling):
    m = Model("ripsaw" + ("_cooling" if cooling else ""), 256)
    hot = ("glow", 0xFFB040) if cooling else ("glow", 0xFF6A2B)
    red = ("metal", 0xA8432B)
    # Forearm cuff and fist.
    m.box((4.4, 3.6, 10), (11.6, 10.8, 18), red)
    m.box((4, 3.2, 17), (12, 11.2, 18.6), BRASS)
    m.box((4, 3.2, 10), (12, 11.2, 11.2), BRASS)
    m.box((4.8, 4, 4.4), (11.2, 10, 10), IRON)
    for i in range(4):
        x = 4.9 + i * 1.6
        m.box((x, 6.2, 2.4), (x + 1.4, 9.6, 5), STEEL)
        m.box((x, 3.6, 2.9), (x + 1.4, 6.4, 5.2), LEATHER)
        m.box((x + .2, 9, 2.1), (x + 1.2, 10, 3.6), BRASS, (30, 0, 0))
    m.box((3.4, 4.6, 4.6), (5, 6.8, 8.6), STEEL, (0, 12, 0))
    # Motor and exhausts.
    m.box((5.6, 10.4, 9.6), (10.4, 13.6, 15.6), IRON)
    for z in (10.6, 12.2, 13.8):
        m.box((5.4, 11.4, z), (10.6, 12.8, z + .8), hot)
    for x in (4.2, 10.4):
        m.box((x, 11, 12), (x + 1.4, 12.4, 20), STEEL, (18, 0, 0), (x, 11.6, 12))
        m.box((x + .25, 11.25, 19.9), (x + 1.15, 12.15, 20.15), hot, (18, 0, 0), (x, 11.6, 12))
    # Two arms carry the axle.
    cy, cz, r = 11.4, 1.6, 7.6
    for x in (5.7, 9.2):
        m.box((x, 10.7, .6), (x + 1.1, 12.3, 10.4), IRON)
        m.box((x - .2, cy - 1.1, cz - 1.1), (x + 1.3, cy + 1.1, cz + 1.1), BRASS, (45, 0, 0))
    m.box((6.6, cy - .8, cz - .8), (9.4, cy + .8, cz + .8), STEEL)
    m.textures["blade"] = "dungeoncrawl:item/ripsaw_blade" + ("_fast" if cooling else "")
    for x in (7.7, 7.85, 8, 8.15, 8.3):    # stacked sheets give the cut-out teeth some thickness
        m.add((x - .02, cy - r, cz - r), (x + .02, cy + r, cz + r),
              {f: {"uv": [0, 0, 16, 16], "texture": "#blade"} for f in ("east", "west")}, emit=4 if cooling else 0)
    # Guard over the back of the blade.
    for angle in (20, 50, 80):
        a = math.radians(angle)
        y, z = cy + (r + .7) * math.sin(a), cz + (r + .7) * math.cos(a)
        m.box((6.9, y - .4, z - 2.3), (9.1, y + .4, z + 2.3), red, (-(angle - 90), 0, 0))
    m.save(displays(((20, 125, 0), (0, -1.2, 0), .6), ((0, 4, 0), (-1, 1.4, -1), .62), ((0, 0, 0), (0, -.6, 2.4), .74),
                    fixed=((0, 90, 0), (0, 0, 0), .75)))


def quiver(cooling):
    m = Model("endless_quiver" + ("_cooling" if cooling else ""), 256)
    glow = ("glow", 0x4FD8F0)
    pale = ("metal", 0xCFE3EA)
    m.box((6.9, 5.4, 5), (9.1, 10.6, 7.2), LEATHER)
    m.box((6.6, 10.2, 4.7), (9.4, 11.4, 7.5), BRASS)
    m.box((6.6, 4.6, 4.7), (9.4, 5.8, 7.5), BRASS)
    m.box((6.8, 7.4, 4), (9.2, 8.6, 5.2), glow, (0, 0, 45))
    # Each limb is a chain of straight pieces: forward, back, then a flick forward at the tip.
    tip = None
    for up in (1, -1):
        y, z = 8 + up * 3.1, 6.1
        for tilt, length, w, mat in ((-14, 3.2, 1.0, pale), (18, 3.6, .9, pale), (40, 3.6, .75, pale), (12, 2.2, .45, BRASS)):
            t = math.radians(tilt)
            y2, z2 = y + up * math.cos(t) * length, z + math.sin(t) * length
            my, mz = (y + y2) / 2, (z + z2) / 2
            m.box((8 - w, my - length / 2 - .25, mz - w * .8), (8 + w, my + length / 2 + .25, mz + w * .8), mat, (up * tilt, 0, 0))
            if mat is pale:
                m.box((8 - w - .12, my - length / 4, mz - .25), (8 + w + .12, my + length / 4, mz + .25), glow, (up * tilt, 0, 0))
            y, z = y2, z2
        # A crystal feather on each limb.
        m.box((7.8, 8 + up * 6.4 - 1.4, 2.6), (8.2, 8 + up * 6.4 + 1.4, 5.2), glow, (up * -35, 0, 0))
        tip = z
    top = 8 + 14.6
    zs = tip - .3
    pull = zs if cooling else zs + 1.6      # the string sits drawn back on the bolt until it is loosed
    half = top - 8 - 1.3
    lean = math.degrees(math.atan2(pull - zs, half))
    length = math.hypot(half, pull - zs)
    for up in (1, -1):
        mid = (8 + up * half / 2, (pull + zs) / 2)
        m.box((7.88, mid[0] - length / 2, mid[1] - .12), (8.12, mid[0] + length / 2, mid[1] + .12), glow, (up * -lean, 0, 0) if lean else None)
    if not cooling:
        m.box((7.75, 7.75, -4), (8.25, 8.25, pull), glow)
        m.box((7.2, 7.2, -6.4), (8.8, 8.8, -4.2), glow, (0, 0, 45))
        m.box((7.55, 7.55, -7.8), (8.45, 8.45, -6), glow, (0, 0, 45))
        for turn in (0, 90):
            m.box((7.9, 6.7, pull - 3), (8.1, 9.3, pull - .6), pale, (0, 0, turn) if turn else None)
    m.save(displays(((15, 120, 0), (0, 0, 0), .56), ((0, 6, 8), (-1.6, 2.2, -3), .6), ((72, 0, 0), (0, 2, 0), .85),
                    fixed=((0, 90, 0), (0, 0, 0), .7)))


# ------------------------------------------------------------------ bombs

BOMB_VIEW = displays(((25, 215, 0), (0, 0, 0), 1.05), ((0, 25, 0), (0, 3, 0), .5), ((60, 30, 0), (0, 2.5, 0), .5), ground=.75,
                     fixed=((0, 180, 0), (0, 0, 0), 1))


def ball(m, c, r, material):
    """A rounded lump: three crossed slabs and a middle cube."""
    x, y, z = c
    k, j = r * .72, r * .5
    m.box((x - r, y - j, z - j), (x + r, y + j, z + j), material)
    m.box((x - j, y - r, z - j), (x + j, y + r, z + j), material)
    m.box((x - j, y - j, z - r), (x + j, y + j, z + r), material)
    m.box((x - k, y - k, z - k), (x + k, y + k, z + k), material)


def fuse(m, x, y, z, length=2.4):
    m.box((x - .3, y, z - .3), (x + .3, y + length, z + .3), ("cloth", 0xC9B48A), (0, 0, -14), (x, y, z))
    sx = x + math.sin(math.radians(14)) * length
    m.box((sx - .6, y + length - .3, z - .6), (sx + .6, y + length + .9, z + .6), ("glow", 0xFFB02E), (0, 45, 0))


def bombs():
    m = Model("lobber_bomb")
    ball(m, (8, 7, 8), 4.4, ("metal", 0x343845))
    m.box((3.4, 6.4, 5.6), (12.6, 7.6, 10.4), ("metal", 0xE07A2F))
    m.box((5.6, 6.4, 3.4), (10.4, 7.6, 12.6), ("metal", 0xE07A2F))
    m.box((6.6, 11, 6.6), (9.4, 12.2, 9.4), BRASS)
    fuse(m, 8, 12, 8)
    m.save(BOMB_VIEW)

    m = Model("smoke_curtain")
    for turn in (0, 45):
        m.box((5.4, 2, 5.4), (10.6, 12, 10.6), ("metal", 0x7D8798), (0, turn, 0) if turn else None)
        for y in (3, 10):
            m.box((5.1, y, 5.1), (10.9, y + 1, 10.9), ("metal", 0x4A5160), (0, turn, 0) if turn else None)
    m.box((5.2, 5.6, 5.2), (10.8, 8.4, 10.8), ("cloth", 0xE4E8EE))
    m.box((6.6, 12, 6.6), (9.4, 13, 9.4), IRON)
    m.box((7.4, 13, 7.4), (8.6, 14.2, 8.6), STEEL)
    m.box((8.4, 9.6, 5), (9.2, 14, 5.8), STEEL, (-10, 0, 0))
    for x, y, s in ((5.6, 13.6, 1.5), (10.2, 14, 1.2), (8.2, 15.2, 1.4)):
        m.box((x - s / 2, y, 8 - s / 2), (x + s / 2, y + s, 8 + s / 2), ("clay", 0xC4CAD4), (0, 30, 20))
    m.save(BOMB_VIEW)

    m = Model("fire_jug")
    clay = ("clay", 0xB4623A)
    ball(m, (8, 6, 8), 4.4, clay)
    m.box((6.4, 9.6, 6.4), (9.6, 12.2, 9.6), clay)
    m.box((5.9, 11.8, 5.9), (10.1, 13, 10.1), ("clay", 0x8E4728))
    m.box((10.6, 7, 7.4), (12.6, 7.9, 8.6), clay)
    m.box((11.8, 7, 7.4), (12.7, 11.2, 8.6), clay)
    m.box((9.6, 10.6, 7.4), (12.6, 11.5, 8.6), clay)
    for a, b in (((3.5, 4.9, 6.4), (12.5, 6.3, 9.6)), ((6.4, 4.9, 3.5), (9.6, 6.3, 12.5))):
        m.box(a, b, ("glow", 0xFF7A1F))
    m.box((7, 12.8, 7), (9, 14, 9), ("cloth", 0xD8CDB4))
    m.box((6.8, 13.6, 6.8), (9.2, 15.4, 9.2), ("glow", 0xFF6A1A), (0, 45, 0))
    m.box((7.4, 15, 7.4), (8.6, 17, 8.6), ("glow", 0xFFC53A), (0, 20, 12))
    m.save(BOMB_VIEW)

    m = Model("sticky_lobber")
    goo = ("goo", 0x6FBF3B)
    ball(m, (8, 7.6, 8), 3.9, ("metal", 0x343845))
    m.box((5, 8.4, 5), (11, 11.8, 11), goo)
    m.box((4, 9, 6), (12, 10.6, 10), goo)
    m.box((6, 9, 4), (10, 10.6, 12), goo)
    for x, z, d in ((4.6, 6.4, 4.4), (10.2, 4.8, 3.2), (11, 9.2, 5), (5.6, 10.6, 3.4), (8, 3.9, 5.2), (7.4, 11, 4.4)):
        m.box((x, 10 - d, z), (x + 1.2, 10, z + 1.2), goo)
        m.box((x - .2, 9.2 - d, z - .2), (x + 1.4, 10.4 - d, z + 1.4), ("goo", 0x8EDC4E))
    for x, z, rot in ((8, 8, None), (4.4, 8, (0, 0, 55)), (11.6, 8, (0, 0, -55))):
        y = 11.6 if rot is None else 10.4
        m.box((x - .4, y, z - .4), (x + .4, y + 2.4, z + .4), STEEL, rot)
    m.save(BOMB_VIEW)

    m = Model("fuse_stick")
    for i, (x, z) in enumerate(((6.2, 6.6), (9.8, 6.6), (8, 9.7))):
        for turn in (0, 45):
            m.box((x - 1.45, 1.6 + i * .3, z - 1.45), (x + 1.45, 12 + i * .3, z + 1.45), ("cloth", 0xC8322B), (0, turn, 0) if turn else None)
        m.box((x - 1, 12, z - 1), (x + 1, 12.9 + i * .3, z + 1), ("clay", 0xD9C39A))
    for y in (3.8, 8.8):
        m.box((4.3, y, 4.7), (11.7, y + 1.1, 11.6), ("cloth", 0x2E2A2C))
    m.box((5.8, 5.4, 4.4), (10.2, 8.4, 5.2), BRASS)
    m.box((7.2, 6.2, 4.2), (8.8, 7.6, 4.6), ("glow", 0xFF3B30))
    fuse(m, 8, 12.8, 8, 2.8)
    m.save(BOMB_VIEW)

    m = Model("chum_bomb")
    for turn in (0, 45):
        m.box((4.6, 1.6, 4.6), (11.4, 8, 11.4), WOOD, (0, turn, 0) if turn else None)
        for y in (2.4, 6.2):
            m.box((4.35, y, 4.35), (11.65, y + .9, 11.65), IRON, (0, turn, 0) if turn else None)
    m.box((5, 7.6, 5), (11, 8.6, 11), ("goo", 0xA83232))
    m.box((6.8, 7.6, 6.2), (9.4, 13, 7.8), ("scales", 0x6C93A8), (0, 0, 14))
    m.box((5, 12.4, 6.7), (7.4, 15, 7.3), ("scales", 0x86AEC2), (0, 0, 40))
    m.box((7.4, 12.6, 6.7), (9.8, 15, 7.3), ("scales", 0x86AEC2), (0, 0, -24))
    m.box((8.4, 7.4, 8.4), (10.8, 11.6, 10.4), ("scales", 0xC58A5C), (0, 20, -22))
    m.box((9.9, 10.2, 8.2), (10.7, 11, 10.6), ("glow", 0xF4F4E8), (0, 20, -22), emit=1)
    m.box((5.4, 8, 8.8), (6.4, 11, 9.8), ("clay", 0xE8E2D0), (0, 0, 24))
    m.save(BOMB_VIEW)


# ------------------------------------------------------------------ loot boxes

TIERS = {   # trim, panels, gem
    "bronze": (0xB87333, 0x5A3A24, 0xFFB066), "silver": (0xB9C4CF, 0x46505E, 0xBFE4FF),
    "gold": (0xF2B632, 0x6B2F2A, 0xFFE27A), "platinum": (0x7FE3DB, 0x1F4650, 0x8FFFF4),
    "legendary": (0xFF9A2E, 0x3A2050, 0xFF6A3A), "celestial": (0xEDE8FF, 0x2B2F66, 0xC9A8FF)}


def loot_boxes():
    for rank, (tier, (trim_c, panel_c, gem_c)) in enumerate(TIERS.items()):
        m = Model(f"{tier}_box", 256 if rank == 5 else 128)
        trim, gem = ("metal", trim_c), ("glow", gem_c)
        panel = ("wood" if rank < 3 else "metal", panel_c)
        m.box((2.6, 1, 2.6), (13.4, 8, 13.4), panel)
        m.box((2.3, 8.3, 2.3), (13.7, 11.6, 13.7), panel)
        m.box((2.9, 7.8, 2.9), (13.1, 8.6, 13.1), gem)          # light leaks out under the lid
        for x in (2, 12.4):
            for z in (2, 12.4):
                m.box((x, .6, z), (x + 1.6, 8, z + 1.6), trim)
                m.box((x - .25, 8.2, z - .25), (x + 1.85, 12, z + 1.85), trim)
        for a, b in (((2, .6, 2.2), (14, 1.8, 13.8)), ((2.1, 11, 6.6), (13.9, 12.1, 9.4)), ((6.6, 11, 2.1), (9.4, 12.1, 13.9))):
            m.box(a, b, trim)
        # The lock is on the side that faces you in the inventory and in your hand.
        m.box((6.2, 5.6, 1.4), (9.8, 10, 2.8), trim)
        m.box((7, 6.6, 1), (9, 8.6, 2), gem, (0, 0, 45))
        if rank >= 1:
            for x in (1.6, 13.2):
                m.box((x, 4, 5.8), (x + 1.2, 5.2, 10.2), trim)
        if rank >= 2:
            for z in (5.8, 10.2):
                for x in (2.2, 13.2):
                    m.box((x, 9.2, z - .6), (x + .6, 10.4, z + .6), gem, (45, 0, 0))
        if rank >= 3:
            for x in (2.8, 13.2):
                for z in (2.8, 13.2):
                    m.box((x - .6, 11.8, z - .6), (x + .6, 14, z + .6), gem, (0, 45, 0))
        if rank >= 4:
            m.box((6.6, 12, 6.6), (9.4, 13, 9.4), trim)
            m.box((7.1, 13, 7.1), (8.9, 15.4, 8.9), gem, (0, 45, 0))
        if rank >= 5:
            for i in range(8):
                a = math.radians(45 * i)
                x, z = 8 + 4.4 * math.cos(a), 8 + 4.4 * math.sin(a)
                m.box((x - .35, 14.6, z - 1.85), (x + .35, 15.3, z + 1.85), gem, (0, -45 * i, 0) if i % 4 else None)
        m.save(displays(((25, 215, 0), (0, .2, 0), .84), ((0, 205, 0), (0, 2.4, 0), .5), ((70, 205, 0), (0, 2.5, 0), .5), ground=.55,
                        fixed=((0, 0, 0), (0, 0, 0), .9)))


# ------------------------------------------------------------------ which item shows which model

def plain(name):
    return {"type": "minecraft:model", "model": f"dungeoncrawl:item/{name}"}


def with_cooldown(name):
    return {"type": "minecraft:range_dispatch", "property": "minecraft:cooldown", "fallback": plain(name),
            "entries": [{"threshold": .02, "model": plain(name + "_cooling")}]}


LOOKS = [   # the game's item definition we branch from, our item's tag and value, its model
    ("crossbow", "dungeoncrawl_weapon", "HEXBORE", with_cooldown("hexbore")),
    ("netherite_axe", "dungeoncrawl_weapon", "RIPSAW", with_cooldown("ripsaw")),
    ("bow", "dungeoncrawl_weapon", "QUIVER", with_cooldown("endless_quiver")),
    ("fire_charge", "dungeoncrawl_bomb", "LOBBER", plain("lobber_bomb")),
    ("firework_star", "dungeoncrawl_bomb", "SMOKE", plain("smoke_curtain")),
    ("honey_bottle", "dungeoncrawl_bomb", "FIRE_JUG", plain("fire_jug")),
    ("slime_ball", "dungeoncrawl_bomb", "STICKY", plain("sticky_lobber")),
    ("tnt", "dungeoncrawl_bomb", "FUSE_STICK", plain("fuse_stick")),
    ("cod", "dungeoncrawl_bomb", "CHUM", plain("chum_bomb")),
    ("brown_shulker_box", "dungeoncrawl_box", "BRONZE", plain("bronze_box")),
    ("light_gray_shulker_box", "dungeoncrawl_box", "SILVER", plain("silver_box")),
    ("yellow_shulker_box", "dungeoncrawl_box", "GOLD", plain("gold_box")),
    ("cyan_shulker_box", "dungeoncrawl_box", "PLATINUM", plain("platinum_box")),
    ("orange_shulker_box", "dungeoncrawl_box", "LEGENDARY", plain("legendary_box")),
    ("white_shulker_box", "dungeoncrawl_box", "CELESTIAL", plain("celestial_box")),
]


def item_definitions(client_jar):
    """An item with our tag gets our model; every other item keeps the game's own definition. Without the
    pack none of this exists, so players who decline it see the ordinary item."""
    with zipfile.ZipFile(client_jar) as jar:
        for item, tag, value, model in LOOKS:
            game = json.loads(jar.read(f"assets/minecraft/items/{item}.json"))
            game["model"] = {"type": "minecraft:condition", "property": "minecraft:component",
                             "predicate": "minecraft:custom_data", "value": {tag: value},
                             "on_true": model, "on_false": game["model"]}
            write_json(ASSETS / f"minecraft/items/{item}.json", game)


# ------------------------------------------------------------------ sounds

RATE = 44100


def t_(seconds):
    return np.arange(int(RATE * seconds)) / RATE


def sweep(f0, f1, seconds, bend=6.0):
    """A sine that slides from f0 to f1, quickly at first."""
    t = t_(seconds)
    return np.sin(2 * np.pi * np.cumsum(f1 + (f0 - f1) * np.exp(-t * bend)) / RATE)


def band(x, low, high):
    """Keeps only the frequencies between low and high, with soft edges."""
    f = np.fft.rfftfreq(len(x), 1 / RATE)
    gain = 1 / (1 + (low / np.maximum(f, 1)) ** 4) / (1 + (f / high) ** 4)
    return np.fft.irfft(np.fft.rfft(x) * gain, len(x))


def hiss(rng, seconds, low, high):
    x = band(rng.standard_normal(int(RATE * seconds)), low, high)
    return x / np.abs(x).max()


def mix(seconds, *parts):
    out = np.zeros(int(RATE * seconds))
    for start, gain, x in parts:
        i = int(start * RATE)
        x = x[:len(out) - i]
        out[i:i + len(x)] += gain * x
    return out


def echo(x, delays):
    out = x.copy()
    for d, g in delays:
        n = int(d * RATE)
        out[n:] += g * x[:-n]
    return out


def chime(freq, seconds, decay):
    t = t_(seconds)
    return sum(g * np.sin(2 * np.pi * freq * k * t) * np.exp(-t * decay * (1 + .6 * i))
               for i, (k, g) in enumerate(((1, 1), (2.01, .45), (3.03, .22), (5.4, .10))))


def sounds():
    rng = np.random.default_rng(7)
    made = {}
    # Hexbore: a deep thump and crack, then the hex itself wobbling away.
    t = t_(1.1)
    hex_ = sum(np.sin(2 * np.pi * np.cumsum(f * (.45 + .55 * np.exp(-t * 3))) / RATE + i) for i, f in enumerate((880, 1108, 1318, 1760))) / 4
    made["weapon/hexbore_fire"] = echo(mix(
        1.3, (0, 1.0, np.tanh(2.2 * sweep(190, 42, .45, 14) * np.exp(-t_(.45) * 9))),
        (0, .75, hiss(rng, .35, 300, 5200) * np.exp(-t_(.35) * 20)),
        (0, .35, hiss(rng, .9, 80, 700) * np.exp(-t_(.9) * 6)),
        (.02, .34, hex_ * (1 + .6 * np.sin(2 * np.pi * 17 * t)) * np.exp(-t * 4.5))), ((.09, .22), (.17, .12)))
    # Ripsaw: the motor revs, the blade bites, the motor drops back.
    t = t_(.8)
    rev = 70 + 150 * np.sin(np.pi * np.clip(t / .7, 0, 1)) ** .7
    phase = np.cumsum(rev) / RATE
    motor = band((phase % 1) * 2 - 1 + .5 * (((phase * 2.02) % 1) * 2 - 1), 60, 3200)
    env = np.minimum(t / .03, 1) * np.clip((.8 - t) / .3, 0, 1)
    ring = sum(np.sin(2 * np.pi * f * t + i) for i, f in enumerate((2130, 3310, 4470))) / 3
    bite = np.exp(-((t - .28) / .13) ** 2)
    made["weapon/ripsaw"] = np.tanh(1.5 * (motor * env * .8 + ring * bite * .22 * (1 + np.sin(phase * 2 * np.pi * 3)) + hiss(rng, .8, 1800, 8000) * bite * .5))
    # Endless Quiver: a plucked string, a rush of air, and a bell-like tail.
    n = int(RATE / 196)
    buf, pluck = rng.uniform(-1, 1, n), np.zeros(int(RATE * .5))
    for i in range(0, len(pluck), n):
        part = pluck[i:i + n]
        part[:] = buf[:len(part)]
        buf = .49 * (buf + np.roll(buf, 1))
    air = hiss(rng, .5, 900, 6500) * np.exp(-((t_(.5) - .07) / .08) ** 2)
    made["weapon/quiver_loose"] = echo(mix(1.4, (0, .8, pluck * np.exp(-t_(.5) * 5)), (0, .55, air), (.04, .26, chime(1568, 1.3, 5)),
                                           (.09, .20, chime(2349, 1.2, 6)), (.14, .14, chime(3136, 1.1, 7))), ((.11, .2),))
    # Loot boxes: a latch, then a rising run of notes. The rare one is longer and ends on a chord.
    latch = mix(.2, (0, 1, hiss(rng, .05, 1200, 7000) * np.exp(-t_(.05) * 90)), (.06, .9, sweep(420, 120, .12, 30) * np.exp(-t_(.12) * 30)))
    run = lambda notes, gap, last: [(.14 + i * gap, .30, chime(f, last, 4.2)) for i, f in enumerate(notes)]
    made["box/open"] = echo(mix(1.5, (0, .8, latch), *run((523.3, 659.3, 784, 1046.5), .075, 1.0)), ((.12, .18),))
    sparkle = [(.5 + i * .06, .07, chime(f, .6, 9)) for i, f in enumerate(rng.uniform(2600, 5200, 14))]
    made["box/open_rare"] = echo(mix(
        2.6, (0, .8, latch), *run((392, 523.3, 659.3, 784, 1046.5, 1318.5), .08, 1.2),
        *[(.68, .22, chime(f, 1.8, 2.2)) for f in (523.3, 784, 1046.5, 1318.5, 1568)], *sparkle), ((.13, .22), (.27, .12)))

    subtitles = {"weapon/hexbore_fire": "Hexbore blasts", "weapon/ripsaw": "Ripsaw tears", "weapon/quiver_loose": "Endless Quiver sings",
                 "box/open": "Loot box opens", "box/open_rare": "Rare loot box opens"}
    events = {}
    with tempfile.TemporaryDirectory() as tmp:
        for name, x in made.items():
            fade = min(len(x), int(.03 * RATE))
            x[-fade:] *= np.linspace(1, 0, fade)
            x = x / np.abs(x).max() * .85
            wav = pathlib.Path(tmp) / "s.wav"
            with wave.open(str(wav), "wb") as w:
                w.setnchannels(1), w.setsampwidth(2), w.setframerate(RATE)
                w.writeframes((x * 32767).astype("<i2").tobytes())
            out = OURS / f"sounds/{name}.ogg"
            out.parent.mkdir(parents=True, exist_ok=True)
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(wav), "-c:a", "libvorbis", "-q:a", "5", "-map_metadata", "-1",
                            "-fflags", "+bitexact", "-flags:a", "+bitexact", str(out)], check=True)
            events[name.replace("/", ".")] = {"sounds": [f"dungeoncrawl:{name}"], "subtitle": f"dungeoncrawl.subtitle.{name.replace('/', '.')}"}
    write_json(OURS / "sounds.json", events)
    write_json(OURS / "lang/en_us.json", {f"dungeoncrawl.subtitle.{k.replace('/', '.')}": v for k, v in subtitles.items()})


# ------------------------------------------------------------------ the zip

def pack(formats):
    out = ROOT / f"downloads/look/dungeon-crawl-look-{LOOK_VERSION}.zip"
    out.parent.mkdir(parents=True, exist_ok=True)
    meta = {"pack": {"description": "Dungeon Crawl: weapons, bombs, loot boxes and sounds", "min_format": formats, "max_format": formats}}
    files = {"pack.mcmeta": json.dumps(meta, indent=1).encode()}
    for f in sorted(ASSETS.rglob("*")):
        if f.is_file():
            files["assets/" + f.relative_to(ASSETS).as_posix()] = f.read_bytes()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for name, data in files.items():
            z.writestr(zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0)), data, zipfile.ZIP_DEFLATED)
    sha1 = hashlib.sha1(out.read_bytes()).hexdigest()
    write_json(ROOT / "src/main/resources/dungeoncrawl/look.json", {"url": BASE_URL + out.name, "sha1": sha1})
    print(f"{out.relative_to(ROOT)}: {len(files)} files, {out.stat().st_size // 1024} KB, sha1 {sha1}")


def main():
    if len(sys.argv) != 2:
        raise SystemExit(__doc__)
    client_jar = sys.argv[1]
    with zipfile.ZipFile(client_jar) as jar:
        version = json.loads(jar.read("version.json"))["pack_version"]
    saw_blade()
    for cooling in (False, True):
        hexbore(cooling)
        ripsaw(cooling)
        quiver(cooling)
    bombs()
    loot_boxes()
    item_definitions(client_jar)
    sounds()
    pack([version["resource_major"], version["resource_minor"]])


if __name__ == "__main__":
    main()
