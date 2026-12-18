package et.suqi.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import et.suqi.app.data.model.*
import et.suqi.app.data.repository.SuqiRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class ScreenDestination {
    data object Home : ScreenDestination()
    data object Categories : ScreenDestination()
    data class CategoryListing(val categoryId: String, val categoryName: String) : ScreenDestination()
    data object Search : ScreenDestination()
    data object Shops : ScreenDestination()
    data class ShopStorefront(val shopId: String) : ScreenDestination()
    data class ProductDetails(val productId: String) : ScreenDestination()
    data object Cart : ScreenDestination()
    data class CheckoutDelivery(val shopId: String) : ScreenDestination()
    data class CheckoutPayment(val shopId: String) : ScreenDestination()
    data class OrderSubmitted(val orderReference: String, val orderId: String) : ScreenDestination()
    data object MyOrders : ScreenDestination()
    data class OrderDetails(val orderId: String) : ScreenDestination()
    data object Account : ScreenDestination()
    data object ProfileEdit : ScreenDestination()
    data object Auth : ScreenDestination()
    data object AccountSecurity : ScreenDestination()
    data object Onboarding : ScreenDestination()
    data object BecomeSeller : ScreenDestination()
    data object SellerStudio : ScreenDestination()
    data class AddEditProduct(val productId: String? = null) : ScreenDestination()
    data object ProductManagement : ScreenDestination()
    data object SellerInventory : ScreenDestination()
    data object PaymentMethodsSetup : ScreenDestination()
    data object DeliverySetup : ScreenDestination()
    data object VerificationQueue : ScreenDestination()
    data object SellerOrders : ScreenDestination()
    data class SellerOrderDetail(val orderId: String) : ScreenDestination()
    data object SellerInbox : ScreenDestination()
    data object SellerMore : ScreenDestination()
    data object SellerVerification : ScreenDestination()
    data object Promotions : ScreenDestination()
    data object ShopSettings : ScreenDestination()
    data object ChatList : ScreenDestination()
    data class ChatThread(
        val shopId: String,
        val productContextName: String? = null,
        val productContextPrice: String? = null,
        val productContextImage: String? = null,
        val conversationId: String? = null
    ) : ScreenDestination()
    data object Notifications : ScreenDestination()
    data object NotificationPrefs : ScreenDestination()
    data object AboutApp : ScreenDestination()
    data class TicketThread(val ticketId: String) : ScreenDestination()
    data object SavedAddresses : ScreenDestination()
    data object Wishlist : ScreenDestination()
    data object Following : ScreenDestination()
    data class Reviews(
        val targetId: String,
        val targetName: String,
        val targetType: String,
        val initialStarFilter: Int? = null
    ) : ScreenDestination()
    data object SellerSubscription : ScreenDestination()
    data class ReturnRequest(val orderId: String) : ScreenDestination()
    data class ReturnStatus(val returnId: String) : ScreenDestination()
    data object Deals : ScreenDestination()
    data object BuyerWishlist : ScreenDestination()
    data object BuyerCoupons : ScreenDestination()
    data object BuyerCompare : ScreenDestination()
    data object SellerReturns : ScreenDestination()
    data object SellerEarnings : ScreenDestination()
    data object SellerAnalytics : ScreenDestination()
    data object SellerReviewsQA : ScreenDestination()
    data object SellerCustomers : ScreenDestination()
    data object SellerCollections : ScreenDestination()
    data object SellerStaffAccounts : ScreenDestination()
    data object AdminSignIn : ScreenDestination()
    data object AdminConsole : ScreenDestination()
    data object OwnerDashboard : ScreenDestination()
    data object AdminFeatures : ScreenDestination()
    data object AdminCategories : ScreenDestination()
    data object AdminItemTypes : ScreenDestination()
    data object AdminBanners : ScreenDestination()
    data object AdminModeration : ScreenDestination()
    data object AdminSubscriptionPlans : ScreenDestination()
    data object AdminFinance : ScreenDestination()
    data object AdminSupportInbox : ScreenDestination()
    data object AdminBroadcast : ScreenDestination()
    data object AdminUsers : ScreenDestination()
    data class AdminUserDetail(val userId: String) : ScreenDestination()
    data object AdminShopsManager : ScreenDestination()
    data class AdminShopDetail(val shopId: String) : ScreenDestination()
    data object AdminAuditLog : ScreenDestination()
    data object AdminDevTools : ScreenDestination()
    data object AdminListingsModeration : ScreenDestination()
    data object AdminOrdersDisputes : ScreenDestination()
    data object AdminReportsExports : ScreenDestination()
    data object AdminLocationsManager : ScreenDestination()
    data object AdminPaymentProviders : ScreenDestination()
    data object AdminContentManager : ScreenDestination()
    data object AdminPlatformSwitches : ScreenDestination()
    data object DesignGallery : ScreenDestination()
    data object AppSettings : ScreenDestination()
    data object HelpLegal : ScreenDestination()
}

