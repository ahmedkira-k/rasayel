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


_toaster = None


def toast(title: str, body: str, on_click=None) -> None:
    global _toaster
    from windows_toasts import Toast, WindowsToaster

    if _toaster is None:
        _toaster = WindowsToaster("رسايل")
    t = Toast()
    t.text_fields = [title, body]
    if on_click:
        t.on_activated = lambda _args: on_click()
    _toaster.show_toast(t)
