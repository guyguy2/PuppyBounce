#!/usr/bin/env python3
"""
Sprite & backdrop alpha-cut, interior cutout, 2px magenta despill, tight crop,
pixel-art fallback synthesis for quota-blocked tiny icons, and dark checkerboard
contact-sheet QA script for Puppy Bounce.
Run via:
  uv run --no-project --with pillow --with numpy python3 scripts/process_sprites.py
"""

from __future__ import annotations

import glob
import math
import os
from collections import deque
import numpy as np
from PIL import Image, ImageDraw, ImageEnhance

ART_DIR = "/Users/guy/.gemini/antigravity-cli/brain/946160a7-ac79-41d0-acf8-d6c41f1fefb1"
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "sprites")
CONTACT_PATH = os.path.join(ART_DIR, "scratch", "sprite_contact_sheet.png")

OUTLINE = (24, 24, 37, 255)  # #181825 crisp 16-bit dark outline

BACKDROPS = [
    "bg_treehouse_yard",
    "bg_bakery_balcony",
    "bg_boardwalk_pier",
    "bg_starlight_barn",
    "bg_cloudtop_carnival",
]

GENERATED_SPRITES = {
    "rescuer_barnaby_idle": 128,
    "rescuer_barnaby_bounce": 128,
    "rescuer_pip_idle": 128,
    "rescuer_pip_bounce": 128,
    "marshmallow_normal": 76,
    "marshmallow_squish": 76,
    "treehouse_wall": 440,
    "rascal_toss": 108,
    "rascal_giggle": 108,
    "rescue_wagon": 220,
    "mama_biscuit_catch": 128,
    "mama_biscuit_cheer": 128,
    "mama_biscuit_bat": 128,
    "pup_biscuit_fly": 76,
    "pup_biscuit_happy": 76,
    "pup_biscuit_nap": 76,
    "pup_fluffy_fly": 80,
    "pup_fluffy_happy": 80,
    "pup_fluffy_nap": 80,
    "pup_corgi_fly": 76,
    "pup_corgi_happy": 76,
    "pup_corgi_nap": 76,
    "pup_pug_happy": 72,
    "pup_pug_nap": 72,
    "flower_cushion_idle": 88,
    "flower_cushion_boing": 88,
    "confetti_balloon_1": 84,
    "confetti_balloon_2": 84,
    "pickup_squeaky_bone": 64,
    "fx_dandelion_puff": 60,
}


def find_latest(name: str) -> str:
    patterns = [f"{name}_[0-9]*.jpg", f"{name}_clean_*.jpg", f"{name}_*.jpg", f"{name}_*.png"]
    for pat in patterns:
        matches = sorted(glob.glob(os.path.join(ART_DIR, pat)))
        if matches:
            return matches[-1]
    raise FileNotFoundError(f"Missing generated image for {name}")


def process_backdrop(name: str) -> Image.Image:
    img = Image.open(find_latest(name)).convert("RGB")
    img = img.resize((1024, 576), Image.Resampling.LANCZOS)
    img = ImageEnhance.Brightness(img).enhance(0.72)
    arr = np.array(img, dtype=np.float32)
    h, w, _ = arr.shape
    yy, xx = np.mgrid[0:h, 0:w]
    nx = (xx / w - 0.5) * 2.0
    ny = (yy / h - 0.5) * 2.0
    vig = np.clip(1.0 - 0.30 * (nx * nx * 0.55 + ny * ny * 0.45), 0.55, 1.0)[..., None]
    out = Image.fromarray(np.clip(arr * vig, 0, 255).astype(np.uint8), mode="RGB")
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def is_magenta_bg(r: int, g: int, b: int, ref_r: float, ref_g: float, ref_b: float) -> bool:
    dist = math.sqrt((r - ref_r) ** 2 + (g - ref_g) ** 2 + (b - ref_b) ** 2)
    if dist <= 78.0:
        return True
    return r > 150 and b > 150 and g < min(r, b) * 0.65 and abs(r - b) < 90


