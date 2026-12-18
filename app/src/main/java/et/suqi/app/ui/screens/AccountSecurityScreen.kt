package et.suqi.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import et.suqi.app.BuildConfig
import et.suqi.app.data.api.SessionDto
import et.suqi.app.data.auth.TelegramAuth
import et.suqi.app.ui.ScreenDestination
import et.suqi.app.ui.SuqiViewModel
import kotlinx.coroutines.launch

/** Sign-in methods, devices, password, and staff invites for shop owners. English only; add to the string catalogs when final. */
@Composable
fun AccountSecurityScreen(viewModel: SuqiViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = viewModel.repository.auth
    val user by viewModel.currentUser.collectAsState()
    val refresh by viewModel.securityRefresh.collectAsState()
    var methods by remember { mutableStateOf<List<String>>(emptyList()) }
    var sessions by remember { mutableStateOf<List<SessionDto>>(emptyList()) }
    var tick by remember { mutableIntStateOf(0) }
    var email by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var codeSent by remember { mutableStateOf(false) }
    var currentPassword by remember { mutableStateOf("") }
    var invite by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(tick, refresh) {
        methods = auth.methods().data.orEmpty()
        sessions = auth.sessions().data.orEmpty()
    }
    fun act(block: suspend () -> et.suqi.app.data.model.ApiResponse<*>) = scope.launch {
        val res = block()
        viewModel.showToast(if (res.success) "Done" else res.message.orEmpty())
        tick++
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { if (!viewModel.goBack()) viewModel.popToRoot(ScreenDestination.Account) }) { Text("Back") }
            Text("Account security", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        Text("Sign-in methods", fontWeight = FontWeight.Bold)
        for ((id, label) in listOf("telegram" to "Telegram", "google" to "Google", "password" to "Email and password")) {
            val on = id in methods
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(label + if (on) "  ✓" else "")
                when {
                    on && methods.size > 1 -> TextButton(onClick = { act { auth.unlink(id) } }) { Text("Remove") }
                    !on && id == "telegram" && BuildConfig.TELEGRAM_CLIENT_ID.isNotBlank() ->
                        TextButton(onClick = { TelegramAuth.start(context) }) { Text("Add") }
                    !on && id == "google" && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank() ->
                        TextButton(onClick = { (context as? Activity)?.let { a -> act { auth.linkGoogle(a) } } }) { Text("Add") }
                }
            }
        }

        if ("password" !in methods) {
            Text("Add an email so you can recover your account", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(newPassword, { newPassword = it }, label = { Text("Password (8+ characters)") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            if (codeSent) {
                OutlinedTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text("Code from your email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Button(onClick = {
                act {
                    val res = auth.linkPassword(email.trim(), newPassword, if (codeSent) code else "")
                    if (res.success && !codeSent) codeSent = true else if (res.success) { codeSent = false; newPassword = ""; code = "" }
                    res
                }
            }, enabled = email.isNotBlank() && newPassword.length >= 8) { Text(if (codeSent) "Verify and add" else "Send code") }
        } else {
            Text("Change password", fontWeight = FontWeight.Bold)
            OutlinedTextField(currentPassword, { currentPassword = it }, label = { Text("Current password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(newPassword, { newPassword = it }, label = { Text("New password") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
            Button(onClick = { act { auth.changePassword(currentPassword, newPassword).also { if (it.success) { currentPassword = ""; newPassword = "" } } } },
                enabled = currentPassword.isNotBlank() && newPassword.length >= 8) { Text("Change password") }
        }

        HorizontalDivider()
        Text("Signed-in devices", fontWeight = FontWeight.Bold)
        sessions.forEach { s ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(s.deviceName.ifBlank { s.platform.ifBlank { "Device" } } + if (s.current) " (this device)" else "")
                    Text(s.lastActiveAt, style = MaterialTheme.typography.bodySmall)
                }
                if (!s.current) TextButton(onClick = { act { auth.revokeSession(s.id) } }) { Text("Sign out") }
            }
        }
        OutlinedButton(onClick = { scope.launch { auth.logoutAll(); viewModel.signOut(ScreenDestination.Home) } }) { Text("Sign out everywhere") }

        if (user?.role != "SELLER" && user?.role != "ADMIN") {
            HorizontalDivider()
            Text("Have a staff invite code?", fontWeight = FontWeight.Bold)
            var staffCode by remember { mutableStateOf("") }
            OutlinedTextField(staffCode, { staffCode = it.uppercase().take(12) }, label = { Text("Invite code") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(onClick = { scope.launch { viewModel.finishSignIn(auth.redeemInvite(staffCode.trim())) } }, enabled = staffCode.length >= 8) {
                Text("Join shop")
            }
        }

        if (user?.role == "SELLER") {
            HorizontalDivider()
            Text("Invite staff", fontWeight = FontWeight.Bold)
            Text("Share the code. After they sign in with any method they enter it and get access.", style = MaterialTheme.typography.bodySmall)
            var role by remember { mutableStateOf("ORDERS") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in listOf("ORDERS", "CATALOG", "MANAGER")) {
                    FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r.lowercase().replaceFirstChar { it.uppercase() }) },
                        modifier = Modifier.testTag("invite_role_$r"))
                }
            }
            Button(onClick = {
                scope.launch {
                    val res = auth.createStaffInvite(role, "")
                    invite = res.data?.let { "${it.code}\n${it.link}" }
                    if (!res.success) viewModel.showToast(res.message.orEmpty())
                }
            }) { Text("Create invite code") }
            invite?.let { Text(it, fontWeight = FontWeight.Bold, modifier = Modifier.testTag("invite_code")) }
        }
    }
}
