package com.example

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
import com.example.data.local.OrderEntity
import com.example.data.local.SuqiDatabase
import com.example.ui.SuqiViewModel
import com.example.ui.screens.AdminAuditLogScreen
import com.example.ui.screens.AdminContentManagerScreen
import com.example.ui.screens.AdminListingsModerationScreen
import com.example.ui.screens.AdminLocationsManagerScreen
import com.example.ui.screens.AdminOrdersDisputesScreen
import com.example.ui.screens.AdminPaymentProvidersScreen
import com.example.ui.screens.AdminPlatformSwitchesScreen
import com.example.ui.screens.AdminReportsExportsScreen
import com.example.ui.screens.AdminShopDetailScreen
import com.example.ui.screens.AdminShopsManagerScreen
import com.example.ui.screens.AdminUserDetailScreen
import com.example.ui.screens.AdminUsersScreen
import com.example.ui.screens.BuyerCompareScreen
import com.example.ui.screens.BuyerCouponsScreen
import com.example.ui.screens.BuyerWishlistScreen
import com.example.ui.screens.SellerCollectionsScreen
import com.example.ui.screens.SellerCustomersScreen
import com.example.ui.screens.SellerReviewsQAScreen
import com.example.ui.screens.SellerStaffAccountsScreen
import com.example.ui.theme.MyApplicationTheme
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
import androidx.compose.ui.test.performTextReplacement
import com.example.ui.screens.AdminSignInScreen

/** F-06: admin sign-in gate, role switch and guest gate. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class F06GateAndRoleFlowTest {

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


    @Test
    fun adminSignIn_wrongPinIsRejectedAndCorrectPinOpensAdminSession() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SuqiViewModel(app)
        shadowOf(Looper.getMainLooper()).idle()
        vm.buyerPrefs.clearAll()
        show { AdminSignInScreen(viewModel = vm) }

        waitForTag("admin_identifier_input")
        composeRule.onNodeWithTag("admin_identifier_input").performTextInput("admin@suqi.et")
        composeRule.onNodeWithTag("admin_pin_input").performTextInput("000000")
        composeRule.onNodeWithTag("admin_sign_in_submit").performClick()
        Thread.sleep(400)
        pump()
        assertTrue("Wrong PIN must not open an admin session", vm.currentUser.value?.activeRole != "ADMIN")

        composeRule.onNodeWithTag("admin_pin_input").performTextReplacement("123456")
        composeRule.onNodeWithTag("admin_sign_in_submit").performClick()
        waitForCondition { vm.currentUser.value?.activeRole == "ADMIN" }
    }

    @Test
    fun roleSwitch_updatesActiveRoleAndPersistsIt() {
        val vm = newSellerViewModel()
        assertEquals("SELLER", vm.activeRole.value)

        vm.setActiveRole("CUSTOMER")
        waitForCondition { runBlocking { vm.repository.getCurrentUser().data?.activeRole == "CUSTOMER" } }
        assertEquals("CUSTOMER", vm.activeRole.value)

        vm.setActiveRole("SELLER")
        waitForCondition { runBlocking { vm.repository.getCurrentUser().data?.activeRole == "SELLER" } }
        assertEquals("SELLER", vm.activeRole.value)
    }

    @Test
    fun guestGate_blocksProtectedActionUntilSignedIn() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = SuqiViewModel(app)
        shadowOf(Looper.getMainLooper()).idle()
        runBlocking { vm.repository.signOut() }
        vm.refreshSession()
        awaitMainLooper { vm.activeRole.value == "GUEST" || vm.currentUser.value?.role == "GUEST" }

        var allowed = false
        vm.requireSignedInOrPrompt("Checkout") { allowed = true }
        assertTrue("Guest must be stopped by the gate", !allowed)
        assertEquals("Checkout", vm.guestGateAction.value)

        vm.dismissGuestGate()
        assertEquals(null, vm.guestGateAction.value)

        val user = runBlocking { vm.repository.loginWithPhoneOtp("+251 911 910 001", "123456", "Gate Buyer").data!! }
        vm.refreshSession()
        awaitMainLooper { vm.currentUser.value?.id == user.id }
        vm.requireSignedInOrPrompt("Checkout") { allowed = true }
        assertTrue("Signed-in user passes the gate", allowed)
        assertEquals(null, vm.guestGateAction.value)
    }
}
