"""Verse ids.

Formats (all numbers 1-based):
    "94:6"        one whole ayah
    "65:2-3"      a run of whole ayat in one surah
    "2:286#1-9"   words 1..9 (inclusive) of one ayah, words split on spaces of the Tanzil text
"""
from __future__ import annotations

import re
from dataclasses import dataclass

_ID = re.compile(r"^([0-9]{1,3}):([0-9]{1,3})(?:-([0-9]{1,3})|#([0-9]{1,3})-([0-9]{1,3}))?$")  # ASCII digits only


@dataclass(frozen=True)
class VerseRef:
    surah: int
    start: int
    end: int
    word_from: int | None = None
    word_to: int | None = None

    @property
    def is_partial(self) -> bool:
        return self.word_from is not None

    def to_id(self) -> str:
        if self.is_partial:
            return f"{self.surah}:{self.start}#{self.word_from}-{self.word_to}"
        if self.end != self.start:
            return f"{self.surah}:{self.start}-{self.end}"
        return f"{self.surah}:{self.start}"


def parse(verse_id: str) -> VerseRef:
    m = _ID.match(verse_id.strip())
    if not m:
        raise ValueError(f"bad verse id: {verse_id!r}")
    surah, start = int(m.group(1)), int(m.group(2))
    if m.group(3):
        end = int(m.group(3))
        if end <= start:
            raise ValueError(f"bad range in {verse_id!r}")
        return VerseRef(surah, start, end)
    if m.group(4):
        wf, wt = int(m.group(4)), int(m.group(5))
        if wf < 1 or wt < wf:
            raise ValueError(f"bad word range in {verse_id!r}")
        return VerseRef(surah, start, start, wf, wt)
    return VerseRef(surah, start, start)
