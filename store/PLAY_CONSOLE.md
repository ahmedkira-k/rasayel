# رسايل على Google Play: كل الإجابات جاهزة

الملف ده فيه كل اللي Play Console هيسأل عليه، بالترتيب اللي هيظهرلك. اتراجع على صفحات جوجل نفسها يوم 12 ديسمبر 2026، واتراجع تاني يوم 14 ديسمبر (اللينكات تحت).

## 0) قبل ما تبدأ

- **الكود جاهز من ناحية جوجل:** `targetSdk = 36`، وده المطلوب لأي أبلكيشن جديد من 31 أغسطس 2026.
- **مفيش مكتبات native**، فشرط الـ 16 KB page size مش بيأثر.
- **ملف الرفع (من الموبايل):** في GitHub افتح Actions ← release ← Run workflow، سيب الفرع main واكتب `1.0.1` ودوس Run. لما يخلص أخضر (حوالي 10 دقايق) هتلاقي في Releases ← `v1.0.1` الملف `rasayel-v1.0.1.aab` موقّع، وده اللي بيترفع على Play. **متستخدمش `v1.0.0`:** اتوقّع بالمفتاح القديم قبل ما يتغيّر. الـ workflow بيعمل الـ tag والـ Release لوحده.
- **كل رفعة بعد كده رقم أكبر:** `1.0.1` ثم `1.0.2`… والـ versionCode بيزيد لوحده (دقايق من 2025)، فمفيش حاجة تتظبط بإيدك.
- **مفيش AD_ID ولا INTERNET** في الـ manifest، فإجابات الإعلانات والبيانات كلها «لأ».

## 1) إنشاء الأبلكيشن (Create app)

| الخانة | الإجابة |
| --- | --- |
| App name | `رسايل: تذكير بآيات القرآن` |
| Default language | Arabic – ar |
| App or game | App |
| Free or paid | Free (مجاني، ومينفعش يتحول مدفوع بعدين) |
| Declarations | الموافقة على Developer Program Policies و US export laws: **دي بتاعتك إنت تعلّم عليها** |

## 2) مفتاح التوقيع (Play App Signing): قرار ليك

الـ AAB متوقّع بمفتاح الرفع اللي في GitHub Secrets (الـ Environment اسمه `release`، ومش موجود في الريبو)، وده هيبقى **upload key**. جوجل بعد كده بتوقّع النسخة اللي بتنزل للناس بمفتاح تاني اسمه app signing key. عندك اختيارين:

1. **تسيب جوجل تعمل المفتاح (الافتراضي، وده اللي أنصح بيه).** أسهل وأأمن. العيب الوحيد: الـ APK اللي على GitHub Releases هيبقى توقيعه مختلف عن نسخة Play، فاللي متسطّب عنده نسخة GitHub لازم يمسحها الأول قبل ما ينزل من Play (والاختيارات بتتمسح معاها). الحل: من أول ما تنزل على Play، صفحة الـ README تقول «نزّل من Play»، أو تنزّل الـ universal APK من Play Console وتحطه على GitHub.
2. **ترفع مفتاحك إنت كـ app signing key** (من Change key في نفس الصفحة). كده نسخة Play ونسخة GitHub نفس التوقيع. جوجل بتنصح إن الـ upload key يبقى مختلف عنه، فهتحتاج تعمل upload key جديد.

ينفع تغيّر الاختيار ده لحد ما تنزل open testing أو production، يعني فترة الاختبار المقفول مش بتقفله.

## 3) صفحة المتجر (Main store listing)

كل النصوص والصور في `fastlane/metadata/android/` (نفس الشكل اللي fastlane بيفهمه لو حبيت ترفع أوتوماتيك بعدين):

