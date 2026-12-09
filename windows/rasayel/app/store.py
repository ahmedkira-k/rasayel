"""App state on disk: %APPDATA%\\Rasayel\\state.json (same shape as the Android file)."""
from __future__ import annotations

import json
import os
import random
import sys
from datetime import datetime
from pathlib import Path

from rasayel.core import merge

DEFAULT_SETTINGS = {
    "mode": "interval",
    "interval_minutes": 120,
    "quiet_enabled": True,
    "quiet_start": "23:00",
    "quiet_end": "07:00",
    "fixed_times": ["09:00", "15:00", "21:00"],
    "random_start": "09:00",
    "random_end": "21:00",
    "random_count": 3,
    "random_min_gap": 45,
    "theme": "system",  # system | light | dark
    "active": True,  # master on/off
}


def data_dir() -> Path:
    if getattr(sys, "frozen", False):  # PyInstaller bundle
        return Path(sys._MEIPASS) / "data"  # type: ignore[attr-defined]
    return Path(__file__).resolve().parents[3] / "data"


def state_dir() -> Path:
    d = Path(os.environ.get("APPDATA", Path.home())) / "Rasayel"
    d.mkdir(parents=True, exist_ok=True)
    return d


class Store:
    def __init__(self):
        self.catalog = json.loads((data_dir() / "verses.json").read_text(encoding="utf-8"))
        self.path = state_dir() / "state.json"

    def mtime(self) -> float:
        return self.path.stat().st_mtime if self.path.exists() else 0.0

    def load(self) -> dict:
        if not self.path.exists():
            user = merge.UserState()
            merge.mark_seen(self.catalog, user)  # first run: nothing counts as "new"
            st = {"user": user.to_dict(), "settings": dict(DEFAULT_SETTINGS), "bag": [],
                  "last_fire": "", "last_verse": ""}
            self.save(st)
            return st
        st = json.loads(self.path.read_text(encoding="utf-8"))
        st["settings"] = {**DEFAULT_SETTINGS, **st.get("settings", {})}
        st.setdefault("user", merge.UserState().to_dict())
        st.setdefault("bag", [])
        st.setdefault("last_fire", "")
        st.setdefault("last_verse", "")
        return st

    def save(self, st: dict) -> None:
        tmp = self.path.with_suffix(".tmp")
        tmp.write_text(json.dumps(st, ensure_ascii=False, indent=1), encoding="utf-8")
        os.replace(tmp, self.path)

    @staticmethod
    def user(st: dict) -> merge.UserState:
        return merge.UserState.from_dict(st["user"])

    @staticmethod
    def last_fire(st: dict) -> datetime | None:
        return datetime.fromisoformat(st["last_fire"]) if st.get("last_fire") else None

    def pick_next(self, st: dict) -> str | None:
        """Shuffle bag: every active verse once before any repeats."""
        active = merge.active_ids(self.catalog, self.user(st))
        if not active:
            return None
        bag = [v for v in st["bag"] if v in set(active)]
        if not bag:
            bag = random.sample(active, len(active))
            if len(bag) > 1 and bag[0] == st.get("last_verse"):
                bag.append(bag.pop(0))
        vid = bag.pop(0)
        st["bag"] = bag
        st["last_verse"] = vid
        return vid
