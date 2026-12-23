package com.nasser.chat.ui.components

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.nasser.chat.ui.theme.LocalNasserColors

fun canUseBiometrics(activity: FragmentActivity?): Boolean {
    if (activity == null) return false
    val bm = BiometricManager.from(activity)
    return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
}

fun launchBiometricPrompt(
    activity: FragmentActivity,
    title: String = "المصادقة في دردشة ناصر",
    subtitle: String = "استخدم بصمة الإصبع لفتح القفل",
    onSuccess: () -> Unit,
) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onSuccess()
            }
        }
    )
    val info = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)
        .setNegativeButtonText("استخدام الرمز السري")
        .build()
    prompt.authenticate(info)
}

@Composable
fun PinLockContent(
    title: String,
    subtitle: String,
    expectedPin: String,
    useBiometric: Boolean,
    isSettingNewPin: Boolean = false,
    onSuccess: (String) -> Unit,
    onDismiss: (() -> Unit)? = null,
) {
    val colors = LocalNasserColors.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricAvailable = remember(activity, useBiometric) {
        useBiometric && !isSettingNewPin && canUseBiometrics(activity)
    }

    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(biometricAvailable) {
        if (biometricAvailable && activity != null) {
            launchBiometricPrompt(activity, title = title) {
                onSuccess(expectedPin)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(colors.accentSoft),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = colors.accentLight,
                modifier = Modifier.size(30.dp),
            )
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = title,
            color = colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            color = colors.textSecondary,
            fontSize = 13.sp,
        )
        Spacer(Modifier.height(24.dp))

        // PIN dots
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { idx ->
                val filled = idx < pin.length
                val dotColor by animateColorAsState(
                    if (filled) colors.accentLight else Color.Transparent,
                    label = "pinDot",
                )
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .border(2.dp, if (filled) colors.accentLight else colors.textMuted, CircleShape),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        if (errorMsg != null) {
            Text(
                text = errorMsg!!,
                color = colors.missedCall,
                fontSize = 13.sp,
            )
        } else {
            Spacer(Modifier.height(18.dp))
        }

        Spacer(Modifier.height(16.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                row.forEach { digit ->
                    PinKeyButton(label = digit) {
                        if (pin.length < 4) {
                            errorMsg = null
                            val next = pin + digit
                            pin = next
                            if (next.length == 4) {
                                if (isSettingNewPin || next == expectedPin) {
                                    onSuccess(next)
                                } else {
                                    errorMsg = "الرمز السري غير صحيح، حاول مرة أخرى"
                                    pin = ""
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (biometricAvailable && activity != null) {
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceCard)
                        .clickable {
                            launchBiometricPrompt(activity, title = title) {
                                onSuccess(expectedPin)
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fingerprint,
                        contentDescription = "البصمة",
                        tint = colors.accentLight,
                        modifier = Modifier.size(30.dp),
                    )
                }
            } else {
                Spacer(Modifier.size(68.dp))
            }

            PinKeyButton(label = "0") {
                if (pin.length < 4) {
                    errorMsg = null
                    val next = pin + "0"
                    pin = next
                    if (next.length == 4) {
                        if (isSettingNewPin || next == expectedPin) {
                            onSuccess(next)
                        } else {
                            errorMsg = "الرمز السري غير صحيح"
                            pin = ""
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceCard)
                    .clickable {
                        if (pin.isNotEmpty()) pin = pin.dropLast(1)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "مسح",
                    tint = colors.textPrimary,
                )
            }
        }

        if (onDismiss != null) {
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onDismiss) {
                Text("إلغاء", color = colors.accentLight)
            }
        }
    }
}

@Composable
private fun PinKeyButton(label: String, onClick: () -> Unit) {
    val colors = LocalNasserColors.current
    Box(
        modifier = Modifier
            .size(68.dp)
            .clip(CircleShape)
            .background(colors.surfaceCard)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = colors.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
fun PinLockDialog(
    title: String,
    subtitle: String,
    expectedPin: String,
    useBiometric: Boolean,
    isSettingNewPin: Boolean = false,
    onSuccess: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalNasserColors.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = colors.background,
        ) {
            PinLockContent(
                title = title,
                subtitle = subtitle,
                expectedPin = expectedPin,
                useBiometric = useBiometric,
                isSettingNewPin = isSettingNewPin,
                onSuccess = onSuccess,
                onDismiss = onDismiss,
            )
        }
    }
}