| الخانة | الملف | الحد |
| --- | --- | --- |
| App name | `ar/title.txt` · `en-US/title.txt` | 30 حرف |
| Short description | `ar/short_description.txt` · `en-US/short_description.txt` | 80 حرف |
| Full description | `ar/full_description.txt` · `en-US/full_description.txt` | 4000 حرف |
| App icon | `ar/images/icon.png` | 512×512 PNG، أقل من 1 ميجا |
| Feature graphic | `ar/images/featureGraphic.png` | 1024×500 من غير شفافية |
| Phone screenshots | `ar/images/phoneScreenshots/` | من 2 لـ 8، PNG من غير شفافية (1080×1920، و`2_popup` 1080×1350) |

- **الإنجليزي:** من Store listing ← Manage translations ← Add your own translation ← English (United States)، وحط نصوص `en-US`. الصور بتتاخد من العربي.
- **الأيقونة وصورة الغلاف** بيتعملوا من جديد بـ `python tools/make_store_art.py`.
- **السكرينشوتس** (8، بالترتيب اللي في أسماء الملفات) بتتعمل من الأبلكيشن نفسه على إيميوليتور بالعربي بـ `StoreShotsTest`. عشان تصوّرها من جديد: Actions ← store-screenshots ← Run workflow على أي فرع غير main، وهي بتتحط في الفولدر على الفرع ده. قبل ما تتحط، `tools/finish_shots.py` بيشيل منها الشفافية (جوجل عايزة PNG 24-bit) وبيقص تحت `2_popup` عشان أيقونات Chrome وبحث جوجل متظهرش.
- **App category:** Lifestyle (البديل: Books & Reference).
- **Contact details:** Email: `rasayel@ahmedkira.dev` (إجباري وبيظهر للناس). Website: `https://rasayel.ahmedkira.dev`.

## 4) App content (محتوى الأبلكيشن)

### Privacy policy
- `https://rasayel.ahmedkira.dev/privacy.html`
- الصفحة جوه موقع الأبلكيشن (`docs/` على `main`، GitHub Pages بدومين `rasayel.ahmedkira.dev`). افتح اللينك واتأكد إنه فاتح بـ https قبل ما تحطه.
- نفس اللينك موجود جوه الأبلكيشن (الإعدادات ← تحت خالص)، لأن جوجل بتطلب لينك الخصوصية جوه الأبلكيشن كمان.

### App access
All functionality is available without any access restrictions.

### Ads
No, my app does not contain ads.

### Content rating (استبيان IARC)
- إيميل التواصل: `rasayel@ahmedkira.dev`.
- الفئة: Reference, News, or Educational (ولو مش موجودة: All Other App Types).
- كل الأسئلة «No»: مفيش عنف، ولا محتوى جنسي، ولا ألفاظ، ولا مخدرات أو كحول، ولا قمار، ولا رعب.
- تفاعل المستخدمين / مشاركة محتوى بين المستخدمين: **No** (زرار «شارك» بيدي الصورة لأبلكيشن تاني يختاره المستخدم، الأبلكيشن نفسه مفيهوش تواصل بين الناس).
- مشاركة الموقع: No. شراء رقمي: No. إنترنت مفتوح: No.
- المتوقع: 3+ / Everyone. (التقييم النهائي بيطلع من الاستبيان نفسه.)

### Target audience and content
- **الأعمار:** 13–15 و16–17 و18 وأكبر.
- **Appeals to children?** No.
- لو اخترت أعمار تحت 13، الأبلكيشن بيدخل برنامج Families وليه شروط زيادة. ينفع بعدين، بس مش لازم في أول نشر.

### News apps
No.

### Data safety
- Does your app collect or share any of the required user data types? **No**
- كده الملخص بيطلع «No data collected» و«No data shared».
- السبب: مفيش إذن إنترنت أصلًا، وكل حاجة بتتحفظ جوه الموبايل. البيانات اللي مش بتخرج من الجهاز مش بتتحسب «جمع» عند جوجل.

### Government apps
No.

### Financial features
My app doesn't provide any financial features.

### Health apps
None (مش أبلكيشن صحة).

### Advertising ID
No (مش بنستخدمه، ومفيش مكتبة إعلانات).

## 5) الصلاحيات

جوجل **مش طالبة declaration** لـ `SCHEDULE_EXACT_ALARM` ولا `SYSTEM_ALERT_WINDOW`:

