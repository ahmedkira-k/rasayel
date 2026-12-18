# المساهمة في رسايل — Contributing to Rasayel

[العربي](#بالعربي) · [English](#in-english)

---

## بالعربي

شكرًا إنك عايز تساعد. رسايل أبلكيشن صغير: آية من القرآن في نوتفكيشن، على Android وWindows،
**أوفلاين، من غير إعلانات، من غير حسابات، من غير tracking**. أي مساهمة لازم تحافظ على ده.

### قبل ما تبدأ

- اقرا [`ROADMAP.md`](ROADMAP.md): فيه الأفكار اللي اتوافق عليها للإصدارات الجاية، واللي مش هنعمله.
- لو عايز تشتغل على حاجة كبيرة، افتح Issue الأول ونتكلم فيها قبل ما تكتب كود.
- [`CLAUDE.md`](CLAUDE.md) فيه تفاصيل تقنية كتير عن الريبو (القواعد، الـ CI، مشاكل Android المعروفة). مفيد لأي حد، مش بس لـ Claude.

### اللي مش هنضيفه

عشان الأبلكيشن يفضل خفيف وأوفلاين، الـ PRs دي مش هتتقبل:

- **صوت القارئ** — يا إنترنت يا ملفات صوت بمئات الميجات.
- **حسابات أو مزامنة أونلاين** — ولا أي حاجة محتاجة إنترنت. أبلكيشن Android مفيهوش صلاحية INTERNET عن قصد.
- **مواعيد الصلاة** — أبلكيشنات تانية بتعملها أحسن، ومحتاجة صلاحية الموقع.
- **إعلانات، analytics، crash reporting، أو أي SDK بيبعت بيانات.**

### نص القرآن

- نص القرآن كله جاي من [Tanzil](https://tanzil.net) في `data/quran-simple.txt`، **زي ما هو بالظبط**.
  الملف ده متقفل بـ checksum والـ CI بيرفض أي تعديل فيه. متعدّلوش، ومتغيّرش تنسيقه.
- أي نص قرآني في الكود أو الشاشات أو الصور أو صفحة المتجر لازم **يتحمّل من الملف ده** بالـ id
  (زي `94:6`). ممنوع تكتب آية بإيدك أو تخلّي أداة AI تكتبها.
- لو هتضيف مصدر تاني (تفسير مثلًا)، لازم يكون من مصدر موثوق ورخصته تسمح، ونتكلم فيه في Issue الأول.
- إضافة آيات للّستة الافتراضية: الخطوات في [`README.md`](README.md#إضافة-آيات-للنسخة-الجاية).

### البناء (Build)

**على GitHub Actions (من غير أي حاجة على جهازك):**
اعمل fork، وافتح PR. الـ workflows `android` و`windows` و`android-tests` بيشتغلوا لوحدهم على كل PR:
بيعملوا الاختبارات، وبيطلّعوا APK للـ debug وzip للويندوز. تلاقيهم في صفحة الـ run تحت **Artifacts**.
(في الـ fork ممكن تحتاج تفعّل Actions من تبويب Actions الأول.)

**على جهازك:**

```bash
python tools/fetch_quran.py && python tools/validate_data.py   # دايمًا الأول

# Windows (Python 3.11+)
cd windows
pip install --require-hashes --no-deps -r requirements-lock.txt
python -m pytest -q
pyw -m rasayel          # تشغيل

# Android (JDK 17)
cd android
./gradlew testDebugUnitTest assembleDebug
```

نسخة الـ debug بتتثبت كأبلكيشن منفصل (`app.rasayel.debug`)، فمش هتمسح النسخة العادية.

### فتح Issue

- **مشكلة (bug):** استخدم قالب «بلّغ عن مشكلة». اكتب الجهاز ونسخة النظام ونسخة رسايل، وإزاي المشكلة بتحصل.
- **فكرة (feature):** استخدم قالب «اقترح فكرة». بُص على `ROADMAP.md` الأول، يمكن تكون موجودة أو متفق إننا مش هنعملها.
- لو المشكلة في نص آية (حرف أو تشكيل)، اكتب الـ id (السورة والرقم)، ومتنسخش النص في الـ Issue.

### فتح Pull Request

1. اعمل فرع من `main`، وخلّي التغيير صغير وفي حاجة واحدة.
2. شغّل `tools/validate_data.py` والاختبارات اللي ليها علاقة (أو سيب الـ CI يعملها).
3. Android وWindows فيهم نفس المنطق (`windows/rasayel/core` هو المرجع و`Core.kt` نسخة منه).
   أي تصليح في واحد لازم يتعمل في التاني في نفس الـ PR.
4. لو غيّرت سلوك أو صلاحيات أو بيانات، حدّث `docs/privacy.html` و`store/` و`README.md` في نفس الـ PR.
5. اكتب في الـ PR «قبل / بعد» بكلام بسيط. الكود والتعليقات والـ commits بالإنجليزي؛ الواجهة والوثايق بالعربي المصري.
6. كل الـ PRs بتتراجع وصاحب الريبو هو اللي بيعمل merge.

### الرخصة

الكود تحت [GPL-3.0](LICENSE). لما تبعت PR، إنت موافق إن مساهمتك تبقى تحت نفس الرخصة.
نص القرآن والخط ليهم رخصهم الخاصة: شوف [`ATTRIBUTION.md`](ATTRIBUTION.md).

---

## In English

Thanks for wanting to help. Rasayel is a small app that shows Quran verses as notifications on
Android and Windows. It is **fully offline, with no ads, no accounts and no tracking**, and every
contribution has to keep it that way.

### Before you start

- Read [`ROADMAP.md`](ROADMAP.md) (in Arabic): it lists the agreed ideas for coming versions and what we won't build.
- For anything big, open an issue first so we can agree on it before you write code.
- [`CLAUDE.md`](CLAUDE.md) has the detailed technical notes (rules, CI, known Android pitfalls). It is useful for humans too.

### Out of scope

To keep the app light and offline, these will not be accepted:

- **Reciter audio** — it needs either the internet or hundreds of MB of audio files.
- **Accounts or online sync**, or anything else that needs the network. The Android app has no INTERNET permission on purpose.
- **Prayer times** — other apps do it better, and it needs location permission.
- **Ads, analytics, crash reporting, or any SDK that sends data.**

### Quran text

- All Quran text comes from [Tanzil](https://tanzil.net) in `data/quran-simple.txt`, **verbatim**.
  The file is checksum-locked and CI rejects any change to it. Don't edit or reformat it.
- Any Quran text in code, UI, share images or store listings must be **loaded from that file** by id
  (e.g. `94:6`). Never type a verse by hand or let an AI tool write one out.
- Any additional source (a tafsir, for example) must come from a verified source with a license that
  allows it. Open an issue to discuss it first.
- Adding default verses: see the steps in [`README.md`](README.md).

### Building

**On GitHub Actions (nothing needed on your machine):**
Fork the repo and open a PR. The `android`, `windows` and `android-tests` workflows run on every
PR: they run the tests and build a debug APK and a Windows zip, which you'll find under
**Artifacts** on the run's page. (On a fork you may have to enable Actions from the Actions tab first.)

**Locally:**

```bash
python tools/fetch_quran.py && python tools/validate_data.py   # always first

# Windows (Python 3.11+)
cd windows
pip install --require-hashes --no-deps -r requirements-lock.txt
python -m pytest -q
pyw -m rasayel          # run it

# Android (JDK 17)
cd android
./gradlew testDebugUnitTest assembleDebug
```

Debug builds install as a separate app (`app.rasayel.debug`), so they won't replace the regular one.

### Opening an issue

- **Bug:** use the "Bug report" template. Include your device, OS version, Rasayel version and the steps to reproduce.
- **Idea:** use the "Feature request" template. Check `ROADMAP.md` first; it may already be planned or ruled out.
- For a problem in a verse's text (a letter or a diacritic), give the verse id (surah and ayah number) rather than pasting the text.

### Opening a pull request

1. Branch from `main` and keep the change small and focused on one thing.
2. Run `tools/validate_data.py` and the relevant tests (or let CI do it).
3. Android and Windows share the same logic (`windows/rasayel/core` is the reference; `Core.kt` is a port).
   A fix in one must go into the other in the same PR.
4. If you change behaviour, permissions or data handling, update `docs/privacy.html`, `store/` and `README.md` in the same PR.
5. Describe the change as a plain "Before / After". Code, comments and commit messages are in English; UI text and user docs are in Egyptian Arabic.
6. Every PR is reviewed, and the repo owner merges.

### License

The code is licensed under [GPL-3.0](LICENSE). By opening a PR you agree that your contribution is
licensed the same way. The Quran text and the font keep their own licenses: see [`ATTRIBUTION.md`](ATTRIBUTION.md).
