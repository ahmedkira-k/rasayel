"""Draws the Google Play icon (512x512) and feature graphic (1024x500).

Both come from the launcher icon's own shapes (android/app/src/main/res/drawable/
ic_launcher_*.xml) and the Amiri Quran font in data/fonts, so they match the app.
Needs Pillow built with raqm (Arabic shaping): `pip install pillow`.

    python tools/make_store_art.py
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont, features

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "fastlane/metadata/android/ar/images"
FONT = ROOT / "data/fonts/amiri_quran.ttf"

GREEN = (31, 111, 84)         # ic_launcher_background
DEEP = (11, 77, 60)           # Theme.kt deep green
GOLD = (232, 199, 122)        # the star
WHITE = (255, 255, 255)
SS = 4                        # supersampling, for smooth edges

# ic_launcher_foreground.xml, viewport 108x108
ENVELOPE = [(32, 42), (54, 28), (76, 42), (76, 74), (32, 74)]
FLAP = [(32, 42), (54, 58), (76, 42), (76, 46), (54, 62), (32, 46)]
STAR = [(54, 33), (55.8, 37.6), (60.6, 37.8), (56.8, 40.8), (58.1, 45.5), (54, 42.8),
        (49.9, 45.5), (51.2, 40.8), (47.4, 37.8), (52.2, 37.6)]


def glyph(draw: ImageDraw.ImageDraw, ox: float, oy: float, scale: float, flap_color=GREEN):
    """The envelope-and-star mark; (ox, oy) is where the 108x108 viewport's corner lands."""
    def pts(shape):
        return [(ox + x * scale, oy + y * scale) for x, y in shape]
    draw.polygon(pts(ENVELOPE), fill=WHITE)
    draw.polygon(pts(FLAP), fill=flap_color)
    draw.polygon(pts(STAR), fill=GOLD)


def icon(size=512) -> Image.Image:
    """Full-bleed square: Play applies its own rounded mask, so no corners or shadow here."""
    s = size * SS
    img = Image.new("RGBA", (s, s), GREEN + (255,))
    d = ImageDraw.Draw(img)
    # the adaptive icon shows the middle 72 of 108 units; Play's square shows a little more
    scale = s / 80
    glyph(d, (s - 108 * scale) / 2, (s - 108 * scale) / 2 + scale * 1, scale)
    return img.resize((size, size), Image.LANCZOS)


def feature(w=1024, h=500) -> Image.Image:
    W, H = w * SS, h * SS
    img = Image.new("RGB", (W, H), DEEP)
    # soft diagonal light from the right, where the mark sits
    glow = Image.new("L", (W, H), 0)
    ImageDraw.Draw(glow).ellipse((W * 0.45, -H * 0.6, W * 1.35, H * 1.4), fill=110)
    glow = glow.filter(ImageFilter.GaussianBlur(H * 0.25))
    img = Image.composite(Image.new("RGB", (W, H), GREEN), img, glow)
    d = ImageDraw.Draw(img)

    # mark on the right (Arabic reads from the right)
    tile = int(H * 0.46)
    tx, ty = int(W * 0.80 - tile / 2), int((H - tile) / 2)
    d.rounded_rectangle((tx, ty, tx + tile, ty + tile), radius=tile * 0.24, fill=GREEN,
                        outline=GOLD, width=SS * 3)
    scale = tile / 80
    glyph(d, tx + (tile - 108 * scale) / 2, ty + (tile - 108 * scale) / 2 + scale, scale)

    right, left = W * 0.66, W * 0.07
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