data class NavEntry(
    val id: String,
    val destination: ScreenDestination
)

class SuqiViewModel(application: Application) : AndroidViewModel(application) {

    val repository = SuqiRepository.getInstance(application)

    private var navSequence = 0L
    private fun nextNavId(): String = "nav_${++navSequence}"

    private val sellerRootDestinations = setOf(
        ScreenDestination.SellerStudio,
        ScreenDestination.SellerOrders,
        ScreenDestination.ProductManagement,
        ScreenDestination.SellerInbox,
        ScreenDestination.SellerMore
    )

    // Navigation Stack with unique entry IDs for SaveableStateHolder state & scroll preservation
    private val initialHomeEntry = NavEntry(nextNavId(), ScreenDestination.Home)
    private val _navStack = MutableStateFlow<List<NavEntry>>(listOf(initialHomeEntry))
    val navBackStack: StateFlow<List<NavEntry>> = _navStack.asStateFlow()

    private val _currentNavEntry = MutableStateFlow(initialHomeEntry)
    val currentNavEntry: StateFlow<NavEntry> = _currentNavEntry.asStateFlow()

    private val _currentScreenState = MutableStateFlow<ScreenDestination>(ScreenDestination.Home)
    val screen: StateFlow<ScreenDestination> = _currentScreenState.asStateFlow()

    private val _disposedNavIds = MutableStateFlow<Set<String>>(emptySet())
    val disposedNavIds: StateFlow<Set<String>> = _disposedNavIds.asStateFlow()

    fun acknowledgeDisposedNavIds(ids: Set<String>) {
        if (ids.isEmpty()) return
        _disposedNavIds.value = _disposedNavIds.value - ids
    }

    private fun updateNavStack(next: List<NavEntry>) {
        val prev = _navStack.value
        val normalized = next.ifEmpty { listOf(NavEntry(nextNavId(), ScreenDestination.Home)) }
        val keptIds = normalized.mapTo(HashSet()) { it.id }
        val removedIds = prev.map { it.id }.filter { it !in keptIds }
        if (removedIds.isNotEmpty()) {
            _disposedNavIds.value = _disposedNavIds.value + removedIds
        }
        _navStack.value = normalized
        val top = normalized.last()
        _currentNavEntry.value = top
        _currentScreenState.value = top.destination
    }

    fun navigate(destination: ScreenDestination) {
        val currentList = _navStack.value
        if (currentList.lastOrNull()?.destination == destination) return
        updateNavStack(currentList + NavEntry(nextNavId(), destination))
    }

    fun switchBuyerTab(destination: ScreenDestination) {
        val currentList = _navStack.value
        if (currentList.lastOrNull()?.destination == destination) return
        val homeRoot = currentList.firstOrNull { it.destination == ScreenDestination.Home }
            ?: NavEntry(nextNavId(), ScreenDestination.Home)
        if (destination == ScreenDestination.Home) {
            updateNavStack(listOf(homeRoot))
        } else {
            updateNavStack(listOf(homeRoot, NavEntry(nextNavId(), destination)))
        }
    }

    fun switchSellerTab(destination: ScreenDestination) {
        val currentList = _navStack.value
        if (currentList.lastOrNull()?.destination == destination) return
        val firstSellerIdx = currentList.indexOfFirst { it.destination in sellerRootDestinations }
        val prefix: List<NavEntry>
        val studioEntry: NavEntry
        if (firstSellerIdx >= 0) {
            prefix = currentList.subList(0, firstSellerIdx)
            studioEntry = currentList.getOrNull(firstSellerIdx)
                ?.takeIf { it.destination == ScreenDestination.SellerStudio }
                ?: NavEntry(nextNavId(), ScreenDestination.SellerStudio)
        } else {
            val homeRoot = currentList.firstOrNull { it.destination == ScreenDestination.Home }
                ?: NavEntry(nextNavId(), ScreenDestination.Home)
            prefix = if (currentList.size > 1) {
                currentList
            } else {
                listOf(homeRoot, NavEntry(nextNavId(), ScreenDestination.Account))
            }
            studioEntry = NavEntry(nextNavId(), ScreenDestination.SellerStudio)
        }
        if (destination == ScreenDestination.SellerStudio) {
            updateNavStack(prefix + listOf(studioEntry))
        } else {
            updateNavStack(prefix + listOf(studioEntry, NavEntry(nextNavId(), destination)))
        }
    }

