package et.suqi.app.data.api

import et.suqi.app.data.model.ApiResponse
import et.suqi.app.data.model.UserDto
import com.squareup.moshi.JsonClass
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path

/** Remote-only endpoints. Kept apart so the builtin dev backend does not have to implement them. */
interface AuthApi {
    @GET("auth/nonce")
    suspend fun nonce(): ApiResponse<String>

    @POST("auth/telegram")
    suspend fun telegram(@Body body: Map<String, String>): ApiResponse<UserDto>

    @POST("auth/google")
    suspend fun google(@Body body: Map<String, String>): ApiResponse<UserDto>

    @POST("auth/register")
    suspend fun register(@Body body: Map<String, String>): ApiResponse<Boolean>

    @POST("auth/email/verify")
    suspend fun verifyEmail(@Body body: Map<String, String>): ApiResponse<UserDto>

    @POST("auth/email/resend")
    suspend fun resendCode(@Body body: Map<String, String>): ApiResponse<Boolean>

    @POST("auth/login")
    suspend fun login(@Body body: Map<String, String>): ApiResponse<UserDto>

    @POST("auth/forgot-password")
    suspend fun forgotPassword(@Body body: Map<String, String>): ApiResponse<Boolean>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body body: Map<String, String>): ApiResponse<Boolean>

    @POST("auth/logout")
    suspend fun logout(@Body body: Map<String, String>): ApiResponse<Boolean>

    @POST("staff/redeem")
    suspend fun redeemInvite(@Body body: Map<String, String>): ApiResponse<UserDto>

    @GET("auth/methods")
    suspend fun methods(): ApiResponse<List<String>>

    @GET("auth/sessions")
    suspend fun sessions(): ApiResponse<List<SessionDto>>

    @DELETE("auth/sessions/{id}")
    suspend fun revokeSession(@Path("id") id: String): ApiResponse<Boolean>

    @POST("auth/logout-all")
    suspend fun logoutAll(): ApiResponse<Boolean>

    @POST("auth/password")
    suspend fun changePassword(@Body body: Map<String, String>): ApiResponse<Boolean>

    @POST("auth/link/{provider}")
    suspend fun link(@Path("provider") provider: String, @Body body: Map<String, String>): ApiResponse<Boolean>

    @DELETE("auth/link/{provider}")
    suspend fun unlink(@Path("provider") provider: String): ApiResponse<Boolean>

    @POST("seller/staff/invites")
    suspend fun createStaffInvite(@Body body: Map<String, String>): ApiResponse<StaffInviteDto>

    @POST("devices/push-token")
    suspend fun pushToken(@Body body: Map<String, String>): ApiResponse<Boolean>
}

@JsonClass(generateAdapter = true)
data class SessionDto(
    val id: String,
    val deviceName: String = "",
    val platform: String = "",
    val lastActiveAt: String = "",
    val current: Boolean = false
)

@JsonClass(generateAdapter = true)
data class StaffInviteDto(val code: String, val link: String = "", val expiresAt: String = "")
