package et.suqi.app.data.repository

import android.content.Context
import et.suqi.app.data.api.BackendConfig
import et.suqi.app.data.api.DevDiagnosticsLog
import et.suqi.app.data.api.SuqiApiService
import et.suqi.app.data.api.SuqiEndpoints
import et.suqi.app.data.backend.BuiltinBackendFactory
import et.suqi.app.data.local.SuqiDatabase
import et.suqi.app.data.model.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import et.suqi.app.BuildConfig
import et.suqi.app.data.api.Network
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

class SuqiRepository private constructor(context: Context) {

    private val appContext = context.applicationContext
    val auth by lazy { AuthRepository(appContext) { refreshCartCount() } }

    suspend fun registerPushToken(token: String) = auth.pushToken(token)

    private val builtinBackend: SuqiApiService by lazy { BuiltinBackendFactory.create(SuqiDatabase.getInstance(appContext)) }

    @Volatile
    private var cachedRemoteUrl: String = ""
    @Volatile
    private var cachedRemoteService: SuqiApiService? = null

    private fun normalizedBaseUrl(raw: String): String {
        val trimmed = raw.trim().ifBlank { SuqiEndpoints.BASE_URL }
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) trimmed else "https://$trimmed"
        return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
    }

    private fun getOrCreateRemoteService(): SuqiApiService {
        val targetUrl = normalizedBaseUrl(BackendConfig.customBaseUrl)
        val existing = cachedRemoteService
        if (existing != null && cachedRemoteUrl == targetUrl) {
            return existing
        }
        return synchronized(this) {
            val current = cachedRemoteService
            if (current != null && cachedRemoteUrl == targetUrl) {
                current
            } else {
                val logging = HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
                val client = if (BuildConfig.DEBUG) {
                    Network.client(appContext, DevDiagnosticsLog.diagnosticsInterceptor, logging)
                } else {
                    Network.client(appContext)
                }
                Retrofit.Builder()
                    .baseUrl(targetUrl)
                    .client(client)
                    .addConverterFactory(MoshiConverterFactory.create())
                    .build()
                    .create(SuqiApiService::class.java)
                    .also {
                        cachedRemoteService = it
                        cachedRemoteUrl = targetUrl
                    }
            }
        }
    }

    private val api: SuqiApiService
        get() = if (BackendConfig.useBuiltinSqliteBackend) builtinBackend else getOrCreateRemoteService()

    private suspend fun <T> callApi(operation: String, block: suspend SuqiApiService.() -> ApiResponse<T>): ApiResponse<T> {
        val startNs = System.nanoTime()
        val target = if (BackendConfig.useBuiltinSqliteBackend) "BuiltinSQLite" else normalizedBaseUrl(BackendConfig.customBaseUrl)
        return try {
            val res = api.block()
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            if (BackendConfig.useBuiltinSqliteBackend) {
                DevDiagnosticsLog.record(
                    operation = operation,
                    target = target,
                    success = res.success,
                    durationMs = elapsedMs,
                    detail = res.message ?: if (res.success) "OK" else "Failed"
                )
            }
            res
        } catch (t: Throwable) {
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            DevDiagnosticsLog.record(
                operation = operation,
                target = target,
                success = false,
                durationMs = elapsedMs,
                detail = t.message ?: t.javaClass.simpleName
            )
            ApiResponse(success = false, message = t.message ?: "Request failed")
        }
    }

    // Reactive Cart Count Flow
    private val _cartCount = MutableStateFlow(0)
    val cartCount: Flow<Int> = _cartCount.asStateFlow()

    // Live cart lines so product cards and details can show the quantity already in the cart.
    private val _cartItems = MutableStateFlow<List<CartItemDto>>(emptyList())
    val cartItems: Flow<List<CartItemDto>> = _cartItems.asStateFlow()
    private val cartLock = Mutex()

    suspend fun refreshCartCount() {
        val res = api.getCartItems()
        if (res.success && res.data != null) {
            _cartCount.value = res.data.sumOf { it.quantity }
            _cartItems.value = res.data
        }
    }

    /**
     * Adds or removes [delta] units of a product in the cart, serialized so rapid taps on - / +
     * never race. With [variation] = null it targets the default line (variation "") or, if the
     * product only exists in the cart with a variation, its first line. Reaching 0 removes the line.
     */
    suspend fun changeCartLine(productId: String, delta: Int, variation: String? = null): ApiResponse<Boolean> =
        cartLock.withLock {
            val lines = api.getCartItems().data.orEmpty().filter { it.productId == productId }
            val line = if (variation != null) {
                lines.firstOrNull { it.selectedVariation == variation }
            } else {
                lines.firstOrNull { it.selectedVariation.isEmpty() } ?: lines.firstOrNull()
            }
            val result: ApiResponse<Boolean> = when {
                delta > 0 && line == null -> {
                    val added = api.addToCart(
                        mapOf("productId" to productId, "quantity" to delta, "selectedVariation" to (variation ?: ""))
                    )
                    ApiResponse(success = added.success, data = added.success, message = added.message)
                }
                line == null -> ApiResponse(success = true, data = true)
                delta > 0 && line.quantity + delta > line.stockAvailable ->
                    ApiResponse(success = false, data = false, message = "Only ${line.stockAvailable} items in stock!")
                else -> api.updateCartQuantity(line.id, line.quantity + delta)
            }
            refreshCartCount()
            result
        }

    // User & Auth
    suspend fun getCurrentUser(): ApiResponse<UserDto> {
        // A fresh install has no session yet: every cart/order call on the server needs one.
        if (!BackendConfig.useBuiltinSqliteBackend && Network.tokens(appContext).get() == null) api.loginAsGuest()
        return api.getCurrentUser()
    }
    suspend fun loginWithTelegram(name: String, phone: String): ApiResponse<UserDto> {
        val res = api.loginWithTelegram(mapOf("name" to name, "phone" to phone))
        refreshCartCount()
        return res
    }
    suspend fun loginWithGoogle(name: String, email: String): ApiResponse<UserDto> {
        val res = api.loginWithGoogle(mapOf("name" to name, "email" to email))
        refreshCartCount()
        return res
    }
    suspend fun loginWithPhoneOtp(phone: String, otp: String, name: String = ""): ApiResponse<UserDto> {
        val res = api.loginWithPhoneOtp(mapOf("phone" to phone, "otp" to otp, "name" to name))
        refreshCartCount()
        return res
    }
    suspend fun loginAsGuest(): ApiResponse<UserDto> {
        val res = api.loginAsGuest()
        refreshCartCount()
        return res
    }
    suspend fun adminSignIn(identifier: String, pin: String, tier: String = "OWNER", totp: String = ""): ApiResponse<UserDto> {
        // The server expects password + TOTP; the builtin dev backend keeps the PIN.
        val res = api.adminSignIn(mapOf("identifier" to identifier, "pin" to pin, "password" to pin, "totp" to totp, "tier" to tier))
        refreshCartCount()
        return res
    }
    suspend fun updateUserProfile(payload: Map<String, String>) = api.updateUserProfile(payload)
    suspend fun deleteAccount() = api.deleteAccount()
    suspend fun upgradeToSeller(details: Map<String, String>) = api.upgradeToSeller(details)

    // Marketplace
    suspend fun getProducts(
        query: String? = null,
        categoryId: String? = null,
        subCategory: String? = null,
        shopId: String? = null,
        inStockOnly: Boolean = false,
        sortBy: String = "POPULAR"
    ) = api.getProducts(query, categoryId, subCategory, shopId, inStockOnly, sortBy)

    suspend fun getProductDetails(id: String) = api.getProductDetails(id)
    suspend fun toggleWishlist(id: String) = api.toggleWishlist(id)
    suspend fun getProductQuestions(productId: String) = callApi("GET /products/$productId/questions") { getProductQuestions(productId) }
    suspend fun submitProductQuestion(productId: String, question: String) =
        callApi("POST /products/$productId/questions") { submitProductQuestion(productId, mapOf("question" to question)) }
    suspend fun answerProductQuestion(productId: String, questionId: String, answer: String) =
        callApi("POST /products/$productId/questions/$questionId/answer") { answerProductQuestion(productId, questionId, mapOf("answer" to answer)) }
    suspend fun getShops(filter: String = "ALL", category: String? = null, query: String? = null) =
        api.getShops(filter, category, query)
    suspend fun getShopDetails(id: String) = api.getShopDetails(id)
    suspend fun toggleFollowShop(id: String) = api.toggleFollowShop(id)
    suspend fun getCategories() = api.getCategories()
    suspend fun getPromoBanners(activeOnly: Boolean = true) = api.getPromoBanners(activeOnly)

    // Cart
    suspend fun getCartItems() = api.getCartItems()
    suspend fun addToCart(productId: String, quantity: Int, variation: String): ApiResponse<CartItemDto> {
        val res = api.addToCart(mapOf("productId" to productId, "quantity" to quantity, "selectedVariation" to variation))
        refreshCartCount()
        return res
    }
    suspend fun updateCartQuantity(itemId: Long, quantity: Int): ApiResponse<Boolean> {
        val res = api.updateCartQuantity(itemId, quantity)
        refreshCartCount()
        return res
    }
    suspend fun removeCartItem(itemId: Long): ApiResponse<Boolean> {
        val res = api.removeCartItem(itemId)
        refreshCartCount()
        return res
    }
    suspend fun clearCart(): ApiResponse<Boolean> {
        val res = api.clearCart()
        refreshCartCount()
        return res
    }

    // Orders & Checkout
    suspend fun submitOrder(orderData: Map<String, Any>): ApiResponse<OrderDto> {
        val res = api.submitOrder(orderData)
        refreshCartCount()
        return res
    }
    suspend fun getOrders() = api.getOrders()

    private fun <T> ApiResponse<List<T>>.single() = Page(data.orEmpty(), false, success, message)

    /** Page 1 is also the first load; the dev backend returns everything at once. */
    suspend fun getOrdersPage(page: Int): Page<OrderDto> =
        if (BackendConfig.useBuiltinSqliteBackend) api.getOrders().single() else auth.ordersPage(page)

    suspend fun getNotificationsPage(page: Int): Page<NotificationDto> =
        if (BackendConfig.useBuiltinSqliteBackend) api.getNotifications().single() else auth.notificationsPage(page)

    suspend fun getProductsPage(
        page: Int,
        categoryId: String? = null,
        subCategory: String? = null,
        query: String? = null,
        shopId: String? = null,
        inStockOnly: Boolean = false,
        sortBy: String = "POPULAR"
    ): Page<ProductDto> =
        if (BackendConfig.useBuiltinSqliteBackend) api.getProducts(query, categoryId, subCategory, shopId, inStockOnly, sortBy).single()
        else auth.productsPage(page, categoryId, subCategory, query, shopId, inStockOnly, sortBy)

    suspend fun openDispute(orderId: String, reason: String): ApiResponse<OrderDto> =
        if (BackendConfig.useBuiltinSqliteBackend) ApiResponse(success = false, message = "Disputes need the live server.")
        else auth.openDispute(orderId, reason)
    suspend fun getOrderDetails(orderId: String) = api.getOrderDetails(orderId)
    suspend fun resubmitPayment(orderId: String, payload: Map<String, String>) = api.resubmitPayment(orderId, payload)
    suspend fun cancelOrder(orderId: String) = api.cancelOrder(orderId)

    // Seller Studio
    suspend fun getSellerDashboard() = api.getSellerDashboard()
    suspend fun getSellerProducts() = api.getSellerProducts()
    suspend fun createProduct(data: Map<String, Any>) = api.createProduct(data)
    suspend fun updateProduct(id: String, data: Map<String, Any>) = api.updateProduct(id, data)
    suspend fun updateProductStatus(id: String, status: String) = api.updateProductStatus(id, status)
    suspend fun updateProductStock(id: String, stockQuantity: Int, detailsJson: String? = null): ApiResponse<ProductDto> {
        val payload = buildMap<String, Any> {
            put("stockQuantity", stockQuantity)
            if (detailsJson != null) put("detailsJson", detailsJson)
        }
        return api.updateProductStock(id, payload)
    }
    suspend fun bulkUpdateProducts(ids: List<String>, action: String, value: String? = null): ApiResponse<Int> {
        val payload = buildMap<String, Any> {
            put("ids", ids)
            put("action", action)
            if (value != null) put("value", value)
        }
        return api.bulkUpdateProducts(payload)
    }
    suspend fun duplicateProduct(id: String) = api.duplicateProduct(id)
    suspend fun deleteProduct(id: String) = api.deleteProduct(id)
    suspend fun getSellerOrders() = api.getSellerOrders()
    suspend fun updateSellerOrderStatus(orderId: String, status: String) = api.updateSellerOrderStatus(orderId, status)
    suspend fun getSellerVerificationQueue() = api.getSellerVerificationQueue()
    suspend fun verifyPayment(orderId: String, payload: Map<String, String>) = api.verifyPayment(orderId, payload)
    suspend fun rejectPayment(orderId: String, payload: Map<String, String>) = api.rejectPayment(orderId, payload)
    suspend fun getShopPaymentMethods(shopId: String) = api.getShopPaymentMethods(shopId)
    suspend fun saveShopPaymentMethod(method: ShopPaymentMethodDto) = api.saveShopPaymentMethod(method)
    suspend fun deleteShopPaymentMethod(id: String) = api.deleteShopPaymentMethod(id)
    suspend fun getShopDeliveryOptions(shopId: String) = api.getShopDeliveryOptions(shopId)
    suspend fun saveShopDeliveryOption(option: ShopDeliveryOptionDto) = api.saveShopDeliveryOption(option)
    suspend fun deleteShopDeliveryOption(id: String) = api.deleteShopDeliveryOption(id)
    suspend fun getShopPromotions(shopId: String, includeInactive: Boolean = false) = api.getShopPromotions(shopId, includeInactive)
    suspend fun createPromoCode(promo: PromoCodeDto) = api.createPromoCode(promo)
    suspend fun deletePromoCode(id: String) = api.deletePromoCode(id)
    suspend fun submitSellerVerification(details: Map<String, String>) = api.submitSellerVerification(details)
    suspend fun updateShopSettings(settings: Map<String, Any>) = api.updateShopSettings(settings)

    // Chat, Reviews, Notifications, Addresses, Support
    suspend fun getChatConversations() = api.getChatConversations()
    suspend fun getChatMessages(shopId: String, conversationId: String? = null) = api.getChatMessages(shopId, conversationId)
    suspend fun sendChatMessage(shopId: String, messageData: Map<String, Any>) = api.sendChatMessage(shopId, messageData)
    suspend fun markChatConversationRead(shopId: String, isRead: Boolean, conversationId: String? = null) =
        api.markChatConversationRead(shopId, isRead, conversationId)
    suspend fun getReviews(targetId: String) = api.getReviews(targetId)
    suspend fun submitReview(data: Map<String, Any>) = api.submitReview(data)
    suspend fun getNotifications() = api.getNotifications()
    suspend fun markNotificationRead(id: String, isRead: Boolean) = api.markNotificationRead(id, isRead)
    suspend fun markAllNotificationsRead() = api.markAllNotificationsRead()
    suspend fun deleteNotification(id: String) = api.deleteNotification(id)
    suspend fun getSavedAddresses() = api.getSavedAddresses()
    suspend fun saveAddress(address: SavedAddressDto) = api.saveAddress(address)
    suspend fun deleteSavedAddress(id: String) = api.deleteSavedAddress(id)
    suspend fun submitSupportTicket(ticket: SupportTicketDto) = api.submitSupportTicket(ticket)
    suspend fun getSupportTickets() = api.getSupportTickets()

    // Admin
    suspend fun getAdminSettings() = callApi("GET /admin/settings") { getAdminSettings() }
    suspend fun updateFeatureToggle(feature: String, enabled: Boolean) = callApi("PUT /admin/features") { updateFeatureToggle(feature, enabled) }
    suspend fun getAdminSellerVerificationQueue() = api.getAdminSellerVerificationQueue()
    suspend fun adminVerifySellerDecision(
        shopId: String,
        decision: String,
        reason: String? = null,
        failedKeys: String? = null
    ) = api.adminVerifySellerDecision(shopId, decision, reason, failedKeys)
    suspend fun saveCategory(category: CategoryDto) = api.saveCategory(category)
    suspend fun reorderCategories(orderedIds: List<String>) = api.reorderCategories(orderedIds)
    suspend fun deleteCategory(id: String) = api.deleteCategory(id)
    suspend fun savePromoBanner(banner: PromoBannerDto) = api.savePromoBanner(banner)
    suspend fun reorderPromoBanners(orderedIds: List<String>) = api.reorderPromoBanners(orderedIds)
    suspend fun deletePromoBanner(id: String) = api.deletePromoBanner(id)
    suspend fun updateHomeSectionsConfig(order: List<String>, hidden: List<String>) =
        api.updateHomeSectionsConfig(mapOf("order" to order, "hidden" to hidden))
    suspend fun getItemTypes() = api.getItemTypes()
    suspend fun saveItemType(itemType: ItemTypeDto) = api.saveItemType(itemType)
    suspend fun deleteItemType(id: String) = api.deleteItemType(id)
    suspend fun getOwnerDashboardMetrics(rangeDays: Int = 30) = api.getOwnerDashboardMetrics(rangeDays)
    suspend fun resolveSupportTicket(id: String) = api.resolveSupportTicket(id)
    suspend fun sendAdminBroadcast(title: String, body: String, audience: String = "ALL") =
        api.sendAdminBroadcast(mapOf("title" to title, "body" to body, "audience" to audience))
    suspend fun getFlaggedReviews() = api.getFlaggedReviews()
    suspend fun reportOrModerateReview(payload: Map<String, String>) = api.reportOrModerateReview(payload)
    suspend fun getSubscriptionPlans() = api.getSubscriptionPlans()
    suspend fun saveSubscriptionPlan(plan: SubscriptionPlanDto) = api.saveSubscriptionPlan(plan)
    suspend fun deleteSubscriptionPlan(id: String) = api.deleteSubscriptionPlan(id)

    // Phase 5: Returns & Refunds
    suspend fun getBuyerReturns() = api.getBuyerReturns()
    suspend fun getSellerReturns() = api.getSellerReturns()
    suspend fun getReturnDetails(id: String) = api.getReturnDetails(id)
    suspend fun submitReturnRequest(payload: Map<String, Any>) = api.submitReturnRequest(payload)
    suspend fun decideReturnRequest(id: String, action: String, note: String = "", refundMethod: String = "Telebirr") =
        api.decideReturnRequest(id, mapOf("action" to action, "note" to note, "refundMethod" to refundMethod))

    // Phase 5: Earnings, Payouts & Commissions
    suspend fun getSellerEarningsSummary() = api.getSellerEarningsSummary()
    suspend fun saveShopPayoutAccount(account: PayoutAccountDto) = api.saveShopPayoutAccount(account)
    suspend fun requestSellerPayout(amount: Double) = api.requestSellerPayout(mapOf("amount" to amount))
    suspend fun getAdminFinanceOverview() = api.getAdminFinanceOverview()
    suspend fun saveCommissionConfig(rule: CommissionRuleDto) = api.saveCommissionConfig(rule)
    suspend fun decidePayoutRequest(id: String, decision: String, referenceCode: String = "", note: String = "") =
        api.decidePayoutRequest(id, mapOf("decision" to decision, "referenceCode" to referenceCode, "note" to note))

    // Phase 5: Subscriptions & Pilot
    suspend fun updatePilotConfig(isPilotMode: Boolean, pilotEndDate: String) =
        api.updatePilotConfig(mapOf("isPilotMode" to isPilotMode, "pilotEndDate" to pilotEndDate))
    suspend fun getSubscriptionUpgrades() = api.getSubscriptionUpgrades()
    suspend fun submitSubscriptionUpgrade(
        planId: String,
        billingCycle: String,
        paymentMethodTitle: String,
        transactionReference: String,
        receiptImageUri: String
    ) = api.submitSubscriptionUpgrade(
        mapOf(
            "planId" to planId,
            "billingCycle" to billingCycle,
            "paymentMethodTitle" to paymentMethodTitle,
            "transactionReference" to transactionReference,
            "receiptImageUri" to receiptImageUri
        )
    )
    suspend fun decideSubscriptionUpgrade(id: String, decision: String, note: String = "") =
        api.decideSubscriptionUpgrade(id, mapOf("decision" to decision, "note" to note))
    suspend fun cancelShopSubscription() = api.cancelShopSubscription()

    // Phase 5: Promotions 2.0 & Flash Sales
    suspend fun validatePromoCode(shopId: String, code: String, subtotal: Double, productIds: List<String> = emptyList()) =
        api.validatePromoCode(
            mapOf(
                "shopId" to shopId,
                "code" to code,
                "subtotal" to subtotal,
                "productIds" to productIds
            )
        )
    suspend fun getFlashSales(activeOnly: Boolean = true) = api.getFlashSales(activeOnly)
    suspend fun saveFlashSale(flashSale: FlashSaleDto) = api.saveFlashSale(flashSale)
    suspend fun deleteFlashSale(id: String) = api.deleteFlashSale(id)

    // Phase 5: Seller Analytics
    suspend fun getSellerAnalytics(rangeDays: Int = 7) = api.getSellerAnalytics(rangeDays)

    // Phase 5: Reviews 2.0 & Moderation 2.0
    suspend fun toggleReviewHelpful(reviewId: String) = api.toggleReviewHelpful(reviewId)
    suspend fun replyToReview(reviewId: String, reply: String) = api.replyToReview(reviewId, mapOf("reply" to reply))
    suspend fun bulkModerateReviews(ids: List<String>, action: String, note: String = "") =
        api.bulkModerateReviews(mapOf("ids" to ids, "action" to action, "note" to note))

    // Phase 5: Support Inbox & Broadcast 2.0
    suspend fun getTicketMessages(ticketId: String) = api.getTicketMessages(ticketId)
    suspend fun sendTicketMessage(ticketId: String, message: String, isInternalNote: Boolean = false, senderRole: String? = null) =
        api.sendTicketMessage(
            ticketId,
            buildMap {
                put("message", message)
                put("isInternalNote", isInternalNote)
                if (!senderRole.isNullOrBlank()) put("senderRole", senderRole)
            }
        )
    suspend fun updateSupportTicket(
        ticketId: String,
        status: String? = null,
        priority: String? = null,
        assignedTo: String? = null,
        resolutionSummary: String? = null
    ) = api.updateSupportTicket(
        ticketId,
        buildMap {
            if (status != null) put("status", status)
            if (priority != null) put("priority", priority)
            if (assignedTo != null) put("assignedTo", assignedTo)
            if (resolutionSummary != null) put("resolutionSummary", resolutionSummary)
        }
    )
    suspend fun getAdminBroadcasts() = api.getAdminBroadcasts()
    suspend fun sendAdminBroadcastExtended(payload: Map<String, String>) = api.sendAdminBroadcast(payload)

    // Phase 6: Admin platform management (users, shops, audit log)
    suspend fun getAdminUsers() = api.getAdminUsers()
    suspend fun getAdminUserDetail(id: String) = api.getAdminUserDetail(id)
    suspend fun setUserSuspended(id: String, suspended: Boolean, reason: String = "") =
        api.setUserSuspended(id, buildMap { put("suspended", suspended.toString()); if (reason.isNotBlank()) put("reason", reason) })
    suspend fun resetUserSessions(id: String) = api.resetUserSessions(id)
    suspend fun getAdminUserOrders(id: String) = api.getAdminUserOrders(id)
    suspend fun getAdminShops() = api.getAdminShops()
    suspend fun getAdminShopDetail(id: String) = api.getAdminShopDetail(id)
    suspend fun adminShopAction(id: String, action: String, value: String = "", reason: String = "") =
        api.adminShopAction(id, buildMap { put("action", action); if (value.isNotBlank()) put("value", value); if (reason.isNotBlank()) put("reason", reason) })
    suspend fun saveAdminShopNotes(id: String, notes: String) = api.saveAdminShopNotes(id, mapOf("notes" to notes))
    suspend fun getAuditLog() = api.getAuditLog()

    // Phase 6: seller collections & staff
    suspend fun getShopCollections(shopId: String) = api.getShopCollections(shopId)
    suspend fun getSellerCollections() = api.getSellerCollections()
    suspend fun saveSellerCollection(collection: ShopCollectionDto) = api.saveSellerCollection(collection)
    suspend fun deleteSellerCollection(id: String) = api.deleteSellerCollection(id)
    suspend fun getSellerStaff() = api.getSellerStaff()
    suspend fun saveSellerStaff(staff: ShopStaffDto) = api.saveSellerStaff(staff)
    suspend fun deleteSellerStaff(id: String) = api.deleteSellerStaff(id)

    // Phase 6: admin ops & config
    suspend fun getLocationAreas() = api.getLocationAreas()
    suspend fun saveLocationArea(area: LocationAreaDto) = api.saveLocationArea(area)
    suspend fun deleteLocationArea(id: String) = api.deleteLocationArea(id)
    suspend fun getPaymentProviders() = api.getPaymentProviders()
    suspend fun savePaymentProvider(provider: PaymentProviderDto) = api.savePaymentProvider(provider)
    suspend fun deletePaymentProvider(id: String) = api.deletePaymentProvider(id)
    suspend fun getContentEntries() = api.getContentEntries()
    suspend fun saveContentEntry(entry: ContentEntryDto) = api.saveContentEntry(entry)
    suspend fun getPopularSearches(limit: Int = 8) = api.getPopularSearches(limit)
    suspend fun getUiOptions() = api.getUiOptions()
    /** Enabled cities from admin/locations, in server order (used by broadcast city targeting). */
    suspend fun getCityNames(): List<String> =
        api.getLocationAreas().data.orEmpty()
            .filter { it.level == "CITY" && it.isEnabled }
            .sortedBy { it.sortOrder }
            .map { it.name }
            .distinct()
    suspend fun getPlatformSwitches() = api.getPlatformSwitches()
    suspend fun savePlatformSwitch(id: String, enabled: Boolean, numericValue: Double = 0.0) =
        api.savePlatformSwitch(buildMap { put("id", id); put("isEnabled", enabled); put("numericValue", numericValue) })
    suspend fun getAdminDisputes() = api.getAdminDisputes()
    suspend fun decideDispute(orderId: String, decision: String, note: String, refundAmount: Double = 0.0) =
        api.decideDispute(orderId, buildMap { put("decision", decision); put("note", note); put("refundAmount", refundAmount.toString()) })
    suspend fun getAdminReport(kind: String) = api.getAdminReport(kind)
    suspend fun getDevEnvironment() = callApi("GET /admin/devtools/environment") { getDevEnvironment() }
    suspend fun devDataAction(action: String, value: String = "") =
        callApi("POST /admin/devtools/data ($action)") {
            devDataAction(buildMap { put("action", action); if (value.isNotBlank()) put("value", value) })
        }
    suspend fun updateDevConfig(
        maintenanceMode: Boolean,
        maintenanceMessage: String,
        enforceMinVersion: Boolean,
        minAppVersion: String
    ) = callApi("PUT /admin/devtools/config") {
        updateDevConfig(
            mapOf(
                "maintenanceMode" to maintenanceMode,
                "maintenanceMessage" to maintenanceMessage,
                "enforceMinVersion" to enforceMinVersion,
                "minAppVersion" to minAppVersion
            )
        )
    }
    suspend fun exportDevSnapshot() = callApi("GET /admin/devtools/snapshot") { exportDevSnapshot() }
    suspend fun testDevConnection() = callApi("GET /admin/devtools/test") { testDevConnection() }
    fun currentResolvedBaseUrl(): String = if (BackendConfig.useBuiltinSqliteBackend) "builtin://suqi_marketplace.db" else normalizedBaseUrl(BackendConfig.customBaseUrl)
    suspend fun getProductsLogged(
        query: String? = null,
        categoryId: String? = null,
        subCategory: String? = null,
        shopId: String? = null,
        inStockOnly: Boolean = false,
        sortBy: String = "POPULAR"
    ) = callApi("GET /products") { getProducts(query, categoryId, subCategory, shopId, inStockOnly, sortBy) }

    companion object {
        @Volatile
        private var INSTANCE: SuqiRepository? = null

        @Volatile
        private var INSTANCE_DIR: String? = null

        fun getInstance(context: Context): SuqiRepository {
            val appContext = context.applicationContext
            val dir = runCatching { appContext.filesDir.absolutePath }.getOrDefault("")
            val existing = INSTANCE
            if (existing != null && INSTANCE_DIR == dir) {
                return existing
            }
            return synchronized(this) {
                val current = INSTANCE
                if (current != null && INSTANCE_DIR == dir) {
                    current
                } else {
                    SuqiRepository(appContext).also {
                        INSTANCE = it
                        INSTANCE_DIR = dir
                    }
                }
            }
        }
    }
}