    fun completeAdminSignIn() {
        val currentList = _navStack.value.toMutableList()
        while (currentList.isNotEmpty() && currentList.last().destination in setOf(
                ScreenDestination.AdminSignIn,
                ScreenDestination.AdminConsole,
                ScreenDestination.OwnerDashboard
            )
        ) {
            currentList.removeAt(currentList.lastIndex)
        }
        val prefix = if (currentList.isEmpty()) {
            listOf(
                NavEntry(nextNavId(), ScreenDestination.Home),
                NavEntry(nextNavId(), ScreenDestination.Account)
            )
        } else {
            currentList
        }
        updateNavStack(prefix + NavEntry(nextNavId(), ScreenDestination.AdminConsole))
    }

    private fun isAdminRoute(dest: ScreenDestination): Boolean = when (dest) {
        ScreenDestination.AdminSignIn,
        ScreenDestination.AdminConsole,
        ScreenDestination.OwnerDashboard,
        ScreenDestination.AdminFeatures,
        ScreenDestination.AdminCategories,
        ScreenDestination.AdminItemTypes,
        ScreenDestination.AdminBanners,
        ScreenDestination.AdminModeration,
        ScreenDestination.AdminSubscriptionPlans,
        ScreenDestination.AdminFinance,
        ScreenDestination.AdminSupportInbox,
        ScreenDestination.AdminBroadcast,
        ScreenDestination.AdminUsers,
        is ScreenDestination.AdminUserDetail,
        ScreenDestination.AdminShopsManager,
        is ScreenDestination.AdminShopDetail,
        ScreenDestination.AdminAuditLog,
        ScreenDestination.AdminListingsModeration,
        ScreenDestination.AdminOrdersDisputes,
        ScreenDestination.AdminReportsExports,
        ScreenDestination.AdminLocationsManager,
        ScreenDestination.AdminPaymentProviders,
        ScreenDestination.AdminContentManager,
        ScreenDestination.AdminPlatformSwitches,
        ScreenDestination.AdminDevTools,
        ScreenDestination.DesignGallery -> true
        else -> false
    }

    fun lockAdminSession() {
        setActiveRole("CUSTOMER")
        val currentList = _navStack.value.toMutableList()
        while (currentList.isNotEmpty() && isAdminRoute(currentList.last().destination)) {
            currentList.removeAt(currentList.lastIndex)
        }
        val prefix = if (currentList.isEmpty()) {
            listOf(
                NavEntry(nextNavId(), ScreenDestination.Home),
                NavEntry(nextNavId(), ScreenDestination.Account)
            )
        } else {
            currentList
        }
        updateNavStack(prefix + NavEntry(nextNavId(), ScreenDestination.AdminSignIn))
    }

    fun completeAuth() {
        val currentList = _navStack.value
        if (currentList.size > 1 && currentList.last().destination == ScreenDestination.Auth) {
            goBack()
        } else {
            popToRoot(ScreenDestination.Home)
        }
    }

    fun navigateAfterOrderSubmitted(destination: ScreenDestination.OrderSubmitted) {
        val currentList = _navStack.value.toMutableList()
        while (currentList.isNotEmpty() && (
                currentList.last().destination is ScreenDestination.CheckoutDelivery ||
                    currentList.last().destination is ScreenDestination.CheckoutPayment
                )
        ) {
            currentList.removeAt(currentList.lastIndex)
        }
        updateNavStack(currentList + NavEntry(nextNavId(), destination))
    }

    fun goBack(): Boolean {
        val currentList = _navStack.value
        if (currentList.size > 1) {
            updateNavStack(currentList.dropLast(1))
            return true
        }
        return false
    }

