package com.nasser.chat.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.nasser.chat.data.local.AppSettings
import com.nasser.chat.ui.components.PinLockContent
import com.nasser.chat.ui.theme.LocalNasserColors

@Composable
fun AppLockScreen(
    settings: AppSettings,
    onUnlocked: () -> Unit,
) {
    val colors = LocalNasserColors.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        PinLockContent(
            title = "دردشة ناصر مقفلة",
            subtitle = "أدخل الرمز السري أو استخدم البصمة للمتابعة",
            expectedPin = settings.appLockPin,
            useBiometric = settings.useBiometric,
            onSuccess = { onUnlocked() },
        )
    }
}
