package com.nasser.chat.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nasser.chat.data.remote.UsernameCheck
import com.nasser.chat.ui.components.AuroraBackground
import com.nasser.chat.ui.components.GlassCard
import com.nasser.chat.ui.components.GlassTextField
import com.nasser.chat.ui.components.PrimaryGradientButton
import com.nasser.chat.ui.components.glassSurface
import com.nasser.chat.ui.theme.LocalNasserColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONException
import java.io.IOException

/** Usernames are 3 to 32 lowercase letters, digits or underscores; the server enforces the same rule. */
internal val UsernamePattern = Regex("^[a-z0-9_]{3,32}$")

private sealed interface UsernameState {
    data object Idle : UsernameState
    data object Invalid : UsernameState
    data object Checking : UsernameState
    data object Available : UsernameState
    data object Unknown : UsernameState
    data class Unavailable(val reason: String) : UsernameState
}

/**
 * Sign-in and sign-up with a phone number and a PIN. New accounts also pick a personal username,
 * which other people use to find them.
 */
@Composable
fun AuthScreen(
    defaultServerUrl: String,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onTestServer: suspend (String) -> Result<String>,
    onCheckUsername: suspend (String, String) -> Result<UsernameCheck>,
    onRegister: suspend (String, String, String, String, String) -> Result<Unit>,
    onLogin: suspend (String, String, String) -> Result<Unit>,
    onContinueLocally: () -> Unit,
    onSignedIn: () -> Unit,
) {
    val colors = LocalNasserColors.current
    val scope = rememberCoroutineScope()

    var isSignUp by rememberSaveable { mutableStateOf(true) }
    var serverUrl by rememberSaveable { mutableStateOf(defaultServerUrl) }
    var phone by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var pin by rememberSaveable { mutableStateOf("") }
    var pinConfirm by rememberSaveable { mutableStateOf("") }

    var usernameState by remember { mutableStateOf<UsernameState>(UsernameState.Idle) }
    var busy by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var testMessage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = canGoBack) { onBack() }

    // Ask the server whether the username is free, once the typing pauses.
    LaunchedEffect(isSignUp, username, serverUrl) {
        usernameState = when {
            !isSignUp || username.isEmpty() -> UsernameState.Idle
            !UsernamePattern.matches(username) -> UsernameState.Invalid
            else -> UsernameState.Checking
        }
        if (usernameState !is UsernameState.Checking) return@LaunchedEffect
        delay(450)
        onCheckUsername(normalizeServerUrl(serverUrl), username)
            .onSuccess { check ->
                usernameState = if (check.available) {
                    UsernameState.Available
                } else {
                    UsernameState.Unavailable(check.reason)
                }
            }
            .onFailure { usernameState = UsernameState.Unknown }
    }

    val phoneOk = phone.count { it in '0'..'9' } >= 7
    val pinOk = pin.length in 4..12
    val signUpOk = name.isNotBlank() && usernameState is UsernameState.Available && pin == pinConfirm
    val canSubmit = phoneOk && pinOk && (!isSignUp || signUpOk)

    fun submit() {
        errorText = null
        busy = true
        scope.launch {
            val url = normalizeServerUrl(serverUrl)
            val result = if (isSignUp) {
                onRegister(url, phone, name.trim(), username, pin)
            } else {
                onLogin(url, phone, pin)
            }
            busy = false
            result
                .onSuccess { onSignedIn() }
                .onFailure { errorText = it.toFriendlyMessage() }
        }
    }

    fun testConnection() {
        testing = true
        testMessage = null
        scope.launch {
            val result = onTestServer(normalizeServerUrl(serverUrl))
            testing = false
            testMessage = result.fold(
                onSuccess = { "✓ متصل بخادم $it" },
                onFailure = { "✗ ${it.toFriendlyMessage()}" },
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AuroraBackground()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (canGoBack) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .glassSurface(colors.isDark, CircleShape)
                            .clickable(onClick = onBack),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "رجوع",
                            tint = colors.textPrimary,
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(colors.accent, colors.accentLight))),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forum,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(38.dp),
                    )
                }
                Text(
                    text = "دردشة ناصر",
                    color = colors.textPrimary,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (isSignUp) {
                        "أنشئ حسابك برقم هاتفك، واختر اسم مستخدم يعرفك به الآخرون"
                    } else {
                        "سجّل الدخول برقم هاتفك ورمزك السري"
                    },
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }

            // Segmented switch between new account and existing account.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .glassSurface(colors.isDark, RoundedCornerShape(18.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                SegmentChip(
                    text = "حساب جديد",
                    selected = isSignUp,
                    onClick = {
                        isSignUp = true
                        errorText = null
                    },
                    modifier = Modifier.weight(1f),
                )
                SegmentChip(
                    text = "لدي حساب",
                    selected = !isSignUp,
                    onClick = {
                        isSignUp = false
                        errorText = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            GlassCard {
                GlassTextField(
                    value = phone,
                    onValueChange = { phone = sanitizePhone(it) },
                    placeholder = "رقم الهاتف مع رمز الدولة، مثل +218...",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                )

                if (isSignUp) {
                    GlassTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        placeholder = "الاسم الذي يراه الآخرون",
                    )
                    GlassTextField(
                        value = username,
                        onValueChange = { username = sanitizeUsername(it) },
                        placeholder = "اسم المستخدم",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        trailing = {
                            Text(text = "@", color = colors.textMuted, fontSize = 16.sp)
                        },
                    )
                    UsernameHint(state = usernameState)
                }

                GlassTextField(
                    value = pin,
                    onValueChange = { pin = sanitizePin(it) },
                    placeholder = if (isSignUp) "رمز سري من 4 أرقام على الأقل" else "الرمز السري",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    secret = true,
                )
                if (isSignUp) {
                    GlassTextField(
                        value = pinConfirm,
                        onValueChange = { pinConfirm = sanitizePin(it) },
                        placeholder = "أعد كتابة الرمز السري",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        secret = true,
                    )
                    if (pinConfirm.isNotEmpty() && pin != pinConfirm) {
                        Text(
                            text = "الرمزان غير متطابقين",
                            color = Color(0xFFFB7185),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }

                GlassTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it.trim() },
                    placeholder = "عنوان الخادم",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
            }

            PrimaryGradientButton(
                text = if (isSignUp) "إنشاء الحساب" else "تسجيل الدخول",
                onClick = { submit() },
                enabled = canSubmit && !busy,
                loading = busy,
            )

            errorText?.let { message ->
                Text(
                    text = message,
                    color = Color(0xFFFB7185),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = { testConnection() }, enabled = !testing) {
                    Text(
                        text = if (testing) "جارٍ الاختبار..." else "اختبار الخادم",
                        color = colors.accentLight,
                    )
                }
                TextButton(onClick = onContinueLocally) {
                    Text(text = "المتابعة بدون حساب", color = colors.textSecondary)
                }
            }

            testMessage?.let { message ->
                Text(
                    text = message,
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SegmentChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalNasserColors.current
    val fill = if (selected) {
        Brush.horizontalGradient(listOf(colors.accent, colors.accentLight))
    } else {
        SolidColor(Color.Transparent)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else colors.textSecondary,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun UsernameHint(state: UsernameState) {
    val colors = LocalNasserColors.current
    val (text, tint) = when (state) {
        UsernameState.Idle -> "3 إلى 32 حرفاً: أحرف إنجليزية صغيرة وأرقام و_ فقط" to colors.textMuted
        UsernameState.Invalid -> "استخدم 3 إلى 32 حرفاً إنجليزياً أو أرقاماً أو _" to Color(0xFFFB7185)
        UsernameState.Checking -> "جارٍ التحقق من توفر الاسم..." to colors.textMuted
        UsernameState.Available -> "الاسم متاح" to Color(0xFF34D399)
        UsernameState.Unknown -> "تعذّر التحقق من الاسم، تأكد من عنوان الخادم" to Color(0xFFFBBF24)
        is UsernameState.Unavailable -> state.reason.ifBlank { "هذا الاسم غير متاح" } to Color(0xFFFB7185)
    }
    Text(text = text, color = tint, style = MaterialTheme.typography.bodySmall)
}

/** Adds http:// when the user types only an address, and drops trailing slashes. */
private fun normalizeServerUrl(raw: String): String {
    val clean = raw.trim().trimEnd('/')
    return if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "http://$clean"
}

/** Keeps a leading + and digits only, converting Arabic-Indic digits on the way. */
private fun sanitizePhone(raw: String): String {
    val ascii = buildString {
        for (ch in raw) {
            when (ch) {
                in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                else -> append(ch)
            }
        }
    }
    val plus = if (ascii.startsWith("+")) "+" else ""
    return plus + ascii.filter { it in '0'..'9' }.take(15)
}

private fun sanitizePin(raw: String): String {
    val digits = buildString {
        for (ch in raw) {
            when (ch) {
                in '\u0660'..'\u0669' -> append('0' + (ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> append('0' + (ch - '\u06F0'))
                in '0'..'9' -> append(ch)
            }
        }
    }
    return digits.take(12)
}

internal fun sanitizeUsername(raw: String): String =
    raw.lowercase().filter { it in 'a'..'z' || it in '0'..'9' || it == '_' }.take(32)

private fun Throwable.toFriendlyMessage(): String = when (this) {
    is IOException -> "تعذر الوصول إلى الخادم. تحقق من العنوان والاتصال بالإنترنت"
    is JSONException -> "ردّ الخادم بشكل غير متوقع"
    else -> message?.takeIf { it.isNotBlank() } ?: "حدث خطأ غير متوقع"
}
