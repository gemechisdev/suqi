package et.suqi.app.ui.screens

import android.app.Activity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import et.suqi.app.BuildConfig
import et.suqi.app.data.auth.TelegramAuth
import et.suqi.app.ui.ScreenDestination
import et.suqi.app.ui.SuqiViewModel
import et.suqi.app.ui.i18n.LocalSuqiLanguage
import et.suqi.app.ui.i18n.SuqiLanguage
import kotlinx.coroutines.launch

private enum class Step { SIGN_IN, REGISTER, VERIFY, FORGOT, RESET }

/** Amharic and Afaan Oromo are drafts: have a native speaker review them. */
private class AuthText(
    val telegram: String, val google: String, val email: String, val password: String, val name: String, val code: String,
    val signIn: String, val create: String, val verify: String, val forgot: String, val sendCode: String, val newPassword: String,
    val guest: String, val back: String, val resend: String,
)

private fun authText(language: SuqiLanguage) = when (language) {
    SuqiLanguage.AM -> AuthText("በቴሌግራም ይቀጥሉ", "በGoogle ይቀጥሉ", "ኢሜይል", "የይለፍ ቃል", "ሙሉ ስም", "6 አሃዝ ኮድ",
        "ግባ", "መለያ ፍጠር", "አረጋግጥ", "የይለፍ ቃል ረሱ?", "ኮድ ላክ", "አዲስ የይለፍ ቃል", "እንደ እንግዳ ይቃኙ", "ተመለስ", "ኮዱን እንደገና ላክ")
    SuqiLanguage.EN -> AuthText("Continue with Telegram", "Continue with Google", "Email", "Password", "Full name", "6-digit code",
        "Sign in", "Create account", "Verify", "Forgot password?", "Send code", "New password", "Browse as guest", "Back", "Resend code")
    else -> AuthText("Telegiraamiin itti fufi", "Google’n itti fufi", "Imeelii", "Jecha icciitii", "Maqaa guutuu", "Koodii dijiitii 6",
        "Seeni", "Herrega uumi", "Mirkaneessi", "Jecha icciitii dagattee?", "Koodii ergi", "Jecha icciitii haaraa", "Akka keessummaatti ilaali",
        "Deebi’i", "Koodii irra deebi’ii ergi")
}

@Composable
fun RemoteAuthScreen(viewModel: SuqiViewModel, modifier: Modifier = Modifier) {
    val text = authText(LocalSuqiLanguage.current)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableStateOf(Step.SIGN_IN) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") } // deliberately not saved to the instance state
    var code by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun submit() = scope.launch {
        busy = true
        val auth = viewModel.repository.auth
        val address = email.trim()
        when (step) {
            Step.SIGN_IN -> viewModel.finishSignIn(auth.login(address, password))
            Step.REGISTER -> auth.register(name.trim(), address, password).let {
                viewModel.showToast(it.message.orEmpty()); if (it.success) step = Step.VERIFY
            }
            Step.VERIFY -> viewModel.finishSignIn(auth.verifyEmail(address, password, code))
            Step.FORGOT -> auth.forgotPassword(address).let {
                viewModel.showToast(it.message.orEmpty())
                if (it.success) { password = ""; code = ""; step = Step.RESET }
            }
            Step.RESET -> auth.resetPassword(address, password, code).let {
                viewModel.showToast(it.message.orEmpty()); if (it.success) step = Step.SIGN_IN
            }
        }
        busy = false
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (step == Step.SIGN_IN) {
            Button(
                onClick = { TelegramAuth.start(context) },
                enabled = !busy && BuildConfig.TELEGRAM_CLIENT_ID.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(54.dp).testTag("auth_telegram"),
            ) { Text(text.telegram) }
            HorizontalDivider()
        }
        if (step == Step.REGISTER) Field(name, text.name, "auth_name") { name = it }
        Field(email, text.email, "auth_email", KeyboardType.Email) { email = it }
        if (step == Step.VERIFY || step == Step.RESET) {
            Field(code, text.code, "auth_code", KeyboardType.Number) { code = it.filter(Char::isDigit).take(6) }
        }
        if (step != Step.FORGOT && step != Step.VERIFY) {
            Field(password, if (step == Step.RESET) text.newPassword else text.password, "auth_password", KeyboardType.Password) { password = it }
        }
        Button(onClick = { submit() }, enabled = !busy && email.isNotBlank(), modifier = Modifier.fillMaxWidth().testTag("auth_submit")) {
            Text(
                when (step) {
                    Step.SIGN_IN -> text.signIn
                    Step.REGISTER -> text.create
                    Step.VERIFY -> text.verify
                    Step.FORGOT -> text.sendCode
                    Step.RESET -> text.newPassword
                }
            )
        }
        if (step == Step.SIGN_IN) {
            TextButton(onClick = { step = Step.REGISTER }) { Text(text.create) }
            TextButton(onClick = { step = Step.FORGOT }) { Text(text.forgot) }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        busy = true
                        (context as? Activity)?.let { viewModel.finishSignIn(viewModel.repository.auth.google(it)) }
                        busy = false
                    }
                },
                enabled = !busy && BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) { Text(text.google) }
            TextButton(onClick = { viewModel.popToRoot(ScreenDestination.Home) }) { Text(text.guest) }
        } else {
            if (step == Step.VERIFY) {
                TextButton(onClick = { scope.launch { viewModel.showToast(viewModel.repository.auth.resendCode(email.trim()).message.orEmpty()) } }) {
                    Text(text.resend)
                }
            }
            TextButton(onClick = { step = Step.SIGN_IN }) { Text(text.back) }
        }
    }
}

@Composable
private fun Field(value: String, label: String, tag: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (type == KeyboardType.Password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}
