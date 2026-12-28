package ps.ussdcover

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager

object Dialer {
    private fun granted(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun canDial(c: Context) = granted(c, android.Manifest.permission.CALL_PHONE)

    @SuppressLint("MissingPermission")
    fun sims(c: Context): List<PhoneAccountHandle> =
        if (!granted(c, android.Manifest.permission.READ_PHONE_STATE)) emptyList()
        else runCatching { c.getSystemService(TelecomManager::class.java).callCapablePhoneAccounts }.getOrDefault(emptyList())

    /** Choosing the SIM here avoids the system SIM picker, which would open on the broken screen. */
    @SuppressLint("MissingPermission")
    fun dial(c: Context, code: String, simIndex: Int): String? {
        if (!canDial(c)) return "إذن الاتصال غير ممنوح"
        val extras = Bundle()
        sims(c).getOrNull(simIndex)?.let { extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, it) }
        return runCatching {
            c.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", code, null), extras)
        }.exceptionOrNull()?.let { Diag.log("placeCall failed: ${it.javaClass.simpleName}"); "تعذر الاتصال" }
    }
}