    fun popToRoot(destination: ScreenDestination = ScreenDestination.Home) {
        val reusable = if (destination == ScreenDestination.Home) {
            _navStack.value.firstOrNull { it.destination == ScreenDestination.Home }
        } else {
            null
        }
        updateNavStack(listOf(reusable ?: NavEntry(nextNavId(), destination)))
    }

    // Lightweight In-Memory Screen Caches so returning via Back renders lists immediately at restored scroll offsets
    var cachedHomeProducts: List<ProductDto> = emptyList()
    var cachedHomeShops: List<ShopDto> = emptyList()
    var cachedHomeCategories: List<CategoryDto> = emptyList()
    var cachedHomeBanners: List<PromoBannerDto> = emptyList()
    var cachedAdminSettings: AdminSettingsDto? = null
    var cachedUiOptions: et.suqi.app.data.model.UiOptionsDto? = null
    val cachedCategoryProducts: MutableMap<String, List<ProductDto>> = mutableMapOf()
    var cachedAllProducts: List<ProductDto> = emptyList()
    var cachedAllShops: List<ShopDto> = emptyList()
    var cachedAllCategories: List<CategoryDto> = emptyList()
    val cachedProductDetails: MutableMap<String, ProductDto> = mutableMapOf()
    val cachedProductReviews: MutableMap<String, List<ReviewDto>> = mutableMapOf()
    val cachedProductQuestions: MutableMap<String, List<ProductQuestionDto>> = mutableMapOf()
    val cachedShopDeliveryOptions: MutableMap<String, List<ShopDeliveryOptionDto>> = mutableMapOf()
    val cachedShopsByFilter: MutableMap<String, List<ShopDto>> = mutableMapOf()
    val cachedShopDetails: MutableMap<String, ShopDto> = mutableMapOf()
    val cachedShopProducts: MutableMap<String, List<ProductDto>> = mutableMapOf()
    val cachedShopReviews: MutableMap<String, List<ReviewDto>> = mutableMapOf()
    var cachedBuyerOrders: List<OrderDto> = emptyList()
    var cachedCartItems: List<CartItemDto> = emptyList()
    var cachedNotifications: List<NotificationDto> = emptyList()
    var cachedSavedAddresses: List<SavedAddressDto> = emptyList()
    var cachedFollowedShops: List<ShopDto> = emptyList()
    var cachedBuyerConversations: List<ChatMessageDto> = emptyList()
    var cachedSellerDashboard: Map<String, Any> = emptyMap()
    var cachedSellerQueue: List<OrderDto> = emptyList()
    var cachedSellerOrders: List<OrderDto> = emptyList()
    var cachedSellerProducts: List<ProductDto> = emptyList()
    var cachedSellerConversations: List<ChatMessageDto> = emptyList()
    var cachedAdminAllShops: List<ShopDto> = emptyList()
    var cachedAdminPendingShops: List<ShopDto> = emptyList()
    var cachedAdminFlaggedReviews: List<FlaggedReviewDto> = emptyList()
    var cachedAdminTickets: List<SupportTicketDto> = emptyList()
    var cachedAdminAllOrders: List<OrderDto> = emptyList()
    var cachedAdminItemTypes: List<ItemTypeDto> = emptyList()
    var cachedAdminPlans: List<SubscriptionPlanDto> = emptyList()
    val cachedOwnerMetrics: MutableMap<Int, OwnerDashboardMetricsDto> = mutableMapOf()
    var cachedBuyerReturns: List<ReturnRequestDto> = emptyList()
    var cachedSellerReturns: List<ReturnRequestDto> = emptyList()
    var cachedFlashSales: List<FlashSaleDto> = emptyList()
    val cachedSellerAnalytics: MutableMap<Int, SellerAnalyticsDto> = mutableMapOf()
    var cachedSellerEarnings: SellerEarningsSummaryDto? = null
    var cachedAdminFinance: AdminFinanceOverviewDto? = null
    var cachedAdminBroadcasts: List<AdminBroadcastDto> = emptyList()
    var cachedSubscriptionUpgrades: List<SubscriptionUpgradeDto> = emptyList()

    // Phase 6: admin platform management
    var cachedAdminUsers: List<AdminUserRowDto> = emptyList()
    var cachedAdminShopRows: List<AdminShopRowDto> = emptyList()
    var cachedAuditLog: List<AuditLogEntryDto> = emptyList()
    var cachedAdminDisputes: List<AdminDisputeCaseDto> = emptyList()

