package com.nasser.chat.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat

@Immutable
data class NasserColors(
    val isDark: Boolean,
    val background: Color,
    val topBar: Color,
    val topBarContent: Color,
    val bottomBar: Color,
    val surfaceCard: Color,
    val elevatedSurface: Color,
    val accent: Color,
    val accentLight: Color,
    val accentSoft: Color,
    val outgoingBubble: Color,
    val outgoingBubbleText: Color,
    val outgoingBubbleBorder: Color,
    val incomingBubble: Color,
    val incomingBubbleText: Color,
    val incomingBubbleBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val readTick: Color,
    val sentTick: Color,
    val onlineDot: Color,
    val unreadBadge: Color,
    val missedCall: Color,
    val divider: Color,
    val chipUnselected: Color,
    val chipSelected: Color,
    val chipSelectedText: Color,
)

val DarkNasserColors = NasserColors(
    isDark = true,
    background = AmoledBlack,
    topBar = MidnightSurface,
    topBarContent = TextPrimaryDark,
    bottomBar = MidnightBottomBar,
    surfaceCard = MidnightCard,
    elevatedSurface = MidnightElevated,
    accent = VioletPrimary,
    accentLight = VioletLight,
    accentSoft = VioletSoftContainer,
    outgoingBubble = OutgoingBubbleDark,
    outgoingBubbleText = Color.White,
    outgoingBubbleBorder = OutgoingBubbleHighlightDark,
    incomingBubble = IncomingBubbleDark,
    incomingBubbleText = TextPrimaryDark,
    incomingBubbleBorder = IncomingBubbleBorderDark,
    textPrimary = TextPrimaryDark,
    textSecondary = TextSecondaryDark,
    textMuted = TextMutedDark,
    readTick = ReadTickCyan,
    sentTick = SentTickLavender,
    onlineDot = OnlineEmerald,
    unreadBadge = VioletPrimary,
    missedCall = MissedRose,
    divider = DividerDark,
    chipUnselected = MidnightElevated,
    chipSelected = VioletSoftContainer,
    chipSelectedText = VioletGlow,
)

val LightNasserColors = NasserColors(
    isDark = false,
    background = LightVioletBg,
    topBar = LightVioletTopBar,
    topBarContent = Color.White,
    bottomBar = LightVioletSurface,
    surfaceCard = LightVioletCard,
    elevatedSurface = Color(0xFFEDE9FE),
    accent = VioletPrimary,
    accentLight = VioletLight,
    accentSoft = Color(0xFFEDE9FE),
    outgoingBubble = OutgoingBubbleLight,
    outgoingBubbleText = TextPrimaryLight,
    outgoingBubbleBorder = Color(0xFFC4B5FD),
    incomingBubble = IncomingBubbleLight,
    incomingBubbleText = TextPrimaryLight,
    incomingBubbleBorder = Color(0xFFE9E2FA),
    textPrimary = TextPrimaryLight,
    textSecondary = TextSecondaryLight,
    textMuted = Color(0xFF8378A3),
    readTick = Color(0xFF0284C7),
    sentTick = Color(0xFF7C3AED),
    onlineDot = Color(0xFF10B981),
    unreadBadge = VioletPrimary,
    missedCall = Color(0xFFE11D48),
    divider = DividerLight,
    chipUnselected = Color(0xFFEDE9FE),
    chipSelected = Color(0xFFDDD6FE),
    chipSelectedText = Color(0xFF5B21B6),
)

val LocalNasserColors = staticCompositionLocalOf { DarkNasserColors }

private val DarkColorScheme = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = Color.White,
    secondary = VioletLight,
    onSecondary = Color.White,
    tertiary = VioletGlow,
    background = AmoledBlack,
    onBackground = TextPrimaryDark,
    surface = MidnightSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = MidnightCard,
    onSurfaceVariant = TextSecondaryDark,
    outline = DividerDark,
)

private val LightColorScheme = lightColorScheme(
    primary = VioletPrimary,
    onPrimary = Color.White,
    secondary = VioletLight,
    onSecondary = Color.White,
    tertiary = LightVioletTopBar,
    background = LightVioletBg,
    onBackground = TextPrimaryLight,
    surface = LightVioletSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = LightVioletCard,
    onSurfaceVariant = TextSecondaryLight,
    outline = DividerLight,
)

@Composable
fun NasserChatTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val nasserColors = if (darkTheme) DarkNasserColors else LightNasserColors
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                window.statusBarColor = nasserColors.topBar.toArgb()
                window.navigationBarColor = nasserColors.bottomBar.toArgb()
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(
        LocalNasserColors provides nasserColors,
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NasserTypography,
            content = content,
        )
    }
}
