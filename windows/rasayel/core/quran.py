"""Read-only access to the Tanzil text and surah names, plus search."""
from __future__ import annotations

import json
import re
from pathlib import Path

from .ids import VerseRef, parse

# The Tanzil file starts ayah 1 of every surah except al-Fatiha (where it IS the ayah) and
# at-Tawba (which has none) with the basmala. It is not part of that ayah, so it is dropped
# when the text is loaded; the file itself stays exactly as Tanzil ships it.
BASMALA_WORDS = 4
NO_STRIP = (1, 9)
# Text version of saved word ids: 1 = word numbers counted the basmala, 2 = they don't.
TEXT_VERSION = 2
# Waqf and section marks stand alone between spaces in the Tanzil text, so they count as
# "words" in ids. They can't be chosen as the first or last word of a part.
_MARKS = re.compile("^[\u06D6-\u06DC\u06DE\u06E9]+$")

_DIACRITICS = re.compile("[ؐ-ًؚ-ٰٟۖ-ۭـ]")
_MAP = str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ي", "ة": "ه", "ؤ": "و", "ئ": "ي"})


def normalize(s: str) -> str:
    """Search form: no tashkeel, no tatweel, one shape for alef/yaa/taa marbuta."""
    return re.sub(r"\s+", " ", _DIACRITICS.sub("", s).translate(_MAP)).strip()


def strip_basmala(s: int, a: int, text: str) -> str:
    """Ayah text without the basmala the Tanzil file puts in front of ayah 1."""
    if a != 1 or s in NO_STRIP:
        return text
    words = text.split(" ")
    if len(words) <= BASMALA_WORDS or normalize(words[0]) != "بسم":
        return text
    return " ".join(words[BASMALA_WORDS:])


# The rub el hizb sign (۞) marks where a quarter of a hizb starts. The Tanzil text puts it in
# front of those ayat as a word of its own. It isn't part of the ayah, so the apps don't show
# it: it's left out of displayed text only. The loaded text keeps it, so word numbers in ids
# (which count it) stay the same.
RUB_MARK = "\u06DE"


def display(text: str) -> str:
    """Text as the apps show it: without the rub el hizb sign."""
    return " ".join(w for w in text.split(" ") if w != RUB_MARK)


def migrate_id(verse_id: str) -> str | None:
    """A saved id from text version 1 (word numbers counted the basmala) in today's numbering.
    None if it can't be kept: a bad id, or a part that was only the basmala."""
    try:
        ref = parse(verse_id)
    except ValueError:
        return None
    if not ref.is_partial or ref.start != 1 or ref.surah in NO_STRIP:
        return ref.to_id()
    wt = ref.word_to - BASMALA_WORDS
    if wt < 1:
        return None
    wf = max(1, ref.word_from - BASMALA_WORDS)
    return VerseRef(ref.surah, 1, 1, wf, wt).to_id()


def is_mark(word: str) -> bool:
    """A waqf/section mark standing alone, not a real word."""
    return bool(_MARKS.match(word))


class Quran:
    def __init__(self, data_dir: Path):
        self.ayat: dict[tuple[int, int], str] = {}
        for line in (data_dir / "quran-simple.txt").read_text(encoding="utf-8").splitlines():
            if not line or line.startswith("#"):
                continue
            s, a, text = line.split("|", 2)
            self.ayat[(int(s), int(a))] = strip_basmala(int(s), int(a), text.strip())
        self.surahs = json.loads((data_dir / "surahs.json").read_text(encoding="utf-8"))
        self._norm: list[tuple[tuple[int, int], str]] | None = None

    def surah_name(self, n: int) -> str:
        return self.surahs[n - 1]["name"]

    def ayah(self, s: int, a: int) -> str:
        return self.ayat[(s, a)]

    def text(self, ref: VerseRef | str) -> str:
        """The verse as the apps show it (see display)."""
        if isinstance(ref, str):
            ref = parse(ref)
        if ref.is_partial:
            words = self.ayah(ref.surah, ref.start).split(" ")
            return display(" ".join(words[ref.word_from - 1 : ref.word_to]))
        if ref.end == ref.start:
            return display(self.ayah(ref.surah, ref.start))
        return " ".join(f"{display(self.ayah(ref.surah, a))} ﴿{a}﴾" for a in range(ref.start, ref.end + 1))

    def label(self, ref: VerseRef | str) -> str:
        if isinstance(ref, str):
            ref = parse(ref)
        nums = f"{ref.start}" if ref.end == ref.start else f"{ref.start}–{ref.end}"
        return f"{self.surah_name(ref.surah)} · {nums}"

    def is_valid(self, ref: VerseRef) -> bool:
        if not 1 <= ref.surah <= 114:
            return False
        n = self.surahs[ref.surah - 1]["ayat"]
        if not (1 <= ref.start <= ref.end <= n):
            return False
        if ref.is_partial:
            return ref.word_to <= len(self.ayah(ref.surah, ref.start).split(" "))
        return True

    def search(self, query: str, limit: int = 50) -> list[tuple[int, int]]:
        q = normalize(query)
        if len(q) < 2:
            return []
        if self._norm is None:
            self._norm = [(k, normalize(v)) for k, v in self.ayat.items()]
        return [k for k, v in self._norm if q in v][:limit]
