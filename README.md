<div dir="rtl">

# USSD خارجي

تطبيق أندرويد لمن يريد استخدام رموز USSD من **الشاشة الخارجية فقط** في هاتف Galaxy Z Flip، والهاتف مطوي.

نافذة USSD في النظام تفتح على الشاشة الداخلية، فتضطر إلى فتح الهاتف لكتابة كلمة المرور أو تأكيد الدفع. هذا التطبيق يعرض النافذة على الشاشة الخارجية وينقل ردك إليها.

![شاشات التطبيق](docs/screens.png)

## المزايا
- لوحة أرقام خاصة تناسب الشاشة الصغيرة، بلا حاجة إلى لوحة مفاتيح النظام.
- شاشة تحويل: رقم الجوال والمبلغ فقط، والتطبيق يكوّن الرمز `*370*1*1*05XXXXXXXX*المبلغ#`.
- إدخال كلمة المرور تلقائياً (اختياري)، مرة واحدة فقط في كل عملية. إذا رُفضت يسألك ولا يعيد المحاولة.
- **التأكيد يدوي دائماً:** يظهر الاسم والمبلغ، ولا يُرسل «1» إلا بضغطتك.
- طلب أي رمز USSD آخر، وحفظ الرموز، واختيار الشريحة.

## التثبيت
1. نزّل ملف APK من [صفحة الإصدارات](../../releases/latest) وثبّته. قد تحتاج إلى إيقاف Auto Blocker أثناء التثبيت.
2. افتح التطبيق على الشاشة الخارجية (عبر Good Lock / MultiStar مثلاً)، واقرأ الإفصاح ووافق عليه، ثم وافق على إذن الهاتف.
3. فعّل الخدمة من: الإعدادات ← إمكانية الوصول ← التطبيقات المثبتة. إذا كان الخيار محظوراً: معلومات التطبيق ← ⋮ ← السماح بالإعدادات المقيّدة.
4. جرّب `*#06#` من «المزيد ← طلب رمز آخر»، ثم ابدأ بمبلغ صغير.

## الخصوصية
- لا يملك التطبيق إذن الإنترنت. التفاصيل في [سياسة الخصوصية](PRIVACY.md).
- لا تقرأ الخدمة أي نافذة قبل موافقتك داخل التطبيق، ويمكنك سحب الموافقة من «المزيد».
- كلمة المرور مشفّرة بمفتاح داخل Android Keystore على هاتفك.
- سجل التشخيص لا يحتوي نصوص الرسائل ولا ما تكتبه.
- إذن إمكانية الوصول واسع بطبيعته. التطبيق يتجاهل نوافذ التطبيقات الأخرى، والكود متاح لتتأكد بنفسك.
- إذا حفظت كلمة المرور، فمن يفتح هاتفك وهو غير مقفل يستطيع الدفع.

## الحدود
- مجرّب على Galaxy Z Flip 4 ‏(SM-F721B)، أندرويد 14، One UI 6.1 فقط. قد يتغير السلوك مع تحديثات سامسونج أو أجهزة أخرى.
- رمز التحويل مخصّص لخدمة واحدة. لخدمة أخرى عدّل `transferCode` في `UssdLogic.kt`، أو استخدم «طلب رمز آخر».
- تشغيل الشاشتين قد يقلب الشاشة الخارجية. التطبيق يثبّت المحتوى، لكن هذا لم يُختبر إلا على المحاكي.
- المشروع مستقل ولا علاقة له بسامسونج أو بأي مزوّد دفع. استخدمه على مسؤوليتك.

## تطبيقات الشاشة الخارجية
مجموعة تطبيقات صغيرة هدفها أن تستخدم هاتفك من الشاشة الخارجية، دون الدخول إلى الشاشة الداخلية:

- **USSD خارجي** (هذا التطبيق): رموز USSD والتحويل.
- [رد خارجي](https://github.com/DevePlus/CallCover): المكالمات.

</div>

---

# UssdCover (English)

Use USSD codes from the **cover screen only** on a Galaxy Z Flip, without unfolding it. The system shows the USSD dialog on the inner display; this app mirrors it to the cover screen and relays your reply.

- Own number pad, transfer form, saved codes, SIM choice. The interface is in Arabic.
- Optional saved PIN (Android Keystore), typed at most once per session. Confirming a payment always needs your tap.
- No internet permission. See the [privacy policy](PRIVACY.md). Nothing is read before you accept the in-app disclosure.

**How it works**
- An accessibility service finds the phone app's USSD dialog, reads it, fills its field and presses its button.
- While folded, One UI turns the inner display off and hides its windows from accessibility services. During a session the app therefore asks for Samsung's dual-screen state through `androidx.window.extensions`. The library declines this while folded, so the request is made from a fresh library instance and the system decides (`DualScreen.kt`). This relies on current One UI behaviour and may break with an update.

**Tested on** Galaxy Z Flip 4 (SM-F721B), Android 14, One UI 6.1 only. The orientation fix was tested only on an emulator. The transfer form targets one service (`*370*1*1*…`); change `transferCode` in `UssdLogic.kt` for others.

**Build** (JDK 21, Android SDK 36)

```
./gradlew :app:assembleRelease :app:bundleRelease :app:testDebugUnitTest
```

`mock/` is a fake carrier app. `test/*.sh` run the whole flow against it on `emulator-5554` with a second display.

Part of a small set of cover-screen apps, with [CallCover](https://github.com/DevePlus/CallCover). Not affiliated with Samsung or any payment provider. Use at your own risk. [MIT](LICENSE).
