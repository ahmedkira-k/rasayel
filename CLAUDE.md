# CLAUDE.md — Rasayel (رسايل)

Context for anyone (human or Claude) working in this repo. Read it before changing anything.

## What this is

Rasayel shows short Quran verses as reminders, on a schedule the user picks.
Two apps share one data folder and one set of rules:

- **Android** (`android/`): Kotlin + Jetpack Compose, minSdk 26, targetSdk/compileSdk 36.
  applicationId `app.rasayel` (**final, never change it**); Kotlin package/namespace
  `io.github.ahmedkirak.rasayel`. Debug builds are a separate app, `app.rasayel.debug`.
- **Windows** (`windows/`): Python 3.11+ tray app (pystray, windows-toasts, pywebview),
  packaged with PyInstaller into `Rasayel.exe`.

Product rules (see `ROADMAP.md`): fully **offline, no ads, no accounts, no tracking,
no analytics**. The Android manifest has **no INTERNET permission on purpose**. Don't add a
dependency, permission or feature that breaks this without Ahmed asking for it — the privacy
page and the Play Data safety answers promise it.

## Who you're working for

- The owner is Ahmed Kira. He talks in Egyptian Arabic; user-facing docs in this repo
  (`README.md`, `ROADMAP.md`, `store/*.md`) and the app's UI text are in Egyptian Arabic.
  Code, comments and commit messages are in English.
- He usually works **from his phone, with no laptop**. Anything he has to do should be doable
  on github.com from a phone (merge a PR, run a workflow from the Actions tab, make a release).
- **Every change goes through a branch + PR. He merges.** Never push to `main`.
- Cloud Claude sessions can push **branches only, not tags**. Don't plan around pushing a tag:
  use the `release` workflow's "Run workflow" (it makes the tag itself), or ask him.

## Repo layout

| Path | What |
| --- | --- |
| `data/verses.json` | Default verse list + `catalog_version`. Ids: `94:6`, `65:2-3` (run of ayat), `2:286#1-9` (words 1–9 of one ayah) |
| `data/quran-simple.txt`, `data/quran.sha256` | Tanzil Quran text, verbatim, checksum-locked (see below) |
| `data/surahs.json` | Surah names + ayah counts |
| `data/fonts/amiri_quran.ttf` | Amiri Quran font (OFL, `data/fonts/OFL.txt`) |
| `data/schedule_tests.json`, `data/merge_tests.json` | Shared test vectors for both apps |
| `android/app/src/main/java/.../core/Core.kt` | Pure logic (ids, catalog merge, schedule, Arabic search normalisation), no Android imports |
| `android/.../Alarms.kt` | Alarm booking, receivers, delivery (notification / pop-up), retries |
| `android/.../Data.kt` | Quran text loading, `state.json` store, shuffle bag |
| `android/.../MainActivity.kt` | All Compose UI (RTL forced) |
| `android/.../Popup.kt` | Overlay pop-up (SYSTEM_ALERT_WINDOW) |
| `android/.../VerseWidget.kt` | Home screen widget (RemoteViews; the verse is drawn to a bitmap because launchers ignore app fonts). Picker image: `tools/make_widget_preview.py` |
| `CHANGELOG.md` | What's new per version, and **which version is on Google Play now** (top of the file). Add user-visible changes under «الجاية» in the same PR; move the mark after each Play upload |
| `android/.../ShareCard.kt`, `ShareArt.kt` | "Share verse as image": styles are drawn in code (Canvas), no image assets |
| `android/app/src/test` | JVM unit tests (read `data/*_tests.json`) |
| `android/app/src/androidTest` | On-device tests (emulator in CI, Firebase Test Lab) |
| `windows/rasayel/core/` | Python reference implementation of the same logic |
| `windows/rasayel/app/` | Tray, store (`%APPDATA%\Rasayel\state.json`, same shape as Android), windows |
| `tools/` | `fetch_quran.py`, `validate_data.py`, `gen_test_vectors.py`, `make_store_art.py` |
| `docs/` | The app's small website (`index.html`, `privacy.html`, `style.css`, `motion.js`, `fonts.css` + `fonts/`, `img/`), served by GitHub Pages from `main` `/docs` at https://rasayel.ahmedkira.dev (`docs/CNAME`; DNS CNAME `rasayel` → `ahmedkira-k.github.io` on Hostinger). Plain HTML/CSS/JS, self-hosted fonts, no external requests or trackers. Scripts: a small inline light/dark switch (light by default, choice kept in the browser's localStorage), the screenshot arrows, and `motion.js` (scroll reveals and the story timeline; no libraries, sends nothing, respects reduced motion; bump its `?v=` too when changed). When you change `style.css`, bump the `?v=` on its `<link>` in every page, or phones keep the old cached file. The privacy URL is in the app (`ui/Credits.kt`), Play Console and `store/PLAY_CONSOLE.md`: keep them the same |
| `store/` | Play Console answers (`PLAY_CONSOLE.md`), closed-test plan (`CLOSED_TEST.md`), verse list review |
| `fastlane/metadata/android/{ar,en-US}/` | Store listing text, icon, feature graphic, phone screenshots |
| `.github/workflows/`, `.github/scripts/` | All builds and tests |

