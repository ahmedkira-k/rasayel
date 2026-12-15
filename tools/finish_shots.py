"""Gets emulator screenshots ready for Google Play.

- Play wants "JPEG or 24-bit PNG (no alpha)": `screencap` writes RGBA PNGs, so every
  picture is saved again as plain RGB (it looks the same, the alpha is all opaque).
- 2_popup is the pop-up over the emulator's home screen. Its dock and search bar show
  Google's apps (Chrome, Google search), so the bottom is cut off: the picture keeps the
  top 1080x1350 (4:5), the status bar and the verse card.

    python tools/finish_shots.py fastlane/metadata/android/ar/images/phoneScreenshots
"""
import sys
from pathlib import Path

from PIL import Image

CROP_HEIGHT = {"2_popup.png": 1350}


def finish(folder: Path) -> None:
    for p in sorted(folder.glob("*.png")):
        im = Image.open(p)
        im.load()
        if "A" in im.getbands() and im.getchannel("A").getextrema()[0] < 255:
            bg = Image.new("RGB", im.size, (0, 0, 0))
            bg.paste(im, mask=im.getchannel("A"))
            im = bg
        im = im.convert("RGB")
        h = CROP_HEIGHT.get(p.name)
        if h and im.height > h:
            im = im.crop((0, 0, im.width, h))
        im.save(p, optimize=True)
        print(f"{p.name}: {im.width}x{im.height} {im.mode}")


if __name__ == "__main__":
    finish(Path(sys.argv[1] if len(sys.argv) > 1 else "fastlane/metadata/android/ar/images/phoneScreenshots"))
