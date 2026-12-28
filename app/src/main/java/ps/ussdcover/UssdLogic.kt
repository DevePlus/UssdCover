package ps.ussdcover

/** Pure decision logic, kept free of Android types so it can be unit tested. */
object UssdLogic {
    /** Packages known to host the USSD dialog. Others are only learned right after we dial. */
    val PHONE_PACKAGES = setOf(
        "com.android.phone",
        "com.samsung.android.app.telephonyui",
        "com.android.server.telecom",
        "com.samsung.android.dialer",
        "com.google.android.telecomui",
    )

    private val CANCEL = listOf("إلغاء", "الغاء", "رفض", "إغلاق", "cancel", "dismiss", "close")
    private val SEND = listOf("إرسال", "ارسال", "أرسل", "رد", "موافق", "حسن", "تم", "send", "reply", "ok", "submit")
    private val SECRET = listOf("كلمة", "سري", "الرقم السر", "رمز", "مرور", "pin", "password", "passcode")

    class Btn(val label: String, val id: String?)

    private fun matches(label: String, words: List<String>) =
        label.trim().lowercase().let { l -> words.any { l == it || l.startsWith("$it ") } }

    /** Index of the button that cancels, or -1 when nothing clearly cancels. */
    fun cancelIndex(buttons: List<Btn>): Int {
        buttons.indexOfFirst { matches(it.label, CANCEL) }.let { if (it >= 0) return it }
        return buttons.indexOfFirst { it.id == "android:id/button2" }
    }

    /** Index of the button that submits, or -1 when ambiguous: we never guess on a payment. */
    fun sendIndex(buttons: List<Btn>): Int {
        buttons.indexOfFirst { matches(it.label, SEND) }.let { if (it >= 0) return it }
        val cancel = cancelIndex(buttons)
        buttons.indexOfFirst { it.id == "android:id/button1" }.let { if (it >= 0 && it != cancel) return it }
        val rest = buttons.indices.filter { it != cancel }
        return rest.singleOrNull() ?: -1
    }

    private val PIN = listOf("الرقم السر", "رقم سري", "الرمز السر", "كلمة السر", "كلمة المرور", "كلمه المرور", "كلمه السر", "pin", "password")

    /** Stricter than [looksSecret]: decides whether the saved PIN may be typed without a tap. */
    fun isPinPrompt(message: String) = message.lowercase().let { m -> PIN.any { it in m } }

    /** *370*1*1*05XXXXXXXX*Y#, or null unless there are exactly 8 digits and a whole amount above zero. */
    fun transferCode(phoneRest: String, amount: String): String? =
        if (Regex("[0-9]{8}").matches(phoneRest) && Regex("[1-9][0-9]{0,5}").matches(amount)) "*370*1*1*05$phoneRest*$amount#" else null

    fun looksSecret(message: String) = message.lowercase().let { m -> SECRET.any { it in m } }
}
