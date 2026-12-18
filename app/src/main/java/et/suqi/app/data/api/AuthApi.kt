package et.suqi.app.data.api

import et.suqi.app.data.model.ApiResponse
import et.suqi.app.data.model.UserDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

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

    @POST("devices/push-token")
    suspend fun pushToken(@Body body: Map<String, String>): ApiResponse<Boolean>
}
