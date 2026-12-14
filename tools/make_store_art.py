"""Draws the Google Play icon (512x512) and feature graphic (1024x500).

Both come from the launcher icon's source picture (tools/art/icon-source.png, the
same art as android/app/src/main/res/mipmap-*/ic_launcher_art.png) and the Amiri
Quran font in data/fonts, so they match the app.
Needs Pillow built with raqm (Arabic shaping): `pip install pillow`.

    python tools/make_store_art.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont, features

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "fastlane/metadata/android/ar/images"
FONT = ROOT / "data/fonts/amiri_quran.ttf"
SOURCE = ROOT / "tools/art/icon-source.png"

# the green tile inside icon-source.png (it has a white margin and rounded corners)
TILE = (60, 58, 1194, 1202)          # x0, y0, x1, y1
TOP, BOTTOM = (2, 66, 47), (0, 42, 28)  # the tile's own green, top to bottom
GOLD = (232, 199, 122)
WHITE = (255, 255, 255)
SS = 4                                # supersampling, for smooth edges


def gradient(w: int, h: int, top=TOP, bottom=BOTTOM) -> Image.Image:
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    for y in range(h):
        t = y / max(h - 1, 1)
        d.line([(0, y), (w, y)], fill=tuple(round(a + (b - a) * t) for a, b in zip(top, bottom)))
    return img


def artwork(side: int = 1320) -> Image.Image:
    """The envelope art on a full-bleed square of the tile's green.

    The source's white margin and rounded corners are cut away: the inside of the
    tile is blended onto a plain gradient of the same green, so any mask fits it.
    """
    src = Image.open(SOURCE).convert("RGB")
    x0, y0, x1, y1 = TILE
    inset = 70
    mask = Image.new("L", src.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((x0 + inset, y0 + inset, x1 - inset, y1 - inset),
                                           radius=220, fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(20))
    img = gradient(side, side)
    img.paste(src, (round(side / 2 - (x0 + x1) / 2), round(side / 2 - (y0 + y1) / 2)), mask)
    return img


def icon(size=512) -> Image.Image:
    """Full-bleed square: Play applies its own rounded mask, so no corners or shadow here."""
    return artwork().resize((size, size), Image.LANCZOS).convert("RGBA")


def feature(w=1024, h=500) -> Image.Image:
    W, H = w * SS, h * SS
    img = gradient(W, H, (1, 52, 37), (0, 34, 22))
    # soft light from the right, where the icon sits
    glow = Image.new("L", (W, H), 0)
    ImageDraw.Draw(glow).ellipse((W * 0.50, -H * 0.6, W * 1.30, H * 1.4), fill=120)
    glow = glow.filter(ImageFilter.GaussianBlur(H * 0.25))
    img = Image.composite(gradient(W, H, (4, 84, 60), (2, 60, 42)), img, glow)

    # the icon on the right (Arabic reads from the right), as a rounded tile with a gold edge
    tile = int(H * 0.62)
    tx, ty = int(W * 0.80 - tile / 2), int((H - tile) / 2)
    radius = tile * 0.22
    shadow = Image.new("L", (W, H), 0)
    ImageDraw.Draw(shadow).rounded_rectangle((tx, ty + SS * 10, tx + tile, ty + tile + SS * 10),
                                             radius=radius, fill=140)
    shadow = shadow.filter(ImageFilter.GaussianBlur(SS * 14))
    img = Image.composite(Image.new("RGB", (W, H), (0, 18, 11)), img, shadow)
    art = artwork().resize((tile, tile), Image.LANCZOS)
    m = Image.new("L", (tile, tile), 0)
    ImageDraw.Draw(m).rounded_rectangle((0, 0, tile - 1, tile - 1), radius=radius, fill=255)
    img.paste(art, (tx, ty), m)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle((tx, ty, tx + tile, ty + tile), radius=radius, outline=GOLD, width=SS * 3)

    right, left = W * 0.62, W * 0.06
    kw = dict(direction="rtl", language="ar", anchor="rs")

    def fit(text, size):
        """Largest font up to `size` whose line fits between the margins."""
        while True:
            f = ImageFont.truetype(str(FONT), int(size))
            if d.textlength(text, font=f, direction="rtl", language="ar") <= right - left:
                return f
            size *= 0.95

    rows = [("رسايل", H * 0.30, H * 0.50, WHITE),
            ("آية من القرآن في إشعار، في الوقت اللي تختاره", H * 0.085, H * 0.68, GOLD),
            # Amiri Quran has no middle dot: plain Arabic commas between the three
            ("من غير إنترنت، من غير إعلانات، من غير حسابات", H * 0.066, H * 0.82, (214, 236, 226))]
    for text, size, y, color in rows:
        d.text((right, y), text, font=fit(text, size), fill=color, **kw)
    return img.resize((w, h), Image.LANCZOS)


def main():
    if not features.check("raqm"):
        raise SystemExit("Pillow has no raqm: Arabic text would come out unshaped")
    OUT.mkdir(parents=True, exist_ok=True)
    icon().save(OUT / "icon.png", optimize=True)            # 32-bit PNG, alpha kept
    feature().save(OUT / "featureGraphic.png", optimize=True)  # 24-bit PNG, no alpha
    for f in ("icon.png", "featureGraphic.png"):
        im = Image.open(OUT / f)
        print(f, im.size, im.mode, (OUT / f).stat().st_size // 1024, "KB")


if __name__ == "__main__":
    main()
