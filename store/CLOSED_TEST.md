# خطة الاختبار المقفول (شرط الحساب الشخصي الجديد)

## الشرط بالظبط (من صفحة جوجل)

- **12 تستر على الأقل** يكونوا مشتركين في الـ closed test وقت ما تقدّم على production.
- **14 يوم ورا بعض.** اللي يخرج قبل 14 يوم مش بيتحسب، واللي يخرج ويرجع العدّاد بيبدأ له من الأول.
- بعدها: Dashboard ← Apply for production. المراجعة غالبًا 7 أيام أو أقل.
- جوجل ممكن ترفض لو التسترز مش بيستخدموا الأبلكيشن فعلًا، فالمطلوب ناس حقيقية تفتحه وتجرّبه.

## الخطة

| اليوم | إيه اللي يحصل |
| --- | --- |
| 0 | رفع `v1.0.0` على Closed testing، وتجهيز ليستة الإيميلات |
| 0–3 | مراجعة جوجل لأول ريليز |
| أول ما تتوافق | ابعت لينك الانضمام للتسترز، وتأكد إن كل واحد دوس «Become a tester» ونزّل من Play |
| 1–14 | التسترز بيستخدموه عادي. **ارفع تحديث واحد على الأقل في النص** (مثلًا `v1.0.1` بتعديلات ليستة الآيات)، ده بيبيّن إن فيه تفاعل |
| 15 | Apply for production بالإجابات اللي تحت |
| 15–22 | مراجعة جوجل، وبعدها النشر |

**أقرب ميعاد واقعي للنشر للكل: حوالي 3 أسابيع من أول رفعة.**

## التسترز

- **جمّع 15 لـ 20 مش 12 بالظبط**، عشان لو حد خرج أو مانزّلش العدد ميقلّش.
- لازم يكون عندهم موبايل أندرويد وإيميل Gmail، ويفضلوا مشتركين الـ 14 يوم كاملين.
- مرشحين: العيلة والأصحاب وزمايل الشغل.
- مكان للملاحظات: جروب واتساب صغير أو Google Form بـ 3 أسئلة (إيه اللي عجبك، إيه اللي ضايقك، الآية وصلت في ميعادها؟).
- **نسخة الـ preview ونسخة Play مش بيحدّثوا بعض.** الـ APK اللي على لينك `preview` متوقّع بمفتاح الرفع، ونسخة Play متوقّعة بمفتاح جوجل (Play App Signing)، فأندرويد بيرفض يركّب واحدة فوق التانية. أي تستر عنده نسخة preview لازم يمسحها الأول وبعدين ينزّل من Play، وده بيمسح آياته وإعداداته. قولّهم ده قبل ما يبدأوا، ومتبعتش لينك الـ preview لحد من التسترز بعد كده.

## رسالة جاهزة للتسترز (تبعتها إنت)

> السلام عليكم
> عملت أبلكيشن اسمه «رسايل»: بيبعتلك آية من القرآن في نوتفكيشن في المواعيد اللي تختارها، من غير إنترنت ولا إعلانات.
> محتاج مساعدتك عشان جوجل تسمح بنشره: تنزّله وتسيبه على موبايلك 14 يوم بس.
> 1. ابعتلي إيميل الـ Gmail اللي على موبايلك.
> 2. هبعتلك لينك، افتحه من الموبايل ودوس «Become a tester».
> 3. نزّله من Play وسيبه شغال، ولو حاجة ضايقتك قولّي.
> جزاك الله خير

## إجابات Apply for production (مسودة تعدّلها حسب اللي حصل)

**About your closed test**
- How easy was it to recruit testers? Fairly easy: family, friends and colleagues who already use Quran apps.
- Did testers use all features? Yes: adding and removing verses, search, the three schedule modes, notification and pop-up display, sharing a verse as a picture, light and dark themes.
- Was usage similar to production? Yes. Testers kept it installed and received daily reminders, which is the normal use.
- Feedback and how collected: [اكتب أهم الملاحظات] collected in a WhatsApp group and a short Google Form.

**About your app**
- Intended audience: Arabic-speaking Muslims who want short Quran reminders during the day.
- Value: a verse at chosen times, fully offline, with no ads, accounts or tracking.
- Expected installs in the first year: [اختار الرينج اللي تتوقعه، مثلًا 1K–10K].

**Production readiness**
- Changes from testing: [مثلًا: تعديل ليستة الآيات، تصليحات من الملاحظات، v1.0.1].
- How you knew it was ready: automated tests on emulators for every change, testers ran it for 14 days on their own phones with no crashes reported, and all feedback items were fixed or planned.
