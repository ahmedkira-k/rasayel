"""Read-only access to the Tanzil text and surah names, plus search."""
from __future__ import annotations

import json
import re
from pathlib import Path

from .ids import VerseRef, parse

_DIACRITICS = re.compile("[ؐ-ًؚ-ٰٟۖ-ۭـ]")
_MAP = str.maketrans({"أ": "ا", "إ": "ا", "آ": "ا", "ٱ": "ا", "ى": "ي", "ة": "ه", "ؤ": "و", "ئ": "ي"})


def normalize(s: str) -> str:
    """Search form: no tashkeel, no tatweel, one shape for alef/yaa/taa marbuta."""
    return re.sub(r"\s+", " ", _DIACRITICS.sub("", s).translate(_MAP)).strip()


class Quran:
    def __init__(self, data_dir: Path):
        self.ayat: dict[tuple[int, int], str] = {}
        for line in (data_dir / "quran-simple.txt").read_text(encoding="utf-8").splitlines():
            if not line or line.startswith("#"):
                continue
            s, a, text = line.split("|", 2)
            self.ayat[(int(s), int(a))] = text.strip()
        self.surahs = json.loads((data_dir / "surahs.json").read_text(encoding="utf-8"))
        self._norm: list[tuple[tuple[int, int], str]] | None = None

    def surah_name(self, n: int) -> str:
        return self.surahs[n - 1]["name"]

    def ayah(self, s: int, a: int) -> str:
        return self.ayat[(s, a)]

    def text(self, ref: VerseRef | str) -> str:
        if isinstance(ref, str):
            ref = parse(ref)
        if ref.is_partial:
            words = self.ayah(ref.surah, ref.start).split(" ")
            return " ".join(words[ref.word_from - 1 : ref.word_to])
        if ref.end == ref.start:
            return self.ayah(ref.surah, ref.start)
        return " ".join(f"{self.ayah(ref.surah, a)} ﴿{a}﴾" for a in range(ref.start, ref.end + 1))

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
