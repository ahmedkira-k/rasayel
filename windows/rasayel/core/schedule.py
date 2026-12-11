"""When does the next notification fire?

One pure function, `next_fire`, ported line for line to Kotlin
(android/.../core/Schedule.kt). Both are checked against data/schedule_tests.json.
All times are local wall-clock, minute precision.
"""
from __future__ import annotations

from datetime import date, datetime, time, timedelta

MASK = 0xFFFFFFFF


class Mulberry32:
    """Tiny PRNG with 32-bit integer output, identical in Kotlin."""

    def __init__(self, seed: int):
        self.a = seed & MASK

    def next_u32(self) -> int:
        self.a = (self.a + 0x6D2B79F5) & MASK
        t = self.a
        t = ((t ^ (t >> 15)) * (t | 1)) & MASK
        t = (t ^ ((t + (((t ^ (t >> 7)) * (t | 61)) & MASK)) & MASK)) & MASK
        return (t ^ (t >> 14)) & MASK


def hm(s: str) -> int:
    h, m = s.split(":")
    return int(h) * 60 + int(m)


def _at(d: date, minutes: int) -> datetime:
    return datetime.combine(d, time()) + timedelta(minutes=minutes)


def window_minutes(start: str, end: str) -> int:
    s, e = hm(start), hm(end)
    return e - s if e > s else e + 24 * 60 - s


def max_random_count(start: str, end: str) -> int:
    """At most one message per quarter hour of the window (10:00-11:00 -> 4)."""
    return max(1, window_minutes(start, end) // 15)


def random_times(d: date, start: str, end: str, count: int, min_gap: int) -> list[int]:
    """Minutes-of-day for `count` random times in [start, end), spread out (min_gap apart when there's room)."""
    s, e = hm(start), hm(end)
    if e <= s:
        e += 24 * 60
    count = max(1, min(count, max_random_count(start, end)))
    seg = (e - s) // count
    gap = min(min_gap, seg // 2)  # many times in a short window: shrink the gap, keep some randomness
    rng = Mulberry32(d.year * 10000 + d.month * 100 + d.day)
    out = []
    for i in range(count):
        room = seg - gap
        off = rng.next_u32() % room if room > 0 else 0
        out.append(s + i * seg + off)
    return out


def _in_quiet(t: datetime, qs: int, qe: int) -> bool:
    m = t.hour * 60 + t.minute
    if qs == qe:
        return False
    if qs < qe:
        return qs <= m < qe
    return m >= qs or m < qe


def _quiet_end_after(t: datetime, qe: int) -> datetime:
    cand = _at(t.date(), qe)
    return cand if cand > t else cand + timedelta(days=1)


def next_fire(now: datetime, settings: dict, last_fire: datetime | None) -> datetime:
    now = now.replace(second=0, microsecond=0)
    mode = settings.get("mode", "interval")

    if mode == "fixed":
        times = sorted(hm(x) for x in settings.get("fixed_times", ["09:00"]))
        for day in (0, 1):
            d = now.date() + timedelta(days=day)
            for m in times:
                t = _at(d, m)
                if t > now:
                    return t
        raise AssertionError("unreachable")

    if mode == "random":
        args = (
            settings.get("random_start", "09:00"),
            settings.get("random_end", "21:00"),
            int(settings.get("random_count", 3)),
            int(settings.get("random_min_gap", 45)),
        )
        for day in (-1, 0, 1, 2):  # a window that wraps midnight spills into the next day
            d = now.date() + timedelta(days=day)
            for m in random_times(d, *args):
                t = _at(d, m)
                if t > now:
                    return t
        raise AssertionError("unreachable")

    # interval
    step = timedelta(minutes=max(1, int(settings.get("interval_minutes", 120))))
    if last_fire is None:
        t = now + step
    else:
        lf = last_fire.replace(second=0, microsecond=0)
        if lf > now:  # clock was moved back: count from now, not from "the future"
            lf = now
        t = lf + step
        if t <= now:  # missed while asleep/off: fire once soon, not a burst
            t = now + timedelta(minutes=1)
    if settings.get("quiet_enabled", True):
        qs, qe = hm(settings.get("quiet_start", "23:00")), hm(settings.get("quiet_end", "07:00"))
        if _in_quiet(t, qs, qe):
            t = _quiet_end_after(t, qe)
    return t
