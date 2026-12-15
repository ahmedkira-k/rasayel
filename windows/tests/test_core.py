import json
from datetime import datetime
from pathlib import Path

import pytest

from rasayel.core import merge
from rasayel.core.ids import parse
from rasayel.core.quran import normalize
from rasayel.core.schedule import Mulberry32, next_fire

DATA = Path(__file__).resolve().parents[2] / "data"
F = "%Y-%m-%dT%H:%M"


def test_ids_roundtrip():
    for vid in ["94:6", "65:2-3", "2:286#1-9"]:
        assert parse(vid).to_id() == vid
    for bad in ["94", "2:5-5", "2:5-3", "2:1#3-2", "x:1"]:
        with pytest.raises(ValueError):
            parse(bad)


def test_id_vectors():
    v = json.loads((DATA / "merge_tests.json").read_text(encoding="utf-8"))["ids"]
    for vid, canon in v["valid"].items():
        assert parse(vid).to_id() == canon
    for bad in v["invalid"]:
        with pytest.raises(ValueError):
            parse(bad)


def test_rng_vectors():
    v = json.loads((DATA / "schedule_tests.json").read_text())
    r = Mulberry32(v["rng_seed"])
    assert [r.next_u32() for _ in v["rng_first"]] == v["rng_first"]


def test_schedule_vectors():
    v = json.loads((DATA / "schedule_tests.json").read_text())
    for c in v["cases"]:
        last = datetime.strptime(c["last_fire"], F) if c["last_fire"] else None
        got = next_fire(datetime.strptime(c["now"], F), c["settings"], last)
        assert got.strftime(F) == c["expected"], c


def test_schedule_hand_checked():
    s = {"mode": "interval", "interval_minutes": 120, "quiet_enabled": True,
         "quiet_start": "23:00", "quiet_end": "07:00"}
    now = datetime(2026, 12, 9, 22, 30)
    # 21:00 + 2h = 23:00 -> inside quiet hours -> moved to 07:00 next day
    assert next_fire(now, s, datetime(2026, 12, 9, 21, 0)) == datetime(2026, 12, 10, 7, 0)
    # fixed: next slot after 10:18 is 15:30
    f = {"mode": "fixed", "fixed_times": ["21:00", "09:00", "15:30"]}
    assert next_fire(datetime(2026, 12, 9, 10, 18), f, None) == datetime(2026, 12, 9, 15, 30)
    assert next_fire(datetime(2026, 12, 9, 21, 0), f, None) == datetime(2026, 12, 10, 9, 0)


def test_random_times_keep_gap_and_window():
    from rasayel.core.schedule import random_times
    from datetime import date
    for day in range(1, 29):
        ts = random_times(date(2027, 2, day), "08:00", "22:00", 4, 45)
        assert all(8 * 60 <= t < 22 * 60 for t in ts)
        assert all(b - a >= 45 for a, b in zip(ts, ts[1:]))


def test_merge_vectors():
    v = json.loads((DATA / "merge_tests.json").read_text())
    cat = v["catalog"]
    for c in v["cases"]:
        s = merge.UserState.from_dict(c["state"])
        for op in c["ops"]:
            {"add": lambda: merge.add(cat, s, op[1]),
             "remove": lambda: merge.remove(cat, s, op[1]),
             "restore": lambda: merge.restore_defaults(s),
             "seen": lambda: merge.mark_seen(cat, s)}[op[0]]()
        assert s.to_dict() == c["expected_state"]
        assert merge.active_ids(cat, s) == c["expected_active"]
        assert merge.new_ids(cat, s) == c["expected_new"]


def test_merge_keeps_user_choice_across_update():
    v1 = {"catalog_version": 1, "verses": [{"id": "94:5-6", "added_in": 1}, {"id": "13:28", "added_in": 1}]}
    s = merge.UserState()
    merge.mark_seen(v1, s)
    merge.remove(v1, s, "13:28")
    merge.add(v1, s, "3:139")
    v2 = {"catalog_version": 2, "verses": v1["verses"] + [{"id": "39:53", "added_in": 2}]}
    assert merge.active_ids(v2, s) == ["94:5-6", "39:53", "3:139"]
    assert merge.new_ids(v2, s) == ["39:53"]


def test_normalize():
    assert normalize("فَإِنَّ مَعَ ٱلْعُسْرِ يُسْرًا") == "فان مع العسر يسرا"


def test_random_count_is_capped_by_quarter_hours():
    from datetime import date

    from rasayel.core.schedule import max_random_count, random_times
    assert max_random_count("10:00", "11:00") == 4
    assert max_random_count("10:00", "22:00") == 48
    assert max_random_count("22:00", "02:00") == 16
    ts = random_times(date(2026, 12, 9), "10:00", "11:00", 30, 45)
    assert len(ts) == 4 and all(600 <= t < 660 for t in ts) and len(set(ts)) == 4
    ts = random_times(date(2026, 12, 9), "10:00", "22:00", 48, 45)
    assert len(ts) == 48 and all(b > a for a, b in zip(ts, ts[1:]))


