package et.suqi.app.data.auth

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.browser.customtabs.CustomTabsIntent
import et.suqi.app.BuildConfig
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Telegram OpenID Connect, authorization code + PKCE. The app only gets a code; the server
 * exchanges it, so the client secret is never in the APK.
 * The verifier is persisted so login survives the app being killed while the browser is open.
 */
object TelegramAuth {
    val redirectUri: String
        get() = "https://app${BuildConfig.TELEGRAM_CLIENT_ID}-login.tg.dev/tglogin"

    fun start(context: Context) {
        val verifier = random()
        val state = random()
        prefs(context).edit().putString("verifier", verifier).putString("state", state).apply()
        val challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val url = Uri.parse("https://oauth.telegram.org/auth").buildUpon()
            .appendQueryParameter("client_id", BuildConfig.TELEGRAM_CLIENT_ID)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", "openid profile phone telegram:bot_access")
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
        CustomTabsIntent.Builder().build().launchUrl(context, url)
    }

    fun isCallback(uri: Uri): Boolean =
        uri.scheme == "https" && uri.host == Uri.parse(redirectUri).host && uri.path == "/tglogin"

    /** Returns the body for POST auth/telegram, or null if this callback is not one we started. */
    fun payload(context: Context, uri: Uri): Map<String, String>? {
        val prefs = prefs(context)
        val verifier = prefs.getString("verifier", null) ?: return null
        if (uri.getQueryParameter("state") != prefs.getString("state", null)) return null
        prefs.edit().clear().apply() // one use
        val code = uri.getQueryParameter("code") ?: return null
        return mapOf("code" to code, "codeVerifier" to verifier, "redirectUri" to redirectUri)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("suqi_tg_login", Context.MODE_PRIVATE)
    private fun random() = encode(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun encode(bytes: ByteArray) =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
}
