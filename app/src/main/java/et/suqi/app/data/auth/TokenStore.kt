package et.suqi.app.data.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class Tokens(val access: String, val refresh: String?)

/** Session tokens, AES-GCM encrypted with a non-exportable Android Keystore key. */
class TokenStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("suqi_session", Context.MODE_PRIVATE)

    @Volatile
    private var cached: Tokens? = read()

    fun get(): Tokens? = cached

    @Synchronized
    fun save(tokens: Tokens) {
        cached = tokens
        // If the keystore is unavailable the session stays in memory only; never write plaintext.
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.ENCRYPT_MODE, key()) }
            val data = cipher.doFinal("${tokens.access}\n${tokens.refresh.orEmpty()}".toByteArray())
            prefs.edit().putString("iv", encode(cipher.iv)).putString("data", encode(data)).apply()
        }
    }

    @Synchronized
    fun clear() {
        cached = null
        prefs.edit().clear().apply()
    }

    private fun read(): Tokens? = runCatching {
        val iv = decode(prefs.getString("iv", null) ?: return null)
        val data = decode(prefs.getString("data", null) ?: return null)
        val cipher = Cipher.getInstance(TRANSFORM).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        val parts = String(cipher.doFinal(data)).split("\n")
        Tokens(parts[0], parts.getOrNull(1)?.ifBlank { null })
    }.getOrNull()

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
        }.generateKey()
    }

    private fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun decode(s: String) = Base64.decode(s, Base64.NO_WRAP)

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "suqi_session_key"
        const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
