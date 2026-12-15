# رسايل — Rasayel

آية من القرآن في نوتفكيشن بسيطة، كل وقت إنت بتحدده. على **Android** و**Windows**.
من غير إعلانات، من غير إنترنت، من غير حسابات.

*Simple, ad-free Quran verse reminders as notifications — Android & Windows. Fully offline.*

## التنزيل

- **آخر نسخة تجريبية:** صفحة [Releases → preview](../../releases/tag/preview)
  - Android: `rasayel-preview.apk` موقّعة release، بتتبني مع كل merge على main وبتتثبت فوق اللي قبلها (فعّل «التثبيت من مصادر غير معروفة» للمتصفح)
  - Windows: `Rasayel-windows-preview.zip` ← فك الضغط وشغّل `Rasayel.exe`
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

من GitHub (حتى من الموبايل): Actions ← release ← Run workflow ← اكتب رقم النسخة (مثلًا `1.0.0`) ← APK موقّع + AAB لـ Google Play + zip للويندوز على صفحة Releases، والـ tag بيتعمل لوحده.
أو من الكمبيوتر: `git tag v1.0.0 && git push --tags`. خطوات Google Play كلها في [`store/PLAY_CONSOLE.md`](store/PLAY_CONSOLE.md).

مفتاح التوقيع متشفّر في `android/release.keystore.enc` (AES-256)، وبيتفتح في الـ CI بـ secret واحد: `RELEASE_PASSPHRASE`.
بصمة الشهادة (SHA-256): `C2:F2:A6:75:C6:C7:13:CD:B5:5B:8F:E3:52:85:0B:AF:5D:E7:1D:BC:67:7E:74:F7:E8:CF:BE:C4:41:5C:4D:BE`

## المصادر

نص القرآن من [Tanzil](https://tanzil.net) كما هو بدون أي تعديل (الأبلكيشن بس مش بيعرض البسملة اللي تنزيل حاططها في أول الآية الأولى من كل سورة) — شوف [ATTRIBUTION.md](ATTRIBUTION.md).
الكود: [GPL-3.0](LICENSE) — أي نسخة معدّلة لازم تفضل مفتوحة بنفس الرخصة. نص القرآن والخط ليهم رخصهم (ATTRIBUTION.md).