def process_sprite(name: str, target_h: int) -> Image.Image:
    arr = np.array(Image.open(find_latest(name)).convert("RGBA"), dtype=np.uint8)
    h, w, _ = arr.shape

    corners = [arr[2, 2, :3], arr[2, w - 3, :3], arr[h - 3, 2, :3], arr[h - 3, w - 3, :3]]
    ref_r, ref_g, ref_b = [float(np.median([c[i] for c in corners])) for i in range(3)]

    bg_mask = np.zeros((h, w), dtype=bool)
    visited = np.zeros((h, w), dtype=bool)
    q = deque()

    for x in range(w):
        for y in (0, h - 1):
            r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
            if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                visited[y, x] = True
                q.append((y, x))
    for y in range(h):
        for x in (0, w - 1):
            if not visited[y, x]:
                r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    visited[y, x] = True
                    q.append((y, x))

    while q:
        cy, cx = q.popleft()
        bg_mask[cy, cx] = True
        for dy, dx in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            ny, nx = cy + dy, cx + dx
            if 0 <= ny < h and 0 <= nx < w and not visited[ny, nx]:
                visited[ny, nx] = True
                r, g, b = int(arr[ny, nx, 0]), int(arr[ny, nx, 1]), int(arr[ny, nx, 2])
                if is_magenta_bg(r, g, b, ref_r, ref_g, ref_b):
                    q.append((ny, nx))

    r_ch = arr[:, :, 0].astype(np.int16)
    g_ch = arr[:, :, 1].astype(np.int16)
    b_ch = arr[:, :, 2].astype(np.int16)
    min_rb = np.minimum(r_ch, b_ch)
    bg_mask |= (r_ch > 180) & (b_ch > 180) & (g_ch < min_rb * 0.55) & (np.abs(r_ch - b_ch) < 85)

    nbr_bg = (
        np.roll(bg_mask, -1, axis=0) | np.roll(bg_mask, 1, axis=0)
        | np.roll(bg_mask, -1, axis=1) | np.roll(bg_mask, 1, axis=1)
    )
    bg_mask |= nbr_bg & (r_ch > 165) & (b_ch > 165) & (g_ch < min_rb * 0.68) & (np.abs(r_ch - b_ch) < 95)
    arr[bg_mask, 3] = 0

    dilated = bg_mask.copy()
    for _ in range(2):
        dilated = (
            dilated | np.roll(dilated, -1, axis=0) | np.roll(dilated, 1, axis=0)
            | np.roll(dilated, -1, axis=1) | np.roll(dilated, 1, axis=1)
        )
    ys, xs = np.where(dilated & (~bg_mask))
    for y, x in zip(ys, xs):
        r, g, b = int(arr[y, x, 0]), int(arr[y, x, 1]), int(arr[y, x, 2])
        if r > g + 28 and b > g + 28:
            lum = int(0.3 * r + 0.59 * g + 0.11 * b)
            arr[y, x, 0] = min(r, max(g, lum))
            arr[y, x, 2] = min(b, max(g, lum))
            if g < min(r, b) * 0.78 and (r + b) > 260:
                arr[y, x, 3] = 64

    out = Image.fromarray(arr, mode="RGBA")
    bbox = out.getbbox()
    if bbox:
        out = out.crop((max(0, bbox[0] - 2), max(0, bbox[1] - 2), min(w, bbox[2] + 2), min(h, bbox[3] + 2)))
    if out.height > 0:
        nw = max(1, int(round(out.width * (target_h / float(out.height)))))
        out = out.resize((nw, target_h), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, f"{name}.png"), optimize=True)
    return out


def add_pixel_outline(img: Image.Image) -> Image.Image:
    """Adds a crisp 1px dark 16-bit outline around opaque pixels."""
    arr = np.array(img, dtype=np.uint8)
    alpha = arr[:, :, 3] > 128
    dil = (
        np.roll(alpha, -1, axis=0) | np.roll(alpha, 1, axis=0)
        | np.roll(alpha, -1, axis=1) | np.roll(alpha, 1, axis=1)
    )
    edge = dil & (~alpha)
    arr[edge] = OUTLINE
    return Image.fromarray(arr, mode="RGBA")


