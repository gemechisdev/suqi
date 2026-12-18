package et.suqi.app.data.api

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.Settings
import et.suqi.app.data.auth.TokenStore
import et.suqi.app.data.auth.Tokens
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.Route
import okio.Buffer
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private class UploadException(message: String) : IOException(message)

/**
 * One OkHttp client for every remote call. Interceptor order matters:
 * errors -> session capture -> headers/idempotency -> upload of local files -> (OkHttp) -> authenticator.
 */
object Network {
    /** Error codes the whole app reacts to: SUSPENDED, MAINTENANCE, RATE_LIMITED, SESSION_LOST, NETWORK. */
    private val _events = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    private val JSON = "application/json".toMediaType()

    @Volatile
    private var tokenStore: TokenStore? = null

    fun tokens(context: Context): TokenStore =
        tokenStore ?: synchronized(this) { tokenStore ?: TokenStore(context).also { tokenStore = it } }

    fun client(context: Context, vararg extra: Interceptor): OkHttpClient {
        val app = context.applicationContext
        val store = tokens(app)
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .addInterceptor(errors)
            .addInterceptor(mergePages)
            .addInterceptor(captureSession(store))
            .addInterceptor(headers(app, store))
        val uploader = builder.build()
        builder.addInterceptor(uploadLocalFiles(app, uploader)).authenticator(refresher(store))
        extra.forEach { builder.addInterceptor(it) }
        return builder.build()
    }

    /** The bearer token must never reach third-party hosts (Coil loads external images with this client). */
    private fun isApi(request: Request): Boolean {
        val api = BackendConfig.customBaseUrl.toHttpUrlOrNull() ?: return false
        return request.url.host == api.host && request.url.port == api.port
    }

    private fun headers(context: Context, store: TokenStore) = Interceptor { chain ->
        val request = chain.request()
        if (!isApi(request)) return@Interceptor chain.proceed(request)
        val builder = request.newBuilder()
            .header("Accept", "application/json")
            .header("X-Platform", "android")
            .header("X-Device-Name", "${Build.MANUFACTURER} ${Build.MODEL}".filter { it.code in 32..126 })
            .header("X-Device-Id", Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty())
        store.get()?.let { builder.header("Authorization", "Bearer ${it.access}") }
        val path = request.url.encodedPath
        if (request.method == "POST" && (path.endsWith("/orders") || path.endsWith("/resubmit-payment"))) {
            // Derived from the payload, so a retry of the same checkout carries the same key.
            val body = Buffer().also { request.body?.writeTo(it) }.readByteArray()
            val hash = MessageDigest.getInstance("SHA-256").digest(body).joinToString("") { "%02x".format(it) }
            builder.header("Idempotency-Key", hash)
        }
        chain.proceed(builder.build())
    }

    /** Lists come back in pages of up to 100; fetch the rest so screens that never "load more" still see every row. */
    private val mergePages = Interceptor { chain ->
        val request = chain.request()
        val first = chain.proceed(request)
        if (request.method != "GET" || !isApi(request) || request.url.queryParameter("page") != null || !first.isSuccessful) {
            return@Interceptor first
        }
        val json = runCatching { JSONObject(first.peekBody(16L * 1024 * 1024).string()) }.getOrNull()
        val data = json?.optJSONArray("data")
        if (json == null || data == null || json.optJSONObject("meta")?.optBoolean("hasMore") != true) return@Interceptor first
        first.close()
        var page = 2
        var more = true
        while (more && page <= 10) {
            val next = chain.proceed(request.newBuilder().url(request.url.newBuilder().setQueryParameter("page", "$page").build()).build())
            val body = next.use { JSONObject(it.body?.string().orEmpty()) }
            body.optJSONArray("data")?.let { rows -> for (i in 0 until rows.length()) data.put(rows.get(i)) }
            more = body.optJSONObject("meta")?.optBoolean("hasMore") == true
            page++
        }
        json.remove("meta")
        first.newBuilder().body(json.toString().toResponseBody(JSON)).build()
    }

    /** Any response carrying an `auth` object updates the stored session. */
    private fun captureSession(store: TokenStore) = Interceptor { chain ->
        val response = chain.proceed(chain.request())
        if (isApi(response.request) && response.request.url.encodedPath.contains("/auth/") && response.isSuccessful) {
            val auth = runCatching { JSONObject(response.peekBody(64 * 1024).string()).optJSONObject("auth") }.getOrNull()
            if (auth != null) {
                val refresh = if (auth.isNull("refreshToken")) null else auth.optString("refreshToken")
                store.save(Tokens(auth.getString("accessToken"), refresh))
            }
        }
        response
    }

    /** Turns timeouts, no network and HTTP errors into the normal envelope, so no call can crash the app. */
    private val errors = Interceptor { chain ->
        val request = chain.request()
        if (!isApi(request)) return@Interceptor chain.proceed(request)
        fun envelope(code: String, message: String) = Response.Builder()
            .request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(JSONObject().put("success", false).put("errorCode", code).put("message", message).toString().toResponseBody(JSON))
            .build()

        val response = try {
            chain.proceed(request)
        } catch (e: UploadException) {
            return@Interceptor envelope("UPLOAD", e.message ?: "Upload failed")
        } catch (e: IOException) {
            val message = "No connection. Check your internet and try again."
            _events.tryEmit("NETWORK" to message)
            return@Interceptor envelope("NETWORK", message)
        }
        val json = runCatching { JSONObject(response.peekBody(512 * 1024).string()) }.getOrNull()
        val code = json?.takeUnless { it.isNull("errorCode") }?.optString("errorCode").orEmpty()
        val message = json?.optString("message").orEmpty()
        if (code == "SUSPENDED" || code == "MAINTENANCE" || code == "RATE_LIMITED") _events.tryEmit(code to message)
        // Binary downloads (private images) keep their real status.
        if (response.isSuccessful || request.url.encodedPath.contains("/media/private/")) return@Interceptor response
        response.close()
        envelope(code.ifBlank { "HTTP_${response.code}" }, message.ifBlank { "Server error. Please try again." })
    }

