package ps.ussdcover

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The PIN is encrypted with a key that never leaves the phone's Keystore. */
object PinStore {
    private const val ALIAS = "pin"
    private fun prefs(c: Context) = c.getSharedPreferences("pin", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun has(c: Context) = prefs(c).contains("v")
    fun clear(c: Context) = prefs(c).edit().clear().apply()

    fun save(c: Context, pin: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val out = cipher.iv + cipher.doFinal(pin.toByteArray())
        prefs(c).edit().putString("v", Base64.encodeToString(out, Base64.NO_WRAP)).apply()
    }

    fun load(c: Context): String? = runCatching {
        val raw = Base64.decode(prefs(c).getString("v", null) ?: return null, Base64.NO_WRAP)
        Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
            String(doFinal(raw, 12, raw.size - 12))
        }
    }.getOrNull()
}