def crop_and_scale(img: Image.Image, target_h: int) -> Image.Image:
    bbox = img.getbbox()
    if bbox:
        img = img.crop((
            max(0, bbox[0] - 1),
            max(0, bbox[1] - 1),
            min(img.width, bbox[2] + 1),
            min(img.height, bbox[3] + 1),
        ))
    nw = max(1, int(round(img.width * (target_h / float(img.height)))))
    return img.resize((nw, target_h), Image.Resampling.NEAREST)


def synth_pug_fly(pug_happy: Image.Image) -> Image.Image:
    # Joyful tilted mid-air leap derived directly from alpha-cut pup_pug_happy
    stretched = pug_happy.resize(
        (int(round(pug_happy.width * 1.06)), int(round(pug_happy.height * 0.96))),
        Image.Resampling.LANCZOS,
    )
    rotated = stretched.rotate(14.0, resample=Image.Resampling.BICUBIC, expand=True)
    bbox = rotated.getbbox()
    if bbox:
        rotated = rotated.crop(bbox)
    nw = max(1, int(round(rotated.width * (72.0 / float(rotated.height)))))
    out = rotated.resize((nw, 72), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, "pup_pug_fly.png"), optimize=True)
    return out


def synth_hud_nap_pillow_open() -> Image.Image:
    # 28x22 pixel grid scaled cleanly to 56px height
    grid = Image.new("RGBA", (32, 24), (0, 0, 0, 0))
    d = ImageDraw.Draw(grid)
    # Corner gold tassels
    for tx, ty in [(3, 4), (27, 4), (3, 18), (27, 18)]:
        d.rectangle([tx, ty, tx + 1, ty + 1], fill=(245, 158, 11, 255))
    # Plump sky-blue pillow base + cream piping + highlight
    d.rounded_rectangle([4, 4, 27, 19], radius=5, fill=(2, 132, 199, 255))
    d.rounded_rectangle([5, 5, 26, 17], radius=4, fill=(56, 189, 248, 255))
    d.rounded_rectangle([7, 7, 24, 15], radius=3, fill=(255, 248, 236, 255))
    d.line([(9, 9), (22, 9)], fill=(255, 255, 255, 255))
    d.line([(9, 13), (22, 13)], fill=(224, 242, 254, 255))
    outlined = add_pixel_outline(grid)
    out = crop_and_scale(outlined, 56)
    out.save(os.path.join(OUT_DIR, "hud_nap_pillow_open.png"), optimize=True)
    return out


def synth_hud_nap_pillow_snooze(open_pillow: Image.Image, biscuit_nap: Image.Image) -> Image.Image:
    canvas = Image.new("RGBA", (open_pillow.width, open_pillow.height + 10), (0, 0, 0, 0))
    canvas.paste(open_pillow, (0, 10), open_pillow)
    pup_h = int(round(open_pillow.height * 0.72))
    pup_w = max(1, int(round(biscuit_nap.width * (pup_h / float(biscuit_nap.height)))))
    mini_pup = biscuit_nap.resize((pup_w, pup_h), Image.Resampling.LANCZOS)
    px = (canvas.width - mini_pup.width) // 2
    py = 2
    canvas.paste(mini_pup, (px, py), mini_pup)
    bbox = canvas.getbbox()
    if bbox:
        canvas = canvas.crop(bbox)
    nw = max(1, int(round(canvas.width * (56.0 / float(canvas.height)))))
    out = canvas.resize((nw, 56), Image.Resampling.LANCZOS)
    out.save(os.path.join(OUT_DIR, "hud_nap_pillow_snooze.png"), optimize=True)
    return out


