# رسايل — Rasayel

آية من القرآن في نوتفكيشن بسيطة، كل وقت إنت بتحدده. على **Android** و**Windows**.
من غير إعلانات، من غير إنترنت، من غير حسابات.

*Simple, ad-free Quran verse reminders as notifications — Android & Windows. Fully offline.*

🌐 الموقع: **[rasayel.ahmedkira.dev](https://rasayel.ahmedkira.dev)** · [سياسة الخصوصية](https://rasayel.ahmedkira.dev/privacy.html) · تواصل: rasayel@ahmedkira.dev

## التنزيل

- **Google Play (أندرويد):** [نزّل رسايل](https://play.google.com/store/apps/details?id=app.rasayel)
- **آخر نسخة تجريبية:** صفحة [Releases → preview](../../releases/tag/preview)
  - Android: `rasayel-preview.apk` موقّعة release، بتتبني مع كل merge على main وبتتثبت فوق اللي قبلها (فعّل «التثبيت من مصادر غير معروفة» للمتصفح)
  - Windows: `Rasayel-windows-preview.zip` ← فك الضغط وشغّل `Rasayel.exe`
  - **مهم:** نسخة الـ preview ونسخة Google Play متوقّعين بمفتاحين مختلفين، فمينفعش واحدة تتثبت فوق التانية. لو هتنقل من واحدة للتانية امسح الأولى الأول (الآيات والإعدادات بتتمسح معاها).
    (Windows ممكن يحذّر لأن البرنامج مش موقّع: More info ← Run anyway)

### Windows من غير exe (تشغيل Python مباشرة)

محتاج Python 3.11 أو أحدث. نزّل الريبو (Code ← Download ZIP) وفكّه، وبعدين:

```
cd rasayel\windows
py -m pip install --user -e .
pyw -m rasayel
```

`pyw` بيشغّله من غير نافذة سودا. «تشغيل مع الويندوز» من قايمة الأيقونة شغال بنفس الطريقة.

## بيعمل إيه

- لستة آيات افتراضية، تقدر تشيل منها وتضيف عليها (آية، كذا آية ورا بعض، أو جزء من آية).
- البحث بكلام الآية أو اختيار السورة والرقم.
- التوقيت: كل فترة ثابتة (مع ساعات هدوء)، أو مواعيد ثابتة، أو عشوائي جوه وقت معين.
- في الأندرويد: زرارين في الإشعار وعلى الكارت («آية تانية» و«ذكّرني بعد ساعة»)، وويدجت للشاشة الرئيسية، و«دي لمستني» للآيات اللي عايزها تظهر أكتر.
- التحديثات بتزوّد آيات جديدة وتشغّلها، ومعاها نوتفكيشن تعرّفك، من غير ما تلمس اختياراتك.

## الريبو

| المسار | فيه إيه |
| --- | --- |
| `data/` | الآيات الافتراضية (`verses.json`)، أسماء السور، نص القرآن من Tanzil، وملفات اختبار مشتركة |
| `android/` | أبلكيشن Kotlin + Jetpack Compose |
| `windows/` | برنامج Python في الـ tray (pystray + toast + نافذة pywebview) |
| `tools/` | تنزيل نص القرآن والتحقق منه، وتوليد ملفات الاختبار |
| `.github/workflows/` | الـ build كله على GitHub Actions |

### إضافة آيات للنسخة الجاية

1. زوّد `catalog_version` في `data/verses.json` بواحد.
2. ضيف الآيات بـ `"added_in"` = الرقم الجديد. أشكال الـ id: `94:6` · `65:2-3` · `2:286#1-9` (كلمات 1 لـ 9).
3. الـ CI بيتأكد إن كل id آية حقيقية.

### الـ Release

من GitHub (حتى من الموبايل): Actions ← release ← Run workflow ← اكتب رقم النسخة (مثلًا `1.0.1`) ← APK موقّع + AAB لـ Google Play + zip للويندوز على صفحة Releases، والـ tag بيتعمل لوحده.
أو من الكمبيوتر: `git tag v1.0.1 && git push --tags`. الجديد في كل نسخة، والنسخة اللي على Play دلوقتي، في [`CHANGELOG.md`](CHANGELOG.md). خطوات Google Play كلها في [`store/PLAY_CONSOLE.md`](store/PLAY_CONSOLE.md).

مفتاح الرفع (upload key) مش موجود في الريبو خالص. هو في GitHub Secrets جوه الـ Environment اسمه `release`
(`UPLOAD_KEYSTORE_B64` و `UPLOAD_KEYSTORE_PASSWORD`)، والـ Environment ده مسموح بيه بس لـ `main` وتاجات `v*`،
فأي PR أو فرع تاني مبيشوفش المفتاح. المفتاح اتعمل جوه GitHub بالـ workflow `make-upload-key` ومحدش شاف الباسورد.
بصمة الشهادة بتظهر في لوج `make-upload-key` وفي Play Console (App integrity ← Upload key certificate).
لو المفتاح ضاع أو اتسرّب: Play Console ← App integrity ← Request upload key reset، وبعدها شغّل `make-upload-key` بـ `replace`.

### الحماية في الـ CI

- كل الـ actions متثبتة بـ SHA، والصلاحية الافتراضية `contents: read`، والـ checkout من غير ما يحفظ الـ token.
- الـ Gradle wrapper متثبت ببصمة الـ zip، وكل مكتبة ليها sha256 في `android/gradle/verification-metadata.xml`.
- مكتبات الويندوز متثبتة بالـ hash في `windows/requirements-lock.txt`.
- لو غيّرت إصدار مكتبة: شغّل `lockfiles` على فرعك (مش main) وهو يحدّث الملفات دي ويعملها commit على الفرع.

## المصادر

نص القرآن من [Tanzil](https://tanzil.net) كما هو بدون أي تعديل (الأبلكيشن بس مش بيعرض البسملة اللي تنزيل حاططها في أول الآية الأولى من كل سورة) — شوف [ATTRIBUTION.md](ATTRIBUTION.md).
الكود: [GPL-3.0](LICENSE) — أي نسخة معدّلة لازم تفضل مفتوحة بنفس الرخصة. نص القرآن والخط ليهم رخصهم (ATTRIBUTION.md).
