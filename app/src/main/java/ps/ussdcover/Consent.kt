package ps.ussdcover

import android.content.Context

/** Until the user accepts the in-app disclosure, the accessibility service reads nothing. */
object Consent {
    private const val VERSION = 1 // raise when what the service reads or does changes
    private fun prefs(c: Context) = c.getSharedPreferences("consent", Context.MODE_PRIVATE)
    fun given(c: Context) = prefs(c).getInt("accepted", 0) >= VERSION
    fun accept(c: Context) = prefs(c).edit().putInt("accepted", VERSION).apply()
    fun withdraw(c: Context) = prefs(c).edit().clear().apply()
}