    fun clearUserCaches() {
        cachedHomeProducts = emptyList()
        cachedHomeShops = emptyList()
        cachedHomeCategories = emptyList()
        cachedHomeBanners = emptyList()
        cachedAdminSettings = null
        cachedCategoryProducts.clear()
        cachedAllProducts = emptyList()
        cachedAllShops = emptyList()
        cachedAllCategories = emptyList()
        cachedProductDetails.clear()
        cachedProductReviews.clear()
        cachedProductQuestions.clear()
        cachedShopDeliveryOptions.clear()
        cachedShopsByFilter.clear()
        cachedShopDetails.clear()
        cachedShopProducts.clear()
        cachedShopReviews.clear()
        cachedBuyerOrders = emptyList()
        cachedCartItems = emptyList()
        cachedNotifications = emptyList()
        cachedSavedAddresses = emptyList()
        cachedFollowedShops = emptyList()
        cachedBuyerConversations = emptyList()
        cachedSellerDashboard = emptyMap()
        cachedSellerQueue = emptyList()
        cachedSellerOrders = emptyList()
        cachedSellerProducts = emptyList()
        cachedSellerConversations = emptyList()
        cachedAdminAllShops = emptyList()
        cachedAdminPendingShops = emptyList()
        cachedAdminFlaggedReviews = emptyList()
        cachedAdminTickets = emptyList()
        cachedAdminAllOrders = emptyList()
        cachedAdminItemTypes = emptyList()
        cachedAdminPlans = emptyList()
        cachedOwnerMetrics.clear()
        cachedBuyerReturns = emptyList()
        cachedSellerReturns = emptyList()
        cachedFlashSales = emptyList()
        cachedSellerAnalytics.clear()
        cachedSellerEarnings = null
        cachedAdminFinance = null
        cachedAdminBroadcasts = emptyList()
        cachedSubscriptionUpgrades = emptyList()
        cachedAdminUsers = emptyList()
        cachedAdminShopRows = emptyList()
        cachedAuditLog = emptyList()
        cachedAdminDisputes = emptyList()

        _compareProducts.value = emptyList()
        _recentlyViewed.value = emptyList()
        unreadNotificationCount.value = 0
        _guestGateAction.value = null
        _adminConsoleInitialTab.value = "overview"
        activeCheckoutDeliveryAddress.value = ""
        activeCheckoutRecipientName.value = ""
        activeCheckoutRecipientPhone.value = ""
        activeCheckoutDeliveryOption.value = null
        activeCheckoutPaymentMethod.value = null
        activeCheckoutTransactionRef.value = ""
        activeCheckoutPayerIdentifier.value = ""
        activeCheckoutReceiptUri.value = ""
        activeCheckoutTotalAmount.value = 0.0
        activeCheckoutShopPromoCode.value = null
        activeCheckoutItems.value = emptyList()
        activeCheckoutShopId.value = ""
        activeCheckoutShopName.value = ""
    }

    suspend fun signOut(destination: ScreenDestination = ScreenDestination.Home) {
        ++sessionRefreshGeneration
        repository.auth.logout()
        repository.loginAsGuest()
        clearUserCaches()
        _currentUser.value = null
        _activeRole.value = "GUEST"
        _adminTier.value = "NONE"
        lastSessionUserId = null
        // Create a fresh root entry rather than reusing the old Home entry so SaveableStateHolder
        // disposes all previous user screen state.
        updateNavStack(listOf(NavEntry(nextNavId(), destination)))
        refreshSession()
    }

    // Session & Role State (F-02, B-16, A-01)
    private var lastSessionUserId: String? = null
    private var sessionRefreshGeneration = 0L
    private val _currentUser = MutableStateFlow<UserDto?>(null)
    val currentUser: StateFlow<UserDto?> = _currentUser.asStateFlow()

    private val _activeRole = MutableStateFlow("CUSTOMER") // "GUEST", "CUSTOMER", "SELLER", "ADMIN"
    val activeRole: StateFlow<String> = _activeRole.asStateFlow()

    private val _adminTier = MutableStateFlow("NONE") // "OWNER", "ADMIN", "DEVELOPER", "NONE"
    val adminTier: StateFlow<String> = _adminTier.asStateFlow()

    private val _isDeveloperUnlocked = MutableStateFlow(false)
    val isDeveloperUnlocked: StateFlow<Boolean> = _isDeveloperUnlocked.asStateFlow()

