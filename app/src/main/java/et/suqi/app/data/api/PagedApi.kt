package et.suqi.app.data.api

import et.suqi.app.data.model.ApiResponse
import et.suqi.app.data.model.NotificationDto
import et.suqi.app.data.model.OrderDto
import et.suqi.app.data.model.ProductDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/** Remote-only calls that carry page/per. With `page` present the network layer does not auto-merge pages. */
interface PagedApi {
    @GET("orders")
    suspend fun orders(@Query("page") page: Int, @Query("per") per: Int = 30): ApiResponse<List<OrderDto>>

    @GET("notifications")
    suspend fun notifications(@Query("page") page: Int, @Query("per") per: Int = 30): ApiResponse<List<NotificationDto>>

    @GET("products")
    suspend fun products(
        @Query("page") page: Int,
        @Query("categoryId") categoryId: String? = null,
        @Query("subCategory") subCategory: String? = null,
        @Query("query") query: String? = null,
        @Query("shopId") shopId: String? = null,
        @Query("inStockOnly") inStockOnly: Boolean = false,
        @Query("sortBy") sortBy: String = "POPULAR",
        @Query("per") per: Int = 30
    ): ApiResponse<List<ProductDto>>

    @POST("orders/{id}/dispute")
    suspend fun dispute(@Path("id") id: String, @Body body: Map<String, String>): ApiResponse<OrderDto>
}
