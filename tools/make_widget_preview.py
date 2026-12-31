"""Draws the picture the widget picker shows (android/.../res/drawable-nodpi/widget_preview.png).

Same look as res/layout/verse_widget.xml in the light theme, with a real verse loaded from the
Tanzil text by id (never typed here).
Needs Pillow built with raqm (Arabic shaping): `pip install pillow`.

    python tools/make_widget_preview.py
"""
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont, features

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "windows"))

from rasayel.core.ids import parse  # noqa: E402
from rasayel.core.quran import Quran  # noqa: E402

OUT = ROOT / "android/app/src/main/res/drawable-nodpi/widget_preview.png"
FONT = ROOT / "data/fonts/amiri_quran.ttf"
VERSE = "94:5"
W, H, DP, SS = 750, 330, 3, 2  # 250x110 dp at 3x, drawn at double size for smooth edges


def main():
    if not features.check("raqm"):
        raise SystemExit("Pillow has no raqm: Arabic text would come out unshaped")
    q, ref = Quran(ROOT / "data"), parse(VERSE)
    s = DP * SS
    img = Image.new("RGBA", (W * SS, H * SS), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle((0, 0, W * SS - 1, H * SS - 1), radius=24 * s, fill="#FFFFFF", outline="#E6E0D3", width=s)
    kw = dict(direction="rtl", language="ar")
    # Amiri Quran has no middle dot: a drawn one stands between the app's name and the surah
    label = ImageFont.truetype(str(FONT), 13 * s)
    x, y = (W * SS) - 16 * s, 26 * s
    d.text((x, y), "رسايل", font=label, fill="#0F6B53", anchor="rs", **kw)
    x -= d.textlength("رسايل", font=label, **kw) + 6 * s
    d.ellipse((x - 3 * s, y - 6 * s, x, y - 3 * s), fill="#B8892E")
    d.text((x - 9 * s, y), q.label(ref).split(" · ")[0], font=label, fill="#0F6B53", anchor="rs", **kw)
    d.text((W * SS / 2, 72 * s), q.text(ref), font=ImageFont.truetype(str(FONT), 26 * s), fill="#1C1B18", anchor="ms", **kw)
    OUT.parent.mkdir(parents=True, exist_ok=True)
    img.resize((W, H), Image.LANCZOS).save(OUT, optimize=True)
    print(OUT.name, OUT.stat().st_size // 1024, "KB")


if __name__ == "__main__":
    main()