def test_text_vectors():
    from rasayel.core.quran import display, is_mark, migrate_id, strip_basmala
    v = json.loads((DATA / "text_tests.json").read_text(encoding="utf-8"))
    for c in v["basmala_strip"]:
        assert strip_basmala(c["surah"], c["ayah"], c["text"]) == c["expected"], c
    for old, new in v["migrate_ids"].items():
        assert migrate_id(old) == new, old
    for w, mark in v["marks"].items():
        assert is_mark(w) == mark, w
    for c in v["display"]:
        assert display(c["text"]) == c["expected"], c


def test_rub_mark_hidden_in_text_but_counted_in_word_ids():
    from rasayel.core.quran import RUB_MARK, Quran
    q = Quran(DATA)
    assert q.ayah(15, 49).split(" ")[0] == RUB_MARK  # loaded text keeps it
    assert RUB_MARK not in q.text("15:49") and RUB_MARK not in q.text("15:49#1-3")
    assert q.text("15:49#2-3") == q.text("15:49#1-3")  # word 1 is the mark
    assert RUB_MARK not in q.text("39:52-53")
    assert len(q.ayah(15, 49).split(" ")) == len(q.text("15:49").split(" ")) + 1


def test_quran_drops_basmala_from_ayah_1():
    from rasayel.core.quran import Quran
    q = Quran(DATA)
    raw = {}
    for line in (DATA / "quran-simple.txt").read_text(encoding="utf-8").splitlines():
        if line and not line.startswith("#"):
            s, a, t = line.split("|", 2)
            if a == "1":
                raw[int(s)] = t.strip()
    assert q.ayah(1, 1) == raw[1] and q.ayah(9, 1) == raw[9]
    for s in range(1, 115):
        if s in (1, 9):
            continue
        assert normalize(raw[s].split(" ")[0]) == "بسم", s  # every other surah has it in the file
        assert normalize(q.ayah(s, 1).split(" ")[0]) != "بسم", s
        assert raw[s].endswith(q.ayah(s, 1)) and len(q.ayah(s, 1).split(" ")) == len(raw[s].split(" ")) - 4
    assert normalize(q.text("112:1")) == "قل هو الله احد"
    assert q.is_valid(parse("112:1#1-4")) and not q.is_valid(parse("112:1#1-5"))


def _store(tmp_path, monkeypatch):
    monkeypatch.setenv("APPDATA", str(tmp_path))
    from rasayel.app.store import Store
    return Store()


def test_corrupt_state_starts_fresh(tmp_path, monkeypatch):
    st = _store(tmp_path, monkeypatch)
    st.path.write_text("{not json", encoding="utf-8")
    s = st.load()
    assert s["bag"] == [] and s["settings"]["mode"] == "interval"
    assert (tmp_path / "Rasayel" / "state.json.bad").read_text(encoding="utf-8") == "{not json"
    st.path.write_text('{"user": "x"}', encoding="utf-8")  # valid JSON, wrong shape
    assert st.load()["user"]["custom"] == []
    st.path.write_text('{"last_fire": "yesterday"}', encoding="utf-8")
    assert st.load()["last_fire"] == ""


def test_old_state_word_ids_are_moved_past_basmala(tmp_path, monkeypatch):
    st = _store(tmp_path, monkeypatch)
    st.path.write_text(json.dumps({
        "user": {"seen_catalog_version": 1, "disabled_defaults": [],
                 "custom": ["112:1#5-8", "112:1#1-4", "2:255", "1:1#1-4", "112:1#1-4"]},
        "bag": ["112:1#5-8", "112:1#2-3"], "last_verse": "112:1#5-8"}), encoding="utf-8")
    s = st.load()
    assert s["user"]["custom"] == ["112:1#1-4", "2:255", "1:1#1-4"]
    assert s["bag"] == ["112:1#1-4"] and s["last_verse"] == "112:1#1-4" and s["text_version"] == 2
    with st.edit() as s:
        pass
    assert st.load()["user"]["custom"] == ["112:1#1-4", "2:255", "1:1#1-4"]  # not shifted twice


def test_pick_next_skips_ids_that_point_at_nothing(tmp_path, monkeypatch):
    st = _store(tmp_path, monkeypatch)
    s = st.load()
    s["user"]["custom"] = ["115:1"]
    s["user"]["disabled_defaults"] = [v["id"] for v in st.catalog["verses"]]
    assert st.pick_next(s, valid=lambda v: v != "115:1") is None