    fun unlockDeveloperTools() {
        _isDeveloperUnlocked.value = true
    }

    private val _guestGateAction = MutableStateFlow<String?>(null)
    val guestGateAction: StateFlow<String?> = _guestGateAction.asStateFlow()

    fun requireSignedInOrPrompt(actionLabel: String, onAllowed: () -> Unit) {
        if (_activeRole.value == "GUEST" || _currentUser.value?.role == "GUEST") {
            _guestGateAction.value = actionLabel
        } else {
            onAllowed()
        }
    }

    fun dismissGuestGate() {
        _guestGateAction.value = null
    }

    fun setActiveRole(role: String) {
        _activeRole.value = role
        viewModelScope.launch {
            repository.updateUserProfile(mapOf("activeRole" to role))
        }
    }

    // Connectivity / Offline mode banner toggle (F-05)
    private val _isOffline = MutableStateFlow(false)
    val isOffline: StateFlow<Boolean> = _isOffline.asStateFlow()
    fun setOfflineMode(offline: Boolean) {
        _isOffline.value = offline
    }

    private val _adminConsoleInitialTab = MutableStateFlow("overview")
    val adminConsoleInitialTab: StateFlow<String> = _adminConsoleInitialTab.asStateFlow()

    fun openAdminConsoleTab(tabKey: String = "overview") {
        _adminConsoleInitialTab.value = tabKey
        navigate(ScreenDestination.AdminConsole)
    }

    fun consumeAdminConsoleInitialTab(): String {
        val current = _adminConsoleInitialTab.value
        _adminConsoleInitialTab.value = "overview"
        return current
    }


    // Cart Count
    val cartCount = repository.cartCount
    val cartItems = repository.cartItems

    // Theme Mode: null = system default, true = dark mode, false = light mode
    val isDarkMode = MutableStateFlow<Boolean?>(null)
    fun setDarkMode(dark: Boolean?) {
        isDarkMode.value = dark
    }

    // Unread notification badge count (dynamically loaded from DB, initialized at 0)
    val unreadNotificationCount = MutableStateFlow(0)

    fun refreshUnreadNotifications() {
        viewModelScope.launch {
            try {
                val res = repository.getNotifications()
                if (res.success && res.data != null) {
                    unreadNotificationCount.value = res.data.count { !it.isRead }
                }
            } catch (e: IllegalStateException) {
                if (e.message?.contains("closed", ignoreCase = true) != true) throw e
            }
        }
    }

    fun clearNotificationCount() {
        unreadNotificationCount.value = 0
        viewModelScope.launch {
            repository.markAllNotificationsRead()
        }
    }

    private val prefs = application.getSharedPreferences("suqi_prefs", android.content.Context.MODE_PRIVATE)
    val buyerPrefs = et.suqi.app.data.local.BuyerPreferencesStore(application)

    // Location & Language State
    val selectedRegion = MutableStateFlow("Addis Ababa")
    val selectedCity = MutableStateFlow("Addis Ababa")
    val selectedSubCity = MutableStateFlow("Bole")
    val selectedLanguage = MutableStateFlow(prefs.getString("selected_language", "English") ?: "English")

    fun setSelectedLanguage(language: String) {
        val canonical = when (et.suqi.app.ui.i18n.SuqiLanguage.fromSetting(language)) {
            et.suqi.app.ui.i18n.SuqiLanguage.AM -> "Amharic"
            et.suqi.app.ui.i18n.SuqiLanguage.OM -> "Afaan Oromo"
            et.suqi.app.ui.i18n.SuqiLanguage.EN -> "English"
        }
        selectedLanguage.value = canonical
        prefs.edit().putString("selected_language", canonical).apply()
        viewModelScope.launch {
            repository.updateUserProfile(mapOf("preferredLanguage" to canonical))
        }
    }

