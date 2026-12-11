"""The tray icon and the clock that fires notifications."""
from __future__ import annotations

import threading
import time
import traceback
from datetime import datetime

import pystray
from PIL import Image, ImageDraw

from rasayel.app import system
from rasayel.app.store import Store, data_dir
from rasayel.core import merge
from rasayel.core.quran import Quran
from rasayel.core.schedule import next_fire


def _icon_image() -> Image.Image:
    img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    d.rounded_rectangle((2, 2, 62, 62), 14, fill=(31, 111, 84))
    d.polygon([(14, 26), (32, 14), (50, 26), (50, 50), (14, 50)], fill="white")
    d.polygon([(14, 26), (32, 38), (50, 26), (50, 29), (32, 41), (14, 29)], fill=(31, 111, 84))
    d.ellipse((29, 19, 35, 25), fill=(232, 199, 122))
    return img


class TrayApp:
    def __init__(self):
        self.store = Store()
        self.quran = Quran(data_dir())
        self.lock = threading.Lock()
        self.stop = threading.Event()
        self.icon = pystray.Icon("rasayel", _icon_image(), "رسايل", self._menu())

    def _menu(self):
        return pystray.Menu(
            pystray.MenuItem("الرسايل شغّالة", self._toggle_active, checked=lambda _i: self._active()),
            pystray.MenuItem("آية دلوقتي", lambda: self.fire("بإيدك: "), default=True),
            pystray.MenuItem("إدارة الآيات والإعدادات…", lambda: system.open_manager()),
            pystray.MenuItem("تشغيل مع الويندوز", self._toggle_startup,
                             checked=lambda _i: system.startup_enabled()),
            pystray.Menu.SEPARATOR,
            pystray.MenuItem("خروج", self._quit),
        )

    def _active(self) -> bool:
        return bool(self.store.load()["settings"].get("active", True))

    def _toggle_active(self, _icon, _item):
        with self.lock:
            st = self.store.load()
            on = not st["settings"].get("active", True)
            st["settings"]["active"] = on
            if on:  # count the interval from now
                st["last_fire"] = datetime.now().isoformat(timespec="minutes")
            self.store.save(st)

    def _toggle_startup(self, _icon, _item):
        system.set_startup(not system.startup_enabled())

    def _quit(self, icon, _item):
        self.stop.set()
        icon.stop()

    @staticmethod
    def _log(st: dict, line: str) -> None:
        st.setdefault("log", []).insert(0, f"{datetime.now():%H:%M:%S}  {line}")
        del st["log"][20:]

    def fire(self, why: str = "") -> None:
        with self.lock:
            st = self.store.load()
            vid = self.store.pick_next(st)
            st["last_fire"] = datetime.now().replace(second=0, microsecond=0).isoformat(timespec="minutes")
            self._log(st, f"{why}نوتفكيشن · {vid}" if vid else "مفيش آيات شغالة")
            self.store.save(st)
        if vid:
            system.toast(self.quran.label(vid), self.quran.text(vid),
                         on_click=lambda: system.open_manager("--verse", vid))

    def _announce_new(self) -> None:
        st = self.store.load()
        fresh = merge.new_ids(self.store.catalog, Store.user(st))
        if fresh:  # stays until the user opens the manager (which marks them seen)
            system.toast(f"اتضافت {len(fresh)} آيات جديدة وشغالة",
                         "لو مش عايز أي واحدة منهم، ادخل شيلها.",
                         on_click=lambda: system.open_manager("--new"))

    def _plan(self) -> datetime:
        st = self.store.load()
        return next_fire(datetime.now(), st["settings"], Store.last_fire(st))

    def _clock(self) -> None:
        """Same rule as the Android alarm: book one time, fire, book the next.
        Checks the wall clock every 10 s, so sleep/hibernate can't lose a slot,
        and a slot missed while the PC was off fires once, not as a burst.
        Never dies: any error is written to rasayel.log and the loop goes on."""
        try:
            self._announce_new()
        except Exception:
            system.log_error("announce:\n" + traceback.format_exc())
        seen_mtime, due = 0.0, None
        while True:
            try:
                st = self.store.load()
                if self.store.mtime() != seen_mtime or due is None:  # settings changed in the window
                    due = next_fire(datetime.now(), st["settings"], Store.last_fire(st))
                    seen_mtime = self.store.mtime()
                if st["settings"].get("active", True) and datetime.now() >= due:
                    self.fire()
                    st = self.store.load()
                    due = next_fire(datetime.now(), st["settings"], Store.last_fire(st))
                    with self.lock:
                        self._log(st, f"الجاية {due:%H:%M}")
                        self.store.save(st)
                    seen_mtime = self.store.mtime()
            except Exception:
                system.log_error("clock:\n" + traceback.format_exc())
                due = None
            if self.stop.wait(10):
                return

    def run(self) -> None:
        threading.Thread(target=self._clock, daemon=True).start()
        self.icon.run()
        time.sleep(0.2)
