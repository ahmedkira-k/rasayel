"""CI check for data/: run before every build.

- verses.json: valid ids, no duplicates, added_in between 1 and catalog_version
- quran-simple.txt: matches quran.sha256 and the ayah count of every surah
- every verse id points at real ayat (and real words for partial ids)
"""
import hashlib
import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "windows"))

from rasayel.core.ids import parse  # noqa: E402
from rasayel.core.quran import Quran  # noqa: E402

DATA = ROOT / "data"
errors = []

cat = json.loads((DATA / "verses.json").read_text(encoding="utf-8"))
ver = cat["catalog_version"]
ids = [v["id"] for v in cat["verses"]]
if len(ids) != len(set(ids)):
    errors.append("duplicate ids in verses.json")
for v in cat["verses"]:
    if not 1 <= v["added_in"] <= ver:
        errors.append(f"{v['id']}: added_in {v['added_in']} not in 1..{ver}")

qfile = DATA / "quran-simple.txt"
if not qfile.exists():
    errors.append("data/quran-simple.txt missing: run tools/fetch_quran.py")
else:
    want = (DATA / "quran.sha256").read_text().split()[0]
    got = hashlib.sha256(qfile.read_bytes()).hexdigest()
    if want != got:
        errors.append(f"quran-simple.txt checksum changed ({got}); the text must never be edited")
    sys.path.insert(0, str(ROOT / "tools"))
    from fetch_quran import check  # noqa: E402

    check(qfile.read_text(encoding="utf-8"))
    q = Quran(DATA)
    for vid in ids:
        try:
            if not q.is_valid(parse(vid)):
                errors.append(f"{vid}: not a real ayah/word range")
        except ValueError as e:
            errors.append(str(e))

if errors:
    print("\n".join("ERROR: " + e for e in errors))
    sys.exit(1)
print(f"data ok: catalog v{ver}, {len(ids)} verses")