- **المنبهات بالظبط:** سياسة جوجل بتقصر `USE_EXACT_ALARM` على أبلكيشنات المنبه والكالندر، وبتقول اللي غيرهم يستخدم `SCHEDULE_EXACT_ALARM` اللي المستخدم بيوافق عليه بنفسه. ده بالظبط اللي رسايل بيعمله: الإذن اختياري، ومن غيره الأبلكيشن بيحجز منبه تقريبي (`setAndAllowWhileIdle`) ومبيقعش.
- **الظهور فوق التطبيقات:** صلاحية خاصة، وجوجل بتقول ودّي المستخدم لصفحة الإعدادات يوافق بنفسه، وده اللي بيحصل.

من 1.0.2: أول ما الأبلكيشن يتفتح بعد التسطيب، فيه صفحة «الصلاحيات» بتشرح كل إذن، وجنب كل واحد زرار «اسمح» بيفتح صفحة النظام بتاعته (والمستخدم بيوافق بنفسه). الصفحة دي تتقفل بـ «يلا نبدأ» من غير ما يوافق على حاجة، وتتفتح تاني من الإعدادات. ومفيش أذونات جديدة في المانيفست: توفير البطارية بيفتح صفحة التطبيق في إعدادات الموبايل بس، من غير `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.

لو المراجعة سألت، الردود جاهزة:

> **SCHEDULE_EXACT_ALARM:** Optional. The user allows it from the app's permissions screen (shown once after install, and from Settings) so a Quran verse reminder arrives at the exact time they chose (fixed daily times or short intervals). Without it the app books an inexact alarm with setAndAllowWhileIdle and keeps working.

> **SYSTEM_ALERT_WINDOW:** Optional. Used only for the user-chosen "pop-up" display mode: a small card with the verse that appears over the screen for a few seconds at the reminder time, then disappears. Pop-up is the default display for new installs; the app's permissions screen explains it and opens the system settings page, where the user allows it. Without it the verse comes as a normal notification. No ads, no other use.

> **RECEIVE_BOOT_COMPLETED:** Re-books the next reminder after the phone restarts. **POST_NOTIFICATIONS:** shows the verse.

## 6) أول رفعة (Closed testing)

1. Testing ← Closed testing ← Create track (أو استخدم Alpha الجاهز).
2. Testers: Email list باسم «رسايل تسترز» وحط فيها إيميلات Gmail بتاعة الناس.
3. Create release ← ارفع `rasayel-v1.0.1.aab` ← اسم الريليز `1.0.1`. (Play Console من الموبايل: افتحه في Chrome واختار Desktop site.)
4. Release notes (`ar`):
   ```
   <ar>
   أول نسخة من رسايل: آية من القرآن في نوتفكيشن، في المواعيد اللي تختارها.
   </ar>
   <en-US>
   First release of Rasayel: a Quran verse in a notification, on your schedule.
   </en-US>
   ```
5. Review release ← Start rollout to Closed testing. أول مراجعة ممكن تاخد كام يوم.
6. انسخ لينك الانضمام (Copy link) وابعته للتسترز. التفاصيل في `store/CLOSED_TEST.md`.
7. (اختياري، بيخلّي تقارير الكراش مقروءة) App bundle explorer ← اختار النسخة ← Downloads ← ReTrace mapping file ← ارفع `rasayel-v1.0.1-mapping.txt` من نفس صفحة الـ Release.

## المصادر (صفحات جوجل)

- Target API: https://support.google.com/googleplay/android-developer/answer/11926878
- الصلاحيات الحساسة والمنبهات بالظبط: https://support.google.com/googleplay/android-developer/answer/16558241
- Exact alarms على Android 14: https://developer.android.com/about/versions/14/changes/schedule-exact-alarms
- مقاسات الصور: https://support.google.com/googleplay/android-developer/answer/9866151
- شرط الـ 12 تستر: https://support.google.com/googleplay/android-developer/answer/14151465
- Play App Signing: https://support.google.com/googleplay/android-developer/answer/9842756
