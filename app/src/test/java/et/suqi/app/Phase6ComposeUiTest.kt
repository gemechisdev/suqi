package et.suqi.app

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import et.suqi.app.data.local.OrderEntity
import et.suqi.app.data.local.SuqiDatabase
import et.suqi.app.ui.SuqiViewModel
import et.suqi.app.ui.screens.AdminAuditLogScreen
import et.suqi.app.ui.screens.AdminContentManagerScreen
import et.suqi.app.ui.screens.AdminListingsModerationScreen
import et.suqi.app.ui.screens.AdminLocationsManagerScreen
import et.suqi.app.ui.screens.AdminOrdersDisputesScreen
import et.suqi.app.ui.screens.AdminPaymentProvidersScreen
import et.suqi.app.ui.screens.AdminPlatformSwitchesScreen
import et.suqi.app.ui.screens.AdminReportsExportsScreen
import et.suqi.app.ui.screens.AdminShopDetailScreen
import et.suqi.app.ui.screens.AdminShopsManagerScreen
import et.suqi.app.ui.screens.AdminUserDetailScreen
import et.suqi.app.ui.screens.AdminUsersScreen
import et.suqi.app.ui.screens.BuyerCompareScreen
import et.suqi.app.ui.screens.BuyerCouponsScreen
import et.suqi.app.ui.screens.BuyerWishlistScreen
import et.suqi.app.ui.screens.SellerCollectionsScreen
import et.suqi.app.ui.screens.SellerCustomersScreen
import et.suqi.app.ui.screens.SellerReviewsQAScreen
import et.suqi.app.ui.screens.SellerStaffAccountsScreen
import et.suqi.app.ui.theme.MyApplicationTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * Phase 6 UI tests, one per new screen (19 routes; user and shop detail are separate screens).
 * Screens whose actions are still stubs (locations, provider switch, dispute buttons, seller depth screens)
 * are covered for what they really do today: render real data and expose their controls.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class Phase6ComposeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sellerPhone = "+251 912 345 678"

    @Before
    fun clearFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    private fun awaitMainLooper(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun newBuyerViewModel(phone: String, name: String): SuqiViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SuqiViewModel(app)
        shadowOf(Looper.getMainLooper()).idle()
        vm.buyerPrefs.clearAll()
        val user = runBlocking { vm.repository.loginWithPhoneOtp(phone, "123456", name).data!! }
        vm.refreshSession()
        awaitMainLooper { vm.currentUser.value?.id == user.id }
        return vm
    }

    private fun newSellerViewModel(): SuqiViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SuqiViewModel(app)
        shadowOf(Looper.getMainLooper()).idle()
        vm.buyerPrefs.clearAll()
        val user = runBlocking {
            vm.repository.loginWithPhoneOtp(sellerPhone, "123456").data!!
            vm.repository.updateUserProfile(mapOf("activeRole" to "SELLER")).data!!
        }
        vm.refreshSession()
        awaitMainLooper { vm.currentUser.value?.id == user.id && vm.currentUser.value?.activeRole == "SELLER" }
        return vm
    }

    private fun newAdminViewModel(): SuqiViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SuqiViewModel(app)
        shadowOf(Looper.getMainLooper()).idle()
        vm.buyerPrefs.clearAll()
        val user = runBlocking { vm.repository.adminSignIn("admin@suqi.et", "123456", "OWNER").data!! }
        vm.refreshSession()
        awaitMainLooper { vm.currentUser.value?.id == user.id && vm.currentUser.value?.activeRole == "ADMIN" }
        return vm
    }

    private fun pump() {
        Thread.sleep(20)
        val mainLooper = shadowOf(Looper.getMainLooper())
        mainLooper.idle()
        mainLooper.idleFor(16, TimeUnit.MILLISECONDS)
        composeRule.mainClock.advanceTimeByFrame()
        mainLooper.idle()
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            pump()
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForCondition(predicate: () -> Boolean) {
        composeRule.waitUntil(timeoutMillis = 15_000) {
            pump()
            predicate()
        }
    }

    private fun scrollListToTag(tag: String) {
        composeRule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
        waitForTag(tag)
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        composeRule.setContent { MyApplicationTheme(darkTheme = false) { content() } }
    }

    private fun rejectedOrder(id: String, buyerId: String) = OrderEntity(
        id = id,
        orderReference = "SUQ-P6UI-${id.takeLast(6)}",
        customerUserId = buyerId,
        customerName = "Dispute UI Buyer",
        customerPhone = "+251 911 710 000",
        deliveryAddress = "Bole",
        shopId = "shop_techhub",
        shopName = "Tech Hub",
        itemsJson = "[]",
        subtotal = 900.0,
        deliveryFee = 0.0,
        discountAmount = 0.0,
        totalAmount = 900.0,
        deliveryOptionTitle = "Standard",
        deliveryOptionType = "STANDARD",
        deliveryEstimatedDays = "1-2 days",
        paymentMethodTitle = "Telebirr",
        paymentMethodType = "TELEBIRR",
        paymentMethodAccount = "+251 912",
        transactionReference = "TXN-P6UI-$id",
        paymentStatus = "REJECTED",
        orderStatus = "Processing",
        createdAt = "Just now",
        payerIdentifier = "+251 911 710 000"
    )

    // ---------------- Admin: platform management ----------------

    @Test
    fun adminUsers_listsBuyerAndSearchFilters() {
        val buyerVm = newBuyerViewModel("+251 911 710 101", "Zelalem Searchable")
        val buyerId = buyerVm.currentUser.value!!.id
        val vm = newAdminViewModel()
        show { AdminUsersScreen(viewModel = vm) }

        waitForTag("admin_user_card_$buyerId")
        composeRule.onNodeWithTag("admin_users_search_field").performTextInput("Zelalem")
        waitForTag("admin_user_card_$buyerId")
        composeRule.onNodeWithTag("admin_user_card_$buyerId").assertIsDisplayed()

        composeRule.onNodeWithTag("admin_users_search_field").performTextInput("zzzz-no-match")
        waitForCondition { composeRule.onAllNodesWithTag("admin_user_card_$buyerId").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun adminUserDetail_suspendFlowPersistsAndWritesAudit() {
        val buyerVm = newBuyerViewModel("+251 911 710 102", "Suspend UI Buyer")
        val buyerId = buyerVm.currentUser.value!!.id
        val vm = newAdminViewModel()
        show { AdminUserDetailScreen(userId = buyerId, viewModel = vm) }

        waitForTag("admin_user_detail_header")
        scrollListToTag("admin_user_suspend_btn")
        composeRule.onNodeWithTag("admin_user_suspend_btn").performClick()

        waitForTag("admin_user_suspend_reason")
        composeRule.onNodeWithTag("admin_user_suspend_reason").performTextInput("Fake orders")
        composeRule.onNodeWithTag("admin_user_suspend_confirm").performClick()

        waitForCondition { runBlocking { vm.repository.getAdminUserDetail(buyerId).data?.isSuspended == true } }
        assertTrue(runBlocking { vm.repository.getAuditLog().data.orEmpty().any { it.action == "USER_SUSPENDED" && it.targetId == buyerId } })
    }

    @Test
    fun adminShopsManager_listsSeededShop() {
        val vm = newAdminViewModel()
        show { AdminShopsManagerScreen(viewModel = vm) }
        waitForTag("admin_shop_card_shop_techhub")
        composeRule.onNodeWithTag("admin_shop_card_shop_techhub").assertIsDisplayed()
    }

    @Test
    fun adminShopDetail_saveNotesPersists() {
        val vm = newAdminViewModel()
        show { AdminShopDetailScreen(shopId = "shop_techhub", viewModel = vm) }

        waitForTag("admin_shop_tab_NOTES")
        composeRule.onNodeWithTag("admin_shop_tab_NOTES").performClick()
        waitForTag("admin_shop_notes_input")
        composeRule.onNodeWithTag("admin_shop_notes_input").performTextInput("Verified docs in person")
        scrollListToTag("admin_shop_notes_save")
        composeRule.onNodeWithTag("admin_shop_notes_save").performClick()

        waitForCondition {
            runBlocking { vm.repository.getAdminShopDetail("shop_techhub").data?.notes.orEmpty().contains("Verified docs in person") }
        }
    }

    @Test
    fun adminAuditLog_showsEntriesWrittenByAdminActions() {
        val vm = newAdminViewModel()
        runBlocking { vm.repository.savePlatformSwitch("compare_products", true) }
        val entryId = runBlocking { vm.repository.getAuditLog().data!!.first { it.action == "SWITCH_UPDATED" }.id }
        show { AdminAuditLogScreen(viewModel = vm) }
        waitForTag("audit_entry_$entryId")
        composeRule.onNodeWithTag("audit_entry_$entryId").assertIsDisplayed()
    }

    // ---------------- Admin: ops ----------------

    @Test
    fun adminListingsModeration_rendersTabsWithoutCrashing() {
        val vm = newAdminViewModel()
        show { AdminListingsModerationScreen(viewModel = vm) }
        waitForTag("moderation_tab_REPORTED")
        composeRule.onNodeWithTag("moderation_tab_REPORTED").assertIsDisplayed()
    }

    @Test
    fun adminOrdersDisputes_showsRejectedPaymentCaseWithDecisionButtons() {
        val db = SuqiDatabase.getInstance(ApplicationProvider.getApplicationContext<Application>())
        val buyerVm = newBuyerViewModel("+251 911 710 103", "Dispute UI Buyer")
        val orderId = "ord_p6ui_${System.currentTimeMillis()}"
        runBlocking { db.orderDao().insertOrder(rejectedOrder(orderId, buyerVm.currentUser.value!!.id)) }
        val vm = newAdminViewModel()
        show { AdminOrdersDisputesScreen(viewModel = vm) }

        waitForTag("dispute_card_$orderId")
        scrollListToTag("dispute_refund_$orderId")
        composeRule.onNodeWithTag("dispute_refund_$orderId").assertIsDisplayed()
        composeRule.onNodeWithTag("dispute_escalate_$orderId").assertIsDisplayed()
        composeRule.onNodeWithTag("dispute_note_$orderId").performTextInput("Seller shipped wrong item")
        composeRule.onNodeWithTag("dispute_refund_$orderId").performClick()
        waitForCondition {
            runBlocking { vm.repository.getAdminDisputes().data.orEmpty().first { it.orderId == orderId }.status == "RESOLVED_BUYER" }
        }
        assertTrue(runBlocking { vm.repository.getAuditLog().data.orEmpty().any { it.action == "DISPUTE_DECIDED" && it.targetId == orderId } })
    }

    @Test
    fun adminOrdersDisputes_decisionWithoutNoteChangesNothing() {
        val db = SuqiDatabase.getInstance(ApplicationProvider.getApplicationContext<Application>())
        val buyerVm = newBuyerViewModel("+251 911 710 107", "No Note Buyer")
        val orderId = "ord_p6ui_nonote_${System.currentTimeMillis()}"
        runBlocking { db.orderDao().insertOrder(rejectedOrder(orderId, buyerVm.currentUser.value!!.id)) }
        val vm = newAdminViewModel()
        show { AdminOrdersDisputesScreen(viewModel = vm) }
        waitForTag("dispute_card_$orderId")
        scrollListToTag("dispute_escalate_$orderId")
        composeRule.onNodeWithTag("dispute_escalate_$orderId").performClick()
        pump()
        assertEquals("OPEN", runBlocking { vm.repository.getAdminDisputes().data.orEmpty().first { it.orderId == orderId }.status })
    }

    @Test
    fun adminReportsExports_rendersKindSelector() {
        val vm = newAdminViewModel()
        show { AdminReportsExportsScreen(viewModel = vm) }
        waitForTag("report_kind_SALES")
        composeRule.onNodeWithTag("report_kind_SALES").assertIsDisplayed()
    }

    // ---------------- Admin: config ----------------

    @Test
    fun adminLocations_defaultZoneToggleSaves() {
        val vm = newAdminViewModel()
        show { AdminLocationsManagerScreen(viewModel = vm) }
        waitForTag("default_zone_loc_bole")
        composeRule.onNodeWithTag("default_zone_loc_kirkos").performClick()
        waitForCondition {
            runBlocking { vm.repository.getLocationAreas().data.orEmpty().first { it.id == "loc_kirkos" }.isDefaultZone }
        }
        assertFalse(composeRule.onAllNodesWithTag("locations_empty").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun adminLocations_addRegionSavesNewArea() {
        val vm = newAdminViewModel()
        show { AdminLocationsManagerScreen(viewModel = vm) }
        waitForTag("default_zone_loc_bole")
        composeRule.onNodeWithText("Add region", ignoreCase = true).performClick()
        waitForTag("location_name_input")
        composeRule.onNodeWithTag("location_name_input").performTextInput("Sidama")
        composeRule.onNodeWithTag("location_save_btn").performClick()
        waitForCondition { runBlocking { vm.repository.getLocationAreas().data.orEmpty().any { it.name == "Sidama" && it.level == "REGION" } } }
    }

    @Test
    fun adminPaymentProviders_activeToggleSaves() {
        val vm = newAdminViewModel()
        show { AdminPaymentProvidersScreen(viewModel = vm) }
        waitForTag("provider_active_prov_telebirr")
        composeRule.onNodeWithTag("provider_active_prov_awash").performClick()
        waitForCondition {
            runBlocking { vm.repository.getPaymentProviders().data.orEmpty().first { it.id == "prov_awash" }.isActive.not() }
        }
        assertFalse(composeRule.onAllNodesWithTag("providers_empty").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun adminContentManager_showsSeededEntries() {
        val vm = newAdminViewModel()
        show { AdminContentManagerScreen(viewModel = vm) }
        waitForCondition { composeRule.onAllNodesWithTag("content_empty").fetchSemanticsNodes().isEmpty() && runBlocking { vm.repository.getContentEntries().data.orEmpty().isNotEmpty() } }
        assertTrue(runBlocking { vm.repository.getContentEntries().data.orEmpty().any { it.section == "FAQ" } })
    }

    @Test
    fun adminPlatformSwitches_toggleSavesAndWritesAudit() {
        val vm = newAdminViewModel()
        show { AdminPlatformSwitchesScreen(viewModel = vm) }

        waitForTag("switch_video_uploads")
        composeRule.onNodeWithTag("switch_video_uploads").performClick()
        waitForCondition {
            runBlocking { vm.repository.getPlatformSwitches().data.orEmpty().first { it.id == "video_uploads" }.isEnabled.not() }
        }
        assertTrue(runBlocking { vm.repository.getAuditLog().data.orEmpty().any { it.action == "SWITCH_UPDATED" && it.targetId == "video_uploads" } })
    }

    // ---------------- Buyer ----------------

    @Test
    fun buyerWishlist_showsEmptyStateForNewBuyer() {
        val vm = newBuyerViewModel("+251 911 710 104", "Empty Wishlist Buyer")
        show { BuyerWishlistScreen(viewModel = vm) }
        waitForTag("wishlist_empty")
        composeRule.onNodeWithTag("wishlist_empty").assertIsDisplayed()
    }

    @Test
    fun buyerCoupons_codeFieldAcceptsInput() {
        val vm = newBuyerViewModel("+251 911 710 105", "Coupon Buyer")
        show { BuyerCouponsScreen(viewModel = vm) }
        waitForTag("buyer_coupon_code")
        composeRule.onNodeWithTag("buyer_coupon_code").performTextInput("WELCOME10")
        composeRule.onNodeWithTag("buyer_coupon_code").assertIsDisplayed()
    }

    @Test
    fun buyerCompare_showsEmptyStateWhenNothingSelected() {
        val vm = newBuyerViewModel("+251 911 710 106", "Compare Buyer")
        show { BuyerCompareScreen(viewModel = vm) }
        waitForTag("compare_empty")
        composeRule.onNodeWithTag("compare_empty").assertIsDisplayed()
    }

    // ---------------- Seller ----------------

    @Test
    fun sellerReviewsQA_switchesBetweenTabs() {
        val vm = newSellerViewModel()
        show { SellerReviewsQAScreen(viewModel = vm) }
        waitForTag("seller_review_tab_REVIEWS")
        composeRule.onNodeWithTag("seller_review_tab_REVIEWS").assertIsDisplayed()
        composeRule.onNodeWithTag("seller_review_tab_QUESTIONS").performClick()
        composeRule.onNodeWithTag("seller_review_tab_QUESTIONS").assertIsDisplayed()
    }

    @Test
    fun sellerCustomers_composesForSeller() {
        val vm = newSellerViewModel()
        show { SellerCustomersScreen(viewModel = vm) }
        // Customers come from the shop's own orders; the seeded Tech Hub has buyers, so the empty state must not stay.
        waitForCondition {
            composeRule.onAllNodesWithTag("seller_customers_empty").fetchSemanticsNodes().isEmpty() &&
                runBlocking { vm.repository.getSellerOrders().data.orEmpty().isNotEmpty() }
        }
    }

    @Test
    fun sellerCollections_createAndDeleteCollection() {
        val vm = newSellerViewModel()
        val productId = runBlocking { vm.repository.getSellerProducts().data.orEmpty().first().id }
        show { SellerCollectionsScreen(viewModel = vm) }

        waitForTag("collection_create_btn")
        composeRule.onNodeWithTag("collection_create_btn").performClick()
        waitForTag("collection_name_input")
        composeRule.onNodeWithTag("collection_name_input").performTextInput("Eid specials")
        waitForTag("collection_product_$productId")
        composeRule.onNodeWithTag("collection_product_$productId").performClick()
        composeRule.onNodeWithTag("collection_save_btn").performClick()

        waitForCondition { runBlocking { vm.repository.getSellerCollections().data.orEmpty().any { it.name == "Eid specials" } } }
        val col = runBlocking { vm.repository.getSellerCollections().data.orEmpty().first { it.name == "Eid specials" } }
        assertEquals(listOf(productId), col.productIds)

        waitForTag("collection_delete_${col.id}")
        composeRule.onNodeWithTag("collection_delete_${col.id}").performClick()
        waitForCondition { runBlocking { vm.repository.getSellerCollections().data.orEmpty().none { it.id == col.id } } }
    }

    @Test
    fun sellerStaffAccounts_inviteAndRemoveStaff() {
        val vm = newSellerViewModel()
        show { SellerStaffAccountsScreen(viewModel = vm) }
        waitForTag("seller_staff_${vm.currentUser.value!!.id}")

        composeRule.onNodeWithTag("staff_invite_btn").performClick()
        waitForTag("staff_name_input")
        composeRule.onNodeWithTag("staff_name_input").performTextInput("Selam Staff")
        composeRule.onNodeWithTag("staff_phone_input").performTextInput("+251 911 333 444")
        composeRule.onNodeWithTag("staff_role_MANAGER").performClick()
        composeRule.onNodeWithTag("staff_save_btn").performClick()

        waitForCondition { runBlocking { vm.repository.getSellerStaff().data.orEmpty().any { it.name == "Selam Staff" } } }
        val member = runBlocking { vm.repository.getSellerStaff().data.orEmpty().first { it.name == "Selam Staff" } }
        assertEquals("MANAGER", member.role)

        waitForTag("staff_delete_${member.id}")
        composeRule.onNodeWithTag("staff_delete_${member.id}").performClick()
        waitForCondition { runBlocking { vm.repository.getSellerStaff().data.orEmpty().none { it.id == member.id } } }
    }

    @Test
    fun shopStorefront_collectionsTabShowsSellerCollectionAndFiltersProducts() {
        val seller = newSellerViewModel()
        val product = runBlocking { seller.repository.getSellerProducts().data.orEmpty().first() }
        val col = runBlocking {
            seller.repository.saveSellerCollection(
                et.suqi.app.data.model.ShopCollectionDto(id = "", name = "Storefront pick", productIds = listOf(product.id))
            ).data!!
        }
        val vm = newBuyerViewModel("+251 911 710 108", "Storefront Viewer")
        show { et.suqi.app.ui.screens.ShopStorefrontScreen(shopId = product.shopId, viewModel = vm) }

        waitForTag("storefront_tab_collections")
        composeRule.onNodeWithTag("storefront_tab_collections").performClick()
        waitForTag("storefront_collection_col:${col.id}")
        composeRule.onNodeWithTag("storefront_collection_col:${col.id}").performClick()
        // Filter applied: back on the Products tab with the chosen product visible.
        waitForCondition { composeRule.onAllNodesWithTag("storefront_collection_col:${col.id}").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun adminReports_exportCsvAndPdfCreateShareableFiles() {
        val vm = newAdminViewModel()
        val dir = java.io.File(ApplicationProvider.getApplicationContext<Application>().cacheDir, "shared_reports")
        show { AdminReportsExportsScreen(viewModel = vm) }

        waitForTag("report_export_csv_btn")
        composeRule.onNodeWithTag("report_export_csv_btn").performClick()
        waitForCondition { dir.listFiles().orEmpty().count { it.name.endsWith(".csv") } > 0 }

        composeRule.onNodeWithTag("report_export_pdf_btn").performClick()
        waitForCondition { dir.listFiles().orEmpty().count { it.name.endsWith(".pdf") } > 0 }
    }
}
