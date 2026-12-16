The app's own code is licensed under GPL-3.0 (see LICENSE). The Quran text and the font below
keep their own licenses and are not covered by it.

# Quran text

The Quran text in `data/quran-simple.txt` is from the **Tanzil Project** — https://tanzil.net

It is used verbatim, as Tanzil's license requires: the text is not changed in any way,
the license block at the end of the file is kept, and the source is credited here and in
the app. `tools/fetch_quran.py` downloads it and CI checks its checksum on every build,
so no one can edit it by hand.

The file puts the basmala at the start of ayah 1 of every surah except al-Fatiha (where it is
ayah 1) and at-Tawbah. When the apps load the text they don't show that basmala as part of
ayah 1, since it isn't part of the ayah. The apps also don't show the rub el hizb sign (۞),
which the file puts in front of some ayat as a separate mark. Nothing else is left out or
changed, and the file itself stays exactly as Tanzil ships it. The app's credit line says so.

Tanzil Quran Text — Copyright (C) Tanzil Project. License: Creative Commons
Attribution 3.0. See the header/footer of the text file for the full terms.

# Font

Quran text is shown in **Amiri Quran** (`data/fonts/amiri_quran.ttf`), © The Amiri Project Authors,
SIL Open Font License 1.1 — see `data/fonts/OFL.txt`. Converted from the `@fontsource/amiri-quran` package (Arabic subset).
