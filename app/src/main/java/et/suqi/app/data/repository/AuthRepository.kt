package et.suqi.app.data.repository

import android.app.Activity
import android.net.Uri
import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import et.suqi.app.data.api.AuthApi
import et.suqi.app.data.api.BackendConfig
import et.suqi.app.data.api.Network
import et.suqi.app.data.auth.GoogleAuth
import et.suqi.app.data.auth.TelegramAuth
import et.suqi.app.data.model.ApiResponse
import et.suqi.app.data.model.UserDto
import kotlinx.coroutines.launch
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

/** Sign-in against the real server. The builtin dev backend never reaches this class. */
class AuthRepository(private val context: Context, private val onSessionChanged: suspend () -> Unit) {
    private val api: AuthApi by lazy {
        Retrofit.Builder()
            .baseUrl(BackendConfig.customBaseUrl.trimEnd('/') + "/")
            .client(Network.client(context))
            .addConverterFactory(MoshiConverterFactory.create())
            .build()
            .create(AuthApi::class.java)
    }

    private suspend fun <T> safe(block: suspend () -> ApiResponse<T>): ApiResponse<T> =
        runCatching { block() }.getOrElse { ApiResponse(success = false, message = it.message ?: "Request failed") }

    private suspend fun session(block: suspend () -> ApiResponse<UserDto>): ApiResponse<UserDto> {
        val res = safe(block)
        if (res.success) {
            onSessionChanged()
            runCatching { FirebaseMessaging.getInstance().token.addOnSuccessListener { sendPushTokenAsync(it) } }
        }
        return res
    }

    private fun sendPushTokenAsync(token: String) {
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launchSafely { pushToken(token) }
    }

    suspend fun pushToken(token: String) {
        if (!BackendConfig.useBuiltinSqliteBackend && Network.tokens(context).get() != null) {
            safe { api.pushToken(mapOf("token" to token, "platform" to "android")) }
        }
    }

    suspend fun telegram(callback: Uri): ApiResponse<UserDto> {
        val body = TelegramAuth.payload(context, callback)
            ?: return ApiResponse(success = false, message = "Telegram sign-in was cancelled or expired.")
        return session { api.telegram(body) }
    }

    suspend fun google(activity: Activity): ApiResponse<UserDto> = session {
        val nonce = api.nonce().data ?: error("Could not start Google sign-in")
        api.google(mapOf("idToken" to GoogleAuth.idToken(activity, nonce), "nonce" to nonce))
    }

    suspend fun register(name: String, email: String, password: String) =
        safe { api.register(mapOf("name" to name, "email" to email, "password" to password)) }

    suspend fun verifyEmail(email: String, password: String, code: String) =
        session { api.verifyEmail(mapOf("email" to email, "password" to password, "code" to code)) }

    suspend fun resendCode(email: String) = safe { api.resendCode(mapOf("email" to email)) }

    suspend fun login(email: String, password: String) =
        session { api.login(mapOf("email" to email, "password" to password)) }

    suspend fun forgotPassword(email: String) = safe { api.forgotPassword(mapOf("email" to email)) }

    suspend fun resetPassword(email: String, password: String, code: String) =
        safe { api.resetPassword(mapOf("email" to email, "password" to password, "code" to code)) }

    suspend fun redeemInvite(code: String) = session { api.redeemInvite(mapOf("code" to code)) }

    /** Revokes this session on the server (and unregisters push), then forgets the tokens. */
    suspend fun logout() {
        if (BackendConfig.useBuiltinSqliteBackend) return
        val push = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { com.google.android.gms.tasks.Tasks.await(FirebaseMessaging.getInstance().token, 3, java.util.concurrent.TimeUnit.SECONDS) } }
        safe { api.logout(mapOf("pushToken" to push.getOrNull().orEmpty())) }
        Network.tokens(context).clear()
    }
}

private fun kotlinx.coroutines.CoroutineScope.launchSafely(block: suspend () -> Unit) {
    launch { runCatching { block() } }
}