## Two implementations, one set of rules

The Python core (`windows/rasayel/core`) is the **reference**. `Core.kt` is a line-for-line port.
Both are tested against the same vectors in `data/*_tests.json`, so they can't drift. Their
behaviour must stay identical: a fix in one core goes into the other in the same PR.

If you change schedule or merge rules: change Python first, run
`python tools/gen_test_vectors.py`, check the JSON diff by eye, then port to `Core.kt` and make
both test suites pass. Never hand-edit the vector files to make a test pass.

## Quran text: exact, always

- `data/quran-simple.txt` is Tanzil's text, used **verbatim** as its license (CC BY 3.0) requires.
  Never edit, reformat, re-encode or "fix" it, and keep its license block (the Tanzil footer at
  the end of the file). `.gitattributes`
  marks it `-text` so line endings never change.
- `tools/validate_data.py` (run by every workflow before building) checks the SHA-256 in
  `data/quran.sha256`, ayah counts per surah (6236 total), and that every id in `verses.json`
  points at real ayat/words. A checksum failure means someone changed the text: revert it.
- Verse text shown in the app, notifications, pop-ups and share images must come from this file,
  never typed by hand or generated. Don't let an AI "write out" a verse anywhere in the code,
  store listing or docs: quote by id and load the text.
- Any display cleanup (for example, not showing a basmala that the text puts at the start of
  ayah 1) must happen in code at load or display time, never in the file.
- The rub el hizb sign `۞` (a separate token in front of some ayat) is never shown: `text()` in
  both cores runs `display()` / `QuranText.display`, and word pickers skip it. It is still in the
  loaded text and still counts as a word in ids. Anything new that shows ayah text must use
  `text()` or `display()`, not the raw `ayah()`.
- **Word numbers in ids depend on tokenisation**: `2:286#1-9` means words split on single
  spaces of the Tanzil line, and waqf/pause marks count as words. Changing how a line is split
  (in either core) silently breaks every saved partial id, defaults and users' own. Don't.
- Search normalises Arabic (diacritics, letter forms) only for matching; displayed text is the
  original.
- Text drawn with a font we don't choose (the notification, share as text) goes through
  `SystemFont.verse()`: it adds an invisible joiner inside «لله» at the last moment, because some
  phone fonts otherwise put the shadda on the heh. Never store or compare that text.
- Attribution to Tanzil and the font must stay in the app and in `ATTRIBUTION.md`.

Adding default verses: bump `catalog_version` in `data/verses.json` by one and give the new
entries `"added_in"` = the new number. The apps merge them in on update without touching the
user's own choices (`Merge` in both cores).

## Build and test

Local (if you have the tools):

```bash
python tools/fetch_quran.py && python tools/validate_data.py      # always first
cd windows && pip install --require-hashes --no-deps -r requirements-lock.txt && python -m pytest -q
cd android && ./gradlew testDebugUnitTest assembleDebug             # wrapper: Gradle 8.11.1, JDK 17
```

The Android build copies `verses.json`, `surahs.json`, `quran-simple.txt` and the fonts from
`data/` into generated assets at build time: `data/` is the single source, don't copy files
into `android/app/src/main/assets`.

On-device tests need an emulator; CI runs them. Notes:
- Tests marked `@SlowTest` wait for the real clock; they run on the CI emulator only.
- Instrumented tests must **never revoke a runtime permission or SCHEDULE_EXACT_ALARM**:
  Android kills the process. Those cases live in `.github/scripts/android-e2e.sh`.
- The CI emulator uses the plain `default` image (no Google apps) on purpose: on
  `google_apis`, boot receivers from Google's apps delayed BOOT_COMPLETED for minutes.

## CI workflows