    // Active Checkout State for current shop checkout (populated from active user & default address)
    val activeCheckoutDeliveryAddress = MutableStateFlow("")
    val activeCheckoutRecipientName = MutableStateFlow("")
    val activeCheckoutRecipientPhone = MutableStateFlow("")
    val activeCheckoutDeliveryOption = MutableStateFlow<ShopDeliveryOptionDto?>(null)
    val activeCheckoutPaymentMethod = MutableStateFlow<ShopPaymentMethodDto?>(null)
    val activeCheckoutTransactionRef = MutableStateFlow("")
    val activeCheckoutPayerIdentifier = MutableStateFlow("")
    val activeCheckoutReceiptUri = MutableStateFlow("")
    val activeCheckoutTotalAmount = MutableStateFlow(0.0)
    val activeCheckoutShopPromoCode = MutableStateFlow<PromoCodeDto?>(null)
    val activeCheckoutItems = MutableStateFlow<List<CartItemDto>>(emptyList())
    val activeCheckoutShopId = MutableStateFlow("")
    val activeCheckoutShopName = MutableStateFlow("")

    // Admin Settings & Maintenance / Min-Version Gate
    private val _adminSettings = MutableStateFlow(AdminSettingsDto())
    val adminSettings: StateFlow<AdminSettingsDto> = _adminSettings.asStateFlow()

    suspend fun refreshAdminSettings() {
        try {
            val res = repository.getAdminSettings()
            if (res.success && res.data != null) {
                _adminSettings.value = res.data
                cachedAdminSettings = res.data
            }
        } catch (e: IllegalStateException) {
            if (e.message?.contains("closed", ignoreCase = true) != true) throw e
        }
    }

    fun updateAdminSettingsState(settings: AdminSettingsDto) {
        _adminSettings.value = settings
        cachedAdminSettings = settings
    }

    // Compare Products (B-19)
    private val _compareProducts = MutableStateFlow<List<ProductDto>>(emptyList())
    val compareProducts: StateFlow<List<ProductDto>> = _compareProducts.asStateFlow()

    fun toggleCompareProduct(product: ProductDto): Boolean {
        val current = _compareProducts.value
        return if (current.any { it.id == product.id }) {
            _compareProducts.value = current.filterNot { it.id == product.id }
            false
        } else {
            val updated = (listOf(product) + current).distinctBy { it.id }.take(4)
            _compareProducts.value = updated
            true
        }
    }

    fun removeCompareProduct(productId: String) {
        _compareProducts.value = _compareProducts.value.filterNot { it.id == productId }
    }

    fun clearCompareProducts() {
        _compareProducts.value = emptyList()
    }

    // Recently Viewed Products
    private val _recentlyViewed = MutableStateFlow<List<ProductDto>>(emptyList())
    val recentlyViewed: StateFlow<List<ProductDto>> = _recentlyViewed.asStateFlow()

    fun recordProductView(product: ProductDto) {
        // B-18 privacy toggle: when off, nothing is remembered
        if (!buyerPrefs.loadPrivacyPrefs().rememberRecentlyViewed) return
        val current = _recentlyViewed.value.filter { it.id != product.id }.toMutableList()
        current.add(0, product)
        _recentlyViewed.value = current.take(10)
    }

    // Toast message channel
    val toastMessage = MutableStateFlow<String?>(null)
    fun showToast(message: String) {
        toastMessage.value = localizeMessage(message)
    }

    /** Localizes known service messages into the active language; unknown text passes through. */
    fun localizeMessage(message: String?): String =
        et.suqi.app.ui.i18n.SuqiApiMessages.localize(
            message,
            et.suqi.app.ui.i18n.SuqiLanguage.fromSetting(selectedLanguage.value)
        )

    fun localizePlace(name: String?): String =
        et.suqi.app.ui.i18n.SuqiPlaces.localize(
            name,
            et.suqi.app.ui.i18n.SuqiLanguage.fromSetting(selectedLanguage.value)
        )

    fun clearToast() {
        toastMessage.value = null
    }

    /** One-tap add from product cards (quantity 1). The card then shows a - qty + stepper. */
    fun quickAddToCart(product: ProductDto) = changeCartQuantity(product, 1)

    /** Adds ([delta] > 0) or removes ([delta] < 0) units of a product; failures show a toast. */
    fun changeCartQuantity(product: ProductDto, delta: Int) {
        viewModelScope.launch {
            val res = repository.changeCartLine(product.id, delta)
            if (!res.success) {
                val strings = et.suqi.app.ui.i18n.SuqiStringCatalog.forLanguage(
                    et.suqi.app.ui.i18n.SuqiLanguage.fromSetting(selectedLanguage.value)
                )
                showToast(res.message ?: strings.common.failedToAddToast)
            }
        }
    }

