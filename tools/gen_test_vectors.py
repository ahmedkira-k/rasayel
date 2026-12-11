"""Write data/schedule_tests.json and data/merge_tests.json.

The Python core is the reference; the Kotlin tests read the same files, so the
two apps can't drift apart. Re-run after changing the rules on purpose, then
check the diff by eye.
"""
import json
import sys
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "windows"))

from rasayel.core import merge  # noqa: E402
from rasayel.core.ids import parse  # noqa: E402
from rasayel.core.schedule import Mulberry32, next_fire  # noqa: E402

F = "%Y-%m-%dT%H:%M"


def sched_cases():
    S = [
        {"mode": "interval", "interval_minutes": 120, "quiet_enabled": True, "quiet_start": "23:00", "quiet_end": "07:00"},
        {"mode": "interval", "interval_minutes": 45, "quiet_enabled": False},
        {"mode": "interval", "interval_minutes": 1, "quiet_enabled": True, "quiet_start": "00:00", "quiet_end": "06:00"},
        {"mode": "interval", "interval_minutes": 180, "quiet_enabled": True, "quiet_start": "13:00", "quiet_end": "15:00"},
        {"mode": "fixed", "fixed_times": ["21:00", "09:00", "15:30"]},
        {"mode": "random", "random_start": "08:00", "random_end": "22:00", "random_count": 4, "random_min_gap": 45},
        {"mode": "random", "random_start": "20:00", "random_end": "02:00", "random_count": 3, "random_min_gap": 30},
        {"mode": "random", "random_start": "10:00", "random_end": "11:00", "random_count": 4, "random_min_gap": 45},
        {"mode": "random", "random_start": "10:00", "random_end": "22:00", "random_count": 48, "random_min_gap": 45},
        {"mode": "random", "random_start": "10:00", "random_end": "11:00", "random_count": 30, "random_min_gap": 45},
    ]
    nows = ["2026-12-09T10:18", "2026-12-09T22:30", "2026-12-31T23:59", "2027-02-28T06:59", "2026-12-10T00:30"]
    # the last two are after some of the "nows": the clock was moved back since the last message
    lasts = [None, "2026-12-09T09:00", "2026-12-08T20:00", "2026-12-09T22:00", "2026-12-11T09:00"]
    for s in S:
        for n in nows:
            for l in (lasts if s["mode"] == "interval" else [None]):
                exp = next_fire(datetime.strptime(n, F), s, datetime.strptime(l, F) if l else None)
                yield {"settings": s, "now": n, "last_fire": l, "expected": exp.strftime(F)}


def merge_cases():
    cat = {"catalog_version": 3, "verses": [
        {"id": "94:5-6", "added_in": 1}, {"id": "13:28", "added_in": 1},
        {"id": "2:286#1-9", "added_in": 2}, {"id": "39:53", "added_in": 3}]}
    states = [
        {"seen_catalog_version": 0, "disabled_defaults": [], "custom": []},
        {"seen_catalog_version": 2, "disabled_defaults": ["13:28"], "custom": ["2:152"]},
        {"seen_catalog_version": 3, "disabled_defaults": ["2:286#1-9", "1:1"], "custom": ["94:5-6", "3:139"]},
    ]
    ops_list = [[], [["remove", "94:5-6"], ["remove", "2:152"], ["add", "50:16"]],
                [["add", "13:28"], ["restore"], ["seen"]]]
    for st in states:
        for ops in ops_list:
            s = merge.UserState.from_dict(st)
            for op in ops:
                if op[0] == "add":
                    merge.add(cat, s, op[1])
                elif op[0] == "remove":
                    merge.remove(cat, s, op[1])
                elif op[0] == "restore":
                    merge.restore_defaults(s)
                elif op[0] == "seen":
                    merge.mark_seen(cat, s)
            yield {"state": st, "ops": ops, "expected_state": s.to_dict(),
                   "expected_active": merge.active_ids(cat, s), "expected_new": merge.new_ids(cat, s)}
    return


def rng_cases():
    r = Mulberry32(20261209)
    return [r.next_u32() for _ in range(8)]


def id_cases():
    """Ids both apps must accept or refuse the same way (non-ASCII digits are refused)."""
    valid = ["94:6", "65:2-3", "2:286#1-9", " 13:28 "]
    return {"valid": {v: parse(v).to_id() for v in valid},
            "invalid": ["٩٤:٦", "94:٦", "94:6-6", "94:6-5", "2:286#0-3", "2:286#5-4", "1234:1", "94", ""]}


def main():
    cat = {"catalog_version": 3, "verses": [
        {"id": "94:5-6", "added_in": 1}, {"id": "13:28", "added_in": 1},
        {"id": "2:286#1-9", "added_in": 2}, {"id": "39:53", "added_in": 3}]}
    (ROOT / "data/merge_tests.json").write_text(json.dumps(
        {"catalog": cat, "cases": list(merge_cases()), "ids": id_cases()}, ensure_ascii=False, indent=1) + "\n")
    (ROOT / "data/schedule_tests.json").write_text(json.dumps(
        {"rng_seed": 20261209, "rng_first": rng_cases(), "cases": list(sched_cases())}, indent=1) + "\n")
    print("written")


if __name__ == "__main__":
    main()