| Workflow | When | What |
| --- | --- | --- |
| `android.yml` | PRs and pushes to `main` | Unit tests, debug APK, release build. On `main` it builds a **release-signed APK** and uploads it to the `preview` GitHub release: https://github.com/ahmedkira-k/rasayel/releases/download/preview/rasayel-preview.apk |
| `android-tests.yml` | PRs and `main` | Emulator tests on API 34 and 29 + e2e script |
| `windows.yml` | PRs and `main` | pytest, PyInstaller exe, `--selftest`, zip to the `preview` release |
| `data.yml` | changes in `data/`, `tools/`, Python core | Data validation + Python tests |
| `release.yml` | Run by hand (Actions → release → Run workflow, version like `1.0.0`) or a `v*` tag | Signed APK + **AAB for Google Play** + R8 mapping + Windows zip, creates tag `vX.Y.Z` and its Release. A version with a dash (`1.0.1-test`) builds artifacts only, no Release |
| `store-screenshots.yml` | By hand | Play screenshots from `StoreShotsTest`; commits them only on a non-`main` branch |
| `testlab.yml` | `main`, tags, by hand | Firebase Test Lab; passes with a notice if `GCP_SA_KEY` isn't set |

- versionCode for CI builds = minutes since 2025-01-01 (`.github/scripts/version-code.sh`), so
  every signed build installs over the previous one and Play always gets a higher code. Each
  Play upload needs a new version name (`1.0.1`, `1.0.2`, …).
- `.github/scripts/report.sh` pushes each job's status and log tail to the **`ci-status`
  branch** (`logs/<job>.status`, `logs/<job>.log`). Read CI results with plain git:
  `git fetch origin ci-status && git show FETCH_HEAD:logs/android.log`.
- Keep logic in scripts, not in multi-line `script:` blocks of the emulator action (each line
  there runs on its own).

## Signing and secrets

Rules (these hold whatever the signing setup is):
- **Never** print, echo, log or commit a key, password, passphrase, decrypted keystore or any
  other secret, not even encrypted in a new file. Secrets live in GitHub Secrets and are read
  only by the workflow steps that need them. No `set -x` near them, and never upload a temp
  keystore as an artifact.
- Release signing runs only on `main` and on release tags, never for `pull_request` events.
- **Never change `app.rasayel` or the upload key after the first Play upload.** Losing or
  changing the key means a key reset through Play support.
- `*.jks` and `release.keystore` are in `.gitignore`; keep it that way.

Current setup (check `android.yml` and `release.yml` before relying on it): the upload key is
only in GitHub Secrets, in the `release` Environment (`UPLOAD_KEYSTORE_B64`,
`UPLOAD_KEYSTORE_PASSWORD`, alias `upload`), which only `main` and `v*` tags may use. The
`make-upload-key` workflow made it inside GitHub; nobody has the password. Jobs that sign decode
it to `$RUNNER_TEMP` and delete it after the build. Gradle reads `KEYSTORE_FILE`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` from the environment. Lost or leaked key: ask
Play for an upload key reset, then run `make-upload-key` with `replace`.

CI rules: pin every action by full SHA, keep `permissions: contents: read` at the top and give
write only to the small job that publishes, check out with `persist-credentials: false`, and pass
`${{ }}` values to shell through `env:`, never inline. Dependencies are locked by checksum
(`android/gradle/verification-metadata.xml`, `windows/requirements-lock.txt`): after changing a
version, run the `lockfiles` workflow on the branch. Use `./gradlew`, not a system `gradle`.

- With Play App Signing, this key is the **upload key**; Google signs what users download.
- Once Play App Signing is on (Google-generated key), the GitHub APKs (preview and releases) are
  signed differently from the Play build: one can't install over the other. Users must uninstall
  first (their settings go with it). Keep this in mind for README and release notes.
- `android/app/debug.keystore` is committed **on purpose** (password `android`) so every CI
  debug build can update the last one. It only ever signs `app.rasayel.debug`. It is not a leak.
- Other secrets: `GCP_SA_KEY`, `GCP_PROJECT_ID` (Test Lab, optional). `GITHUB_TOKEN` is used for
  releases and the `ci-status` branch.
- **GitHub Actions**: pin every new third-party action to a full commit SHA (with the version in
  a comment), and give workflows the least `permissions` they need.

## Android pitfalls

- **Alarms**: exactly one alarm is booked at a time (`Alarms.scheduleNext`). Exact alarms
  (`setExactAndAllowWhileIdle`) only when the user allowed "Alarms & reminders" (Android 12+);
  otherwise `setAndAllowWhileIdle`, which Doze may delay. A `SecurityException` on exact
  booking falls back to inexact. `scheduleNextSafely` books a fallback alarm in an hour if
  anything throws: one bad moment must never stop the messages for good.
- `RescheduleReceiver` re-books on BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET,
  TIMEZONE_CHANGED and the exact-alarm permission change. Any new state that affects timing must
  survive all of these.
- Schedule times are local `LocalDateTime`; the clock can move back (tests cover it).
- `state.json` is shared by the UI and the alarm. Use `Store.update` / `saveFromUi`: the UI owns
  settings and choices, the alarm owns bag, last verse/fire, log and pending pop-up. Writes are
  atomic (temp file + rename) under `StateLock`.
- **Don't switch to `USE_EXACT_ALARM`**: Play allows it only for alarm-clock and calendar apps.
  Keep `SCHEDULE_EXACT_ALARM` as an optional permission, and keep the inexact fallback working
  when it's missing or taken back.
- **Permissions**: POST_NOTIFICATIONS (13+), RECEIVE_BOOT_COMPLETED, optional
  SCHEDULE_EXACT_ALARM and SYSTEM_ALERT_WINDOW (pop-up mode). Opening the app asks only for
  notifications (Android's own prompt). The optional ones are asked for by small rows with
  «اسمح» right under the on/off switch on Home (exact alarms when refused, the overlay when the
  display is «كارت», notifications when they're off and needed), each gone once allowed and
  checked again on resume, and in Settings as before. Ahmed chose this over a full permissions
  screen: don't bring that back. No battery-optimisation request: Play restricts
  `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, and exact alarms already fire in Doze. Every permission change must be reflected in
  `docs/privacy.html` and `store/PLAY_CONSOLE.md` (Play may ask to justify the overlay and exact
  alarm permissions).