def synth_fx_heart_sparkle() -> Image.Image:
    # 24x24 pixel art coral-orange hearts (#F97316 / #FDBA74) + golden 4-pt stars (#FACC15)
    grid = Image.new("RGBA", (24, 24), (0, 0, 0, 0))
    d = ImageDraw.Draw(grid)
    # Main coral-orange heart
    heart_pixels = [
        (6, 7), (7, 7), (10, 7), (11, 7),
        (5, 8), (6, 8), (7, 8), (8, 8), (9, 8), (10, 8), (11, 8), (12, 8),
        (5, 9), (6, 9), (7, 9), (8, 9), (9, 9), (10, 9), (11, 9), (12, 9),
        (6, 10), (7, 10), (8, 10), (9, 10), (10, 10), (11, 10),
        (7, 11), (8, 11), (9, 11), (10, 11),
        (8, 12), (9, 12),
    ]
    for x, y in heart_pixels:
        d.point((x, y), fill=(249, 115, 22, 255))
    for x, y in [(6, 8), (7, 8), (6, 9)]:
        d.point((x, y), fill=(253, 186, 116, 255))
    # Golden 4-point star top-right
    for x, y in [(16, 4), (16, 5), (16, 6), (16, 7), (16, 8), (14, 6), (15, 6), (17, 6), (18, 6)]:
        d.point((x, y), fill=(250, 204, 21, 255))
    d.point((16, 6), fill=(255, 255, 230, 255))
    # Cyan twinkle bottom-right
    for x, y in [(15, 15), (15, 16), (15, 17), (14, 16), (16, 16)]:
        d.point((x, y), fill=(56, 189, 248, 255))
    outlined = add_pixel_outline(grid)
    out = crop_and_scale(outlined, 48)
    out.save(os.path.join(OUT_DIR, "fx_heart_sparkle.png"), optimize=True)
    return out


def synth_fx_confetti_burst() -> Image.Image:
    # 32x32 pixel art festive rainbow confetti burst (NO pink/magenta)
    grid = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(grid)
    pieces = [
        ((7, 7, 10, 9), (239, 68, 68, 255)),     # red
        ((20, 6, 23, 9), (250, 204, 21, 255)),   # gold
        ((5, 16, 8, 18), (34, 211, 238, 255)),   # cyan
        ((23, 15, 26, 18), (52, 211, 153, 255)), # emerald
        ((10, 22, 13, 25), (250, 204, 21, 255)), # gold
        ((18, 23, 21, 25), (239, 68, 68, 255)),  # red
        ((14, 4, 16, 7), (56, 189, 248, 255)),   # sky
    ]
    for box, col in pieces:
        d.rectangle(box, fill=col)
    # Center star burst
    for dx, dy in [(0, -4), (0, -3), (0, 3), (0, 4), (-4, 0), (-3, 0), (3, 0), (4, 0), (-2, -2), (2, -2), (-2, 2), (2, 2)]:
        d.point((16 + dx, 16 + dy), fill=(250, 204, 21, 255))
    d.rectangle([15, 15, 17, 17], fill=(255, 255, 240, 255))
    outlined = add_pixel_outline(grid)
    out = crop_and_scale(outlined, 72)
    out.save(os.path.join(OUT_DIR, "fx_confetti_burst.png"), optimize=True)
    return out


def synth_fx_zzz_bubble() -> Image.Image:
    # 28x24 dream cloud bubble cradling a golden crescent moon + stars
    grid = Image.new("RGBA", (28, 24), (0, 0, 0, 0))
    d = ImageDraw.Draw(grid)
    # Soft cloud lobes
    d.ellipse([4, 6, 15, 16], fill=(224, 242, 254, 255))
    d.ellipse([10, 3, 22, 14], fill=(255, 248, 236, 255))
    d.ellipse([14, 7, 25, 17], fill=(224, 242, 254, 255))
    d.rectangle([8, 9, 21, 16], fill=(255, 255, 255, 255))
    # Tiny tail bubbles
    d.rectangle([6, 18, 8, 20], fill=(224, 242, 254, 255))
    d.rectangle([3, 21, 4, 22], fill=(224, 242, 254, 255))
    # Golden crescent moon inside bubble
    d.ellipse([11, 6, 17, 12], fill=(245, 158, 11, 255))
    d.ellipse([13, 6, 18, 11], fill=(255, 255, 255, 255))
    d.point((19, 8), fill=(250, 204, 21, 255))
    d.point((9, 10), fill=(56, 189, 248, 255))
    outlined = add_pixel_outline(grid)
    out = crop_and_scale(outlined, 52)
    out.save(os.path.join(OUT_DIR, "fx_zzz_bubble.png"), optimize=True)
    return out


