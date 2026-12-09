"""Entry point.

    rasayel                 tray icon + notifications (one instance only)
    rasayel --manage        the verses & settings window
    rasayel --manage --verse 2:286#1-9   open on one verse (from a toast click)
"""
import sys


def main() -> None:
    args = sys.argv[1:]
    if "--selftest" in args:  # used by CI on the built .exe: every import + the data load
        from datetime import datetime

        from rasayel.app import manager, system, tray  # noqa: F401
        from rasayel.app.store import Store, data_dir
        from rasayel.core.quran import Quran
        from rasayel.core.schedule import next_fire

        q = Quran(data_dir())
        st = Store()
        assert len(q.ayat) == 6236 and st.catalog["verses"]
        assert manager._html().count("__FONT__") == 0
        next_fire(datetime.now(), {"mode": "random"}, None)
        sys.exit(0)
    if "--manage" in args:
        from rasayel.app import manager

        focus = None
        if "--verse" in args:
            focus = "v:" + args[args.index("--verse") + 1]
        manager.run(focus)
        return

    from rasayel.app import system
    from rasayel.app.tray import TrayApp

    if system.already_running():
        system.open_manager()
        return
    TrayApp().run()


if __name__ == "__main__":
    main()