- Pop-up: shown only when the phone is unlocked and the overlay is allowed. Locked phone: retried,
  then a notification or nothing, per the user's "if the phone is locked" setting. No overlay
  permission (or the pop-up failed): always a notification.
- **Message buttons** (`VerseActionReceiver` on the notification, `Popup` on the card): «آية تانية»
  replaces the verse where it was pressed and never moves the schedule; «ذكّرني بعد ساعة» sets
  `snoozeUntil`, and the same verse comes back when it's over, whatever the schedule mode. Work out
  the next message with `Snooze.nextFire`, not `Schedule.nextFire`, wherever a snooze matters
  (booking, what the UI shows).
- **«دي لمستني»** (`loved` in `state.json`): changed only with `Store.setLoved`, from the screens or
  the card's heart. `Bag.fill` puts a loved verse `Bag.LOVED_TIMES` times in each round. `Snooze` and
  `Bag` are Android only, like `PopupRetry`, and tested in `SnoozeAndBagTest`; Windows has neither yet.
- **Widget**: call `VerseWidget.refresh` after anything that changes the last verse or the list.
- **Defaults**: a new install gets `AppState.newInstall` (every 5 min, pop-up, no quiet hours,
  nothing while locked, system theme). The field defaults in `AppState` /
  `ScheduleSettings` mean "key missing in an older file" and stay as they were; the Python core's
  defaults are not involved. `Env.reset()` in the on-device tests writes the older baseline on purpose.
- Any receiver or provider you add: `exported="false"` unless it truly must be public.
- Treat every intent extra as untrusted (the launcher activity is exported): e.g. check
  `verse_id` with `Quran.isValid` before using it, and never let an extra pick a file path or
  start something.
- Release builds use R8 (`isMinifyEnabled`, `isShrinkResources`). No reflection-based libraries;
  if you add one, add keep rules and test the release build, not just debug.

## Arabic / RTL

- The UI is Arabic-first; `MainActivity` forces `LayoutDirection.Rtl` (the time picker is
  wrapped back to LTR on purpose). Check new screens in RTL.
- Quran text uses the Amiri Quran font. Ayah numbers in runs are shown as `﴿n﴾`.
- Watch mixed-direction strings (Arabic + digits/Latin): verify how they render in
  notifications and share images, not only in Compose.
- Verse ids accept ASCII digits only.

## Store and docs must match the app

- Public contact: `rasayel@ahmedkira.dev` (Hostinger mailbox). Website: https://rasayel.ahmedkira.dev.

- `app.rasayel` is fixed forever on Play: a new package name means a new app listing.
- Google raises the required `targetSdk` every year (new apps and updates, by 31 August). Bump
  `targetSdk`/`compileSdk` before then and re-test alarms, notifications and the overlay, which
  change most between Android versions.
- Adding INTERNET, an SDK (analytics, crash reporting, ads) or any data collection means the
  Play Data safety form and `docs/privacy.html` must change in the same release.

`docs/privacy.html`, `store/PLAY_CONSOLE.md` (Data safety, permissions, app access, ads) and
`fastlane/metadata/` describe what the app does. When a change touches data, permissions,
network, features or screenshots, update them in the same PR and say so in the PR description.
Store art is regenerated with `python tools/make_store_art.py`; screenshots with the
`store-screenshots` workflow.

## Working checklist

1. Branch from `main`, keep the change small.
2. Run `tools/validate_data.py` and the relevant tests (or let CI do it).
3. Update `store/`, `docs/`, `README.md` if behaviour, permissions or the release process changed.
4. Open a PR with a plain "Before / After" description. Ahmed merges; every merge to `main`
   produces a new preview APK he can install on his phone.
