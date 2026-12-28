# Privacy policy / سياسة الخصوصية

App: USSD خارجي (UssdCover), `ps.ussdcover`. Developer: Developers Plus. Effective: 28 December 2026.

## English

**Summary:** the app has no internet permission. It does not collect, send, sell or share any data. There are no ads, analytics or accounts.

| Data | Why it is used | Where it stays |
| --- | --- | --- |
| Text of the USSD dialog shown by the phone app (may include names, amounts, balances), read through the AccessibilityService API | To show it on the cover screen and relay your reply | In memory only, during the session |
| PIN, only if you choose to save it | To enter it once in a transfer you start | On your phone, encrypted with an Android Keystore key |
| Codes you save and your SIM choice | Quick dialling | On your phone |
| Phone number and amount you type | To build the USSD code | In memory only |
| Diagnostic log: package names, window structure, display state; never dialog text or what you type | Troubleshooting | In memory and the phone's system log |

**Accessibility.** The service reads nothing until you accept the in-app disclosure. It reads only the windows of the system phone app; events and windows of other apps are ignored. It confirms a payment only when you tap.

**Your operator.** The code you dial and your replies go to your mobile operator over the phone network, as with any USSD call. Its own policy applies.

**Permissions.** Phone calls: to dial the code. Phone state: to list the SIM cards.

**Deleting data.** «المزيد» (More) → «حذف كلمة المرور» deletes the PIN. «سحب الموافقة» deletes the PIN and turns the service off. Uninstalling removes everything. App data is excluded from backup.

**Contact.** [Open an issue](https://github.com/DevePlus/UssdCover/issues). Do not include PINs or personal data.

<div dir="rtl">

## العربية

**الخلاصة:** لا يملك التطبيق إذن الإنترنت، ولا يجمع أي بيانات ولا يرسلها ولا يبيعها ولا يشاركها. لا إعلانات ولا تحليلات ولا حسابات.

- **نص نافذة USSD** (قد يتضمن أسماء ومبالغ وأرصدة): يُقرأ عبر خدمة إمكانية الوصول لعرضه على الشاشة الخارجية ونقل ردك، ويبقى في الذاكرة أثناء العملية فقط.
- **كلمة المرور**، إذا اخترت حفظها: تُحفظ على هاتفك مشفّرة بمفتاح Android Keystore، وتُدخل مرة واحدة في التحويل الذي تبدؤه.
- **الرموز المحفوظة واختيار الشريحة:** على هاتفك فقط.
- **رقم الجوال والمبلغ:** في الذاكرة فقط لتكوين الرمز.
- **سجل التشخيص:** أسماء الحزم وبنية النوافذ وحالة الشاشات، دون نص النوافذ أو ما تكتبه. يبقى في الذاكرة وسجل النظام على الهاتف.

**إمكانية الوصول:** لا تقرأ الخدمة شيئاً قبل موافقتك على الإفصاح داخل التطبيق. تقرأ نوافذ تطبيق الهاتف في النظام فقط، وتتجاهل نوافذ التطبيقات الأخرى. ولا يُؤكَّد أي دفع إلا بضغطتك.

**شركة الاتصالات:** يصل الرمز وردودك إلى شركتك عبر شبكة الهاتف كأي اتصال USSD، وتنطبق سياستها.

**حذف البيانات:** «المزيد ← حذف كلمة المرور»، أو «سحب الموافقة» لحذفها وإيقاف الخدمة، أو إزالة التطبيق لحذف كل شيء.

**التواصل:** [صفحة المشروع](https://github.com/DevePlus/UssdCover/issues). لا ترسل كلمات مرور أو بيانات شخصية.

</div>
