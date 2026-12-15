"""App state on disk: %APPDATA%\\Rasayel\\state.json (same shape as the Android file)."""
from __future__ import annotations

import contextlib
import json
import os
import random
import sys
import threading
import time
from datetime import datetime
from pathlib import Path

from rasayel.core import merge
from rasayel.core.quran import TEXT_VERSION, migrate_id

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


class _FileLock:
    """Cross-process lock on state.lock, so the tray and the manager window never write over
    each other's changes. Re-entrant inside one process (the file lock is taken once).
    If the lock can't be had in ~10 s, go on without it rather than freeze the app."""

    def __init__(self, path: Path):
        self.path = path
        self._local = threading.RLock()
        self._depth = 0
        self._fh = None

    def _acquire_file(self) -> None:
        try:
            fh = open(self.path, "a+b")
        except OSError:
            return
        deadline = time.monotonic() + 10
        while True:
            try:
                if os.name == "nt":
                    import msvcrt

                    fh.seek(0)
                    msvcrt.locking(fh.fileno(), msvcrt.LK_NBLCK, 1)
                else:
                    import fcntl

                    fcntl.flock(fh.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
                self._fh = fh
                return
            except OSError:
                if time.monotonic() > deadline:
                    fh.close()
                    return
                time.sleep(0.05)

    def _release_file(self) -> None:
        fh, self._fh = self._fh, None
        if fh is None:
            return
        try:
            if os.name == "nt":
                import msvcrt

                fh.seek(0)
                msvcrt.locking(fh.fileno(), msvcrt.LK_UNLCK, 1)
            else:
                import fcntl

                fcntl.flock(fh.fileno(), fcntl.LOCK_UN)
        except OSError:
            pass
        finally:
            fh.close()

    def __enter__(self):
        self._local.acquire()
        self._depth += 1
        if self._depth == 1:
            self._acquire_file()
        return self

    def __exit__(self, *exc):
        self._depth -= 1
        if self._depth == 0:
            self._release_file()
        self._local.release()


_locks: dict[Path, _FileLock] = {}
_locks_guard = threading.Lock()


def _lock_for(path: Path) -> _FileLock:
    with _locks_guard:
        return _locks.setdefault(path, _FileLock(path))


def _log(msg: str) -> None:
    """Same file as system.log_error (which can't be imported here: it needs winreg)."""
    with contextlib.suppress(OSError):
        with open(state_dir() / "rasayel.log", "a", encoding="utf-8") as f:
            f.write(f"{datetime.now():%Y-%m-%d %H:%M:%S}  {msg}\n")


def _replace(src: Path, dst: Path) -> None:
    """os.replace, retried: on Windows it fails (WinError 5/32) while another process
    (antivirus, indexer, the other half of the app) has the file open for a moment."""
    for i in range(20):
        try:
            os.replace(src, dst)
            return
        except PermissionError:
            if i == 19:
                raise
            time.sleep(0.05 * (i + 1))


class Store:
    def __init__(self):
        self.catalog = json.loads((data_dir() / "verses.json").read_text(encoding="utf-8"))
        self.path = state_dir() / "state.json"
        self.lock = _lock_for(self.path.with_suffix(".lock"))

    def mtime(self) -> float:
        return self.path.stat().st_mtime if self.path.exists() else 0.0

    def load(self) -> dict:
        with self.lock:
            return self._load()

    def _fresh(self) -> dict:
        user = merge.UserState()
        merge.mark_seen(self.catalog, user)  # first run: nothing counts as "new"
        st = {"user": user.to_dict(), "settings": dict(DEFAULT_SETTINGS), "bag": [],
              "last_fire": "", "last_verse": "", "text_version": TEXT_VERSION,
              "announced_catalog_version": self.catalog["catalog_version"]}
        self.save(st)
        return st

    def _load(self) -> dict:
        if not self.path.exists():
            return self._fresh()
        try:
            st = json.loads(self.path.read_text(encoding="utf-8"))
            if not isinstance(st, dict):
                raise ValueError("state.json is not an object")
            st["settings"] = {**DEFAULT_SETTINGS, **(st.get("settings") or {})}
            st.setdefault("user", merge.UserState().to_dict())
            merge.UserState.from_dict(st["user"])  # shape check
            st.setdefault("bag", [])
            st.setdefault("last_fire", "")
            st.setdefault("last_verse", "")
            if st.get("last_fire"):
                datetime.fromisoformat(st["last_fire"])
        except (ValueError, TypeError, AttributeError) as e:
            # Same as Android: a broken file must not stop the app. Keep it aside, start over.
            _log(f"state.json unreadable, starting fresh: {e!r}")
            with contextlib.suppress(OSError):
                _replace(self.path, self.path.with_suffix(".json.bad"))
            return self._fresh()
        if int(st.get("text_version", 1)) < TEXT_VERSION:
            _migrate_text(st)
        return st

    def save(self, st: dict) -> None:
        with self.lock:
            tmp = self.path.with_suffix(".tmp")
            tmp.write_text(json.dumps(st, ensure_ascii=False, indent=1), encoding="utf-8")
            _replace(tmp, self.path)

    @contextlib.contextmanager
    def edit(self):
        """Read-modify-write under the cross-process lock: `with store.edit() as st: ...`.
        Saved on a normal exit, not saved if the block raises."""
        with self.lock:
            st = self._load()
            yield st
            self.save(st)

    @staticmethod
    def user(st: dict) -> merge.UserState:
        return merge.UserState.from_dict(st["user"])

    @staticmethod
    def last_fire(st: dict) -> datetime | None:
        return datetime.fromisoformat(st["last_fire"]) if st.get("last_fire") else None

    def pick_next(self, st: dict, valid=None) -> str | None:
        """Shuffle bag: every active verse once before any repeats. `valid` (an id -> bool
        check against the Quran text) skips ids that point at nothing, as on Android."""
        active = merge.active_ids(self.catalog, self.user(st))
        if valid is not None:
            active = [v for v in active if valid(v)]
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


def _migrate_text(st: dict) -> None:
    """Saved word ids from before the basmala was dropped from ayah 1 counted it as 4 words."""
    def one(vid):
        return migrate_id(vid) if isinstance(vid, str) else None

    user = st["user"]
    custom = []
    for vid in user.get("custom", []):
        new = one(vid)
        if new and new not in custom:
            custom.append(new)
    user["custom"] = custom
    st["bag"] = [n for n in (one(v) for v in st.get("bag", [])) if n]
    st["last_verse"] = one(st.get("last_verse") or "") or ""
    st["text_version"] = TEXT_VERSION