def build_contact_sheet(processed_bgs: dict[str, Image.Image], processed_sprites: dict[str, Image.Image]) -> None:
    os.makedirs(os.path.dirname(CONTACT_PATH), exist_ok=True)
    cols = 6
    cell_w, cell_h = 220, 170
    bg_rows = 1
    sprite_rows = math.ceil(len(processed_sprites) / cols)
    total_w = cols * cell_w
    total_h = bg_rows * 150 + sprite_rows * cell_h

    sheet = Image.new("RGBA", (total_w, total_h), (28, 20, 18, 255))
    draw = ImageDraw.Draw(sheet)

    tile = 16
    for y in range(150, total_h, tile):
        for x in range(0, total_w, tile):
            c = (28, 20, 18, 255) if ((x // tile + y // tile) % 2 == 0) else (44, 32, 28, 255)
            draw.rectangle([x, y, x + tile - 1, y + tile - 1], fill=c)

    for idx, (name, bg) in enumerate(processed_bgs.items()):
        thumb = bg.resize((240, 135), Image.Resampling.LANCZOS).convert("RGBA")
        px = idx * 260 + 12
        sheet.paste(thumb, (px, 8))
        draw.text((px + 4, 128), name, fill=(248, 250, 252, 255))

    for idx, (name, sp) in enumerate(processed_sprites.items()):
        r = idx // cols
        c = idx % cols
        cx0 = c * cell_w
        cy0 = 150 + r * cell_h
        max_w, max_h = cell_w - 24, cell_h - 36
        scale = min(max_w / max(1, sp.width), max_h / max(1, sp.height), 2.5)
        rw = max(1, int(round(sp.width * scale)))
        rh = max(1, int(round(sp.height * scale)))
        disp = sp.resize((rw, rh), Image.Resampling.NEAREST)
        px = cx0 + (cell_w - rw) // 2
        py = cy0 + (cell_h - 24 - rh) // 2
        sheet.paste(disp, (px, py), disp)
        draw.text((cx0 + 8, cy0 + cell_h - 20), f"{name} ({sp.width}x{sp.height})", fill=(226, 232, 240, 255))

    sheet.save(CONTACT_PATH)
    print(f"Wrote contact sheet: {CONTACT_PATH}")


def main() -> None:
    os.makedirs(OUT_DIR, exist_ok=True)
    bgs = {b: process_backdrop(b) for b in BACKDROPS}
    sps = {name: process_sprite(name, h) for name, h in GENERATED_SPRITES.items()}

    # Synthesize the 6 quota-blocked sprites in matching 16-bit SNES pixel style
    sps["pup_pug_fly"] = synth_pug_fly(sps["pup_pug_happy"])
    open_pillow = synth_hud_nap_pillow_open()
    sps["hud_nap_pillow_open"] = open_pillow
    sps["hud_nap_pillow_snooze"] = synth_hud_nap_pillow_snooze(open_pillow, sps["pup_biscuit_nap"])
    sps["fx_heart_sparkle"] = synth_fx_heart_sparkle()
    sps["fx_confetti_burst"] = synth_fx_confetti_burst()
    sps["fx_zzz_bubble"] = synth_fx_zzz_bubble()

    build_contact_sheet(bgs, sps)
    print(f"Processed {len(bgs)} backdrops and {len(sps)} sprites into {OUT_DIR}")


if __name__ == "__main__":
    main()