    fun refreshSession() {
        val gen = ++sessionRefreshGeneration
        viewModelScope.launch {
            try {
                repository.refreshCartCount()
                val userRes = repository.getCurrentUser()
                if (gen != sessionRefreshGeneration) return@launch
                if (userRes.success && userRes.data != null) {
                    val u = userRes.data
                    val previousUserId = lastSessionUserId ?: _currentUser.value?.id
                    if (previousUserId != null && previousUserId != u.id) {
                        clearUserCaches()
                    }
                    lastSessionUserId = u.id
                    _currentUser.value = u
                    _activeRole.value = u.activeRole.ifBlank { u.role }
                    _adminTier.value = u.adminTier
                    if (u.city.isNotBlank()) selectedCity.value = u.city
                    if (u.subCity.isNotBlank()) selectedSubCity.value = u.subCity
                    if (u.region.isNotBlank()) selectedRegion.value = u.region
                    if (!prefs.contains("selected_language") && u.preferredLanguage.isNotBlank()) {
                        selectedLanguage.value = u.preferredLanguage
                        prefs.edit().putString("selected_language", u.preferredLanguage).apply()
                    }

                    val addrRes = repository.getSavedAddresses()
                    val defAddr = addrRes.data?.firstOrNull { it.isDefault } ?: addrRes.data?.firstOrNull()
                    if (defAddr != null) {
                        activeCheckoutRecipientName.value = defAddr.fullName
                        activeCheckoutRecipientPhone.value = defAddr.phone
                        activeCheckoutDeliveryAddress.value = listOfNotNull(
                            defAddr.streetOrLandmark.takeIf { it.isNotBlank() },
                            defAddr.subCity.takeIf { it.isNotBlank() },
                            defAddr.city.takeIf { it.isNotBlank() }
                        ).joinToString(", ")
                    } else {
                        activeCheckoutRecipientName.value = if (u.role == "GUEST") "" else u.name
                        activeCheckoutRecipientPhone.value = u.phone
                        activeCheckoutDeliveryAddress.value = listOfNotNull(
                            u.subCity.takeIf { it.isNotBlank() },
                            u.city.takeIf { it.isNotBlank() }
                        ).joinToString(", ")
                    }
                }
                refreshUnreadNotifications()
                refreshAdminSettings()
            } catch (e: IllegalStateException) {
                if (e.message?.contains("closed", ignoreCase = true) != true) throw e
            }
        }
    }

    init {
        refreshSession()
        viewModelScope.launch {
            et.suqi.app.data.api.Network.events.collect { (code, message) ->
                showToast(message)
                if (code == "SESSION_LOST" || code == "SUSPENDED") {
                    clearUserCaches()
                    refreshSession()
                }
            }
        }
    }

    /** Bumped when sign-in methods change so the security screen reloads. */
    val securityRefresh = MutableStateFlow(0)

    private fun currentScreenIs(d: ScreenDestination) = currentNavEntry.value.destination == d

    /** Common tail of every server sign-in. */
    fun finishSignIn(res: et.suqi.app.data.model.ApiResponse<et.suqi.app.data.model.UserDto>) {
        if (res.success) {
            refreshSession()
            popToRoot(ScreenDestination.Home)
        } else {
            showToast(res.message ?: "Sign-in failed")
        }
    }

    /** Telegram login callback and suqi://staff-invite/{code}. */
    fun onDeepLink(uri: android.net.Uri) {
        if (et.suqi.app.data.api.BackendConfig.useBuiltinSqliteBackend) return
        viewModelScope.launch {
            if (et.suqi.app.data.auth.TelegramAuth.isCallback(uri)) {
                if (_currentUser.value?.role?.let { it != "GUEST" } == true && currentScreenIs(ScreenDestination.AccountSecurity)) {
                    val res = repository.auth.linkTelegram(uri)
                    showToast(if (res.success) "Telegram added" else res.message.orEmpty())
                    securityRefresh.value++
                } else {
                    finishSignIn(repository.auth.telegram(uri))
                }
            } else if (uri.scheme == "suqi" && uri.host == "staff-invite") {
                val res = repository.auth.redeemInvite(uri.lastPathSegment.orEmpty())
                if (res.success) {
                    finishSignIn(res)
                } else {
                    showToast(res.message.orEmpty())
                    if (_currentUser.value?.role != "CUSTOMER") navigate(ScreenDestination.Auth)
                }
            }
        }
    }
}
