"""Download the Quran text from Tanzil (tanzil.net) and check it.

Writes data/quran-simple.txt ("surah|ayah|text" lines, Tanzil license kept at the
end of the file) and data/quran.sha256. Never edit quran-simple.txt by hand.

    python tools/fetch_quran.py            # download only if missing
    python tools/fetch_quran.py --force    # download again
"""
import hashlib
import json
import sys
import urllib.request
from pathlib import Path

DATA = Path(__file__).resolve().parent.parent / "data"
URL = (
    "https://tanzil.net/pub/download/index.php?"
    "marks=true&sajdah=true&rub=false&tatweel=true&quranType=simple&outType=txt-2&agree=true"
)


def check(text: str) -> None:
    surahs = json.loads((DATA / "surahs.json").read_text(encoding="utf-8"))
    counts = {}
    for line in text.splitlines():
        if not line or line.startswith("#"):
            continue
        s, a, t = line.split("|", 2)
        assert t.strip(), f"empty ayah {s}:{a}"
        counts[int(s)] = max(counts.get(int(s), 0), int(a))
    for s in surahs:
        got = counts.get(s["n"])
        assert got == s["ayat"], f"surah {s['n']}: expected {s['ayat']} ayat, got {got}"
    assert sum(counts.values()) == 6236


def main() -> int:
    out = DATA / "quran-simple.txt"
    if out.exists() and "--force" not in sys.argv:
        print("quran-simple.txt already there")
        return 0
    req = urllib.request.Request(URL, headers={"User-Agent": "rasayel-build"})
    raw = urllib.request.urlopen(req, timeout=60).read()
    text = raw.decode("utf-8-sig").replace("\r\n", "\n")
    check(text)
    out.write_text(text, encoding="utf-8", newline="\n")
    digest = hashlib.sha256(out.read_bytes()).hexdigest()
    (DATA / "quran.sha256").write_text(digest + "  quran-simple.txt\n")
    print("ok", digest)
    return 0


if __name__ == "__main__":
    sys.exit(main())
