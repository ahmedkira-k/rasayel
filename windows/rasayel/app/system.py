"""Windows-only bits: toast, start with Windows, single instance."""
from __future__ import annotations

import ctypes
import subprocess
import sys
import winreg

APP_NAME = "Rasayel"
RUN_KEY = r"Software\Microsoft\Windows\CurrentVersion\Run"

_mutex = None


def already_running() -> bool:
    global _mutex
    _mutex = ctypes.windll.kernel32.CreateMutexW(None, False, "Local\\RasayelTray")
    return ctypes.windll.kernel32.GetLastError() == 183  # ERROR_ALREADY_EXISTS


def self_command(*args: str) -> list[str]:
    if getattr(sys, "frozen", False):
        return [sys.executable, *args]
    # Running from source: prefer pythonw.exe so no console window pops up (at login, for the manager).
    from pathlib import Path
    exe = Path(sys.executable)
    pyw = exe.with_name("pythonw.exe")
    return [str(pyw if pyw.exists() else exe), "-m", "rasayel", *args]


def open_manager(*args: str) -> None:
    subprocess.Popen(self_command("--manage", *args), close_fds=True)


def startup_enabled() -> bool:
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY) as k:
            winreg.QueryValueEx(k, APP_NAME)
            return True
    except OSError:
        return False


def set_startup(on: bool) -> None:
    with winreg.OpenKey(winreg.HKEY_CURRENT_USER, RUN_KEY, 0, winreg.KEY_SET_VALUE) as k:
        if on:
            cmd = " ".join(f'"{p}"' for p in self_command())
            winreg.SetValueEx(k, APP_NAME, 0, winreg.REG_SZ, cmd)
        else:
            try:
                winreg.DeleteValue(k, APP_NAME)
            except OSError:
                pass


# ---------------------------------------------------------------- log file

def log_error(msg: str) -> None:
    """Append to %APPDATA%\\Rasayel\\rasayel.log (a windowed .exe has no console)."""
    try:
        from datetime import datetime

        from rasayel.app.store import state_dir
        f = state_dir() / "rasayel.log"
        if f.exists() and f.stat().st_size > 200_000:
            f.write_text("", encoding="utf-8")
        with f.open("a", encoding="utf-8") as fh:
            fh.write(f"{datetime.now():%Y-%m-%d %H:%M:%S}  {msg}\n")
    except Exception:
        pass


# ---------------------------------------------------------------- toasts
# WinRT toasts must be raised from a thread that initialised the Windows Runtime.
# The tray menu runs on pystray's thread and the clock on its own, so every toast
# goes through one worker thread that does that once.

import queue
import threading
import traceback

_jobs: "queue.Queue[tuple[str, str, object]]" = queue.Queue()
_worker: threading.Thread | None = None


def _toast_worker() -> None:
    try:
        ctypes.windll.combase.RoInitialize(1)  # RO_INIT_MULTITHREADED; harmless if already done
    except Exception:
        pass
    from windows_toasts import Toast, WindowsToaster

    toaster = WindowsToaster("رسايل")
    while True:
        title, body, on_click = _jobs.get()
        try:
            t = Toast()
            t.text_fields = [title, body]
            if on_click:
                t.on_activated = lambda _args, cb=on_click: cb()
            toaster.show_toast(t)
        except Exception:
            log_error("toast failed:\n" + traceback.format_exc())


def toast(title: str, body: str, on_click=None) -> None:
    global _worker
    if _worker is None or not _worker.is_alive():
        _worker = threading.Thread(target=_toast_worker, name="toasts", daemon=True)
        _worker.start()
    _jobs.put((title, body, on_click))