    /** On 401 TOKEN_EXPIRED: refresh once (single flight) and retry the request. */
    private fun refresher(store: TokenStore) = object : Authenticator {
        private val lock = Any()

        override fun authenticate(route: Route?, response: Response): Request? {
            val request = response.request
            val path = request.url.encodedPath
            if (!isApi(request) || response.priorResponse != null) return null
            if (path.endsWith("/auth/refresh") || path.endsWith("/auth/logout")) return null
            val sent = request.header("Authorization")?.removePrefix("Bearer ") ?: return null

            synchronized(lock) {
                val current = store.get() ?: return null
                if (current.access != sent) return retry(request, current.access) // another thread refreshed
                val refresh = current.refresh
                val base = BackendConfig.customBaseUrl.trimEnd('/')
                try {
                    if (refresh != null) {
                        val body = JSONObject().put("refreshToken", refresh).toString().toRequestBody(JSON)
                        plain.newCall(Request.Builder().url("$base/auth/refresh").post(body).build()).execute().use { res ->
                            if (res.isSuccessful) {
                                val auth = JSONObject(res.body!!.string()).getJSONObject("auth")
                                store.save(Tokens(auth.getString("accessToken"), auth.getString("refreshToken")))
                                return retry(request, auth.getString("accessToken"))
                            }
                            if (res.code != 401) return null // server trouble: keep the session
                        }
                    }
                    // The session is really gone: continue as a new guest, but do not replay the request as them.
                    store.clear()
                    _events.tryEmit("SESSION_LOST" to "Please sign in again.")
                    plain.newCall(Request.Builder().url("$base/auth/guest").post(ByteArray(0).toRequestBody()).build())
                        .execute().use { res ->
                            if (res.isSuccessful) {
                                val auth = JSONObject(res.body!!.string()).getJSONObject("auth")
                                store.save(Tokens(auth.getString("accessToken"), auth.optString("refreshToken")))
                            }
                        }
                } catch (e: IOException) {
                    return null // offline: keep the tokens for later
                }
                return null
            }
        }

        private fun retry(request: Request, access: String) =
            request.newBuilder().header("Authorization", "Bearer $access").build()
    }

    private val plain by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

    // ---- uploads ----------------------------------------------------------------------------------

    private val LOCAL_URI = Regex("""(?:content|file):(?:\\?/){2,3}[^"\\]+""")

    private fun purposeFor(path: String): String? = when {
        path.endsWith("/orders") || path.endsWith("/resubmit-payment") -> "receipt"
        path.endsWith("/seller/verification") -> "verification"
        path.contains("/seller/products") -> "product"
        path.endsWith("/auth/profile") -> "avatar"
        path.endsWith("/seller/shop-settings") -> "logo"
        path.contains("/chat/") -> "chat"
        path.contains("/reviews") -> "review"
        path.contains("/returns") -> "return"
        path.contains("/banners") -> "banner"
        path.contains("/subscriptions/") -> "receipt"
        else -> null
    }

    /** Screens put content:// URIs in request bodies; upload them first and send the server URL instead. */
    private fun uploadLocalFiles(context: Context, uploader: OkHttpClient) = Interceptor { chain ->
        val request = chain.request()
        val body = request.body
        val purpose = purposeFor(request.url.encodedPath)
        if (!isApi(request) || purpose == null || body?.contentType()?.subtype != "json") {
            return@Interceptor chain.proceed(request)
        }
        var text = Buffer().also { body.writeTo(it) }.readUtf8()
        val found = LOCAL_URI.findAll(text).map { it.value }.distinct().toList()
        if (found.isEmpty()) return@Interceptor chain.proceed(request)
        for (raw in found) {
            val url = upload(context, uploader, Uri.parse(raw.replace("\\/", "/")), purpose)
            text = text.replace(raw, url)
        }
        chain.proceed(request.newBuilder().method(request.method, text.toRequestBody(body.contentType())).build())
    }

    private fun upload(context: Context, client: OkHttpClient, uri: Uri, purpose: String): String {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "image/jpeg"
        val raw = mime.startsWith("video/") || mime == "image/gif"
        val bytes = if (raw) {
            resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IOException("Cannot read file")
        } else {
            compress(context, uri)
        }
        val ext = if (raw) mime.substringAfter('/').replace("quicktime", "mov") else "jpg"
        val type = if (raw) mime else "image/jpeg"
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("purpose", purpose)
            .addFormDataPart("file", "upload.$ext", bytes.toRequestBody(type.toMediaType()))
            .build()
        val url = BackendConfig.customBaseUrl.trimEnd('/') + "/media/upload"
        client.newCall(Request.Builder().url(url).post(multipart).build()).execute().use { res ->
            val json = JSONObject(res.body?.string().orEmpty())
            if (!json.optBoolean("success")) throw UploadException(json.optString("message", "Upload failed"))
            return json.getJSONObject("data").getString("url")
        }
    }

    /** At most 1600 px on the long side, JPEG 85. */
    private fun compress(context: Context, uri: Uri): ByteArray {
        val max = 1600
        val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val long = maxOf(info.size.width, info.size.height)
                if (long > max) {
                    decoder.setTargetSize(info.size.width * max / long, info.size.height * max / long)
                }
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > max) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw IOException("Cannot read image")
        }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }
}
