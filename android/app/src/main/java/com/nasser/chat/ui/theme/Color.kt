package com.nasser.chat.ui.theme

import androidx.compose.ui.graphics.Color

// Midnight Violet AMOLED Palette
val AmoledBlack = Color(0xFF05050A)
val MidnightSurface = Color(0xFF100C1E)
val MidnightBottomBar = Color(0xFF0C0917)
val MidnightCard = Color(0xFF161128)
val MidnightElevated = Color(0xFF20183A)

val VioletPrimary = Color(0xFF9333EA)
val VioletLight = Color(0xFFA855F7)
val VioletGlow = Color(0xFFC084FC)
val VioletSoftContainer = Color(0xFF2E1065)

val OutgoingBubbleDark = Color(0xFF4C1D95)
val OutgoingBubbleHighlightDark = Color(0xFF6D28D9)
val IncomingBubbleDark = Color(0xFF171326)
val IncomingBubbleBorderDark = Color(0xFF2A2242)

val TextPrimaryDark = Color(0xFFF5F3FF)
val TextSecondaryDark = Color(0xFFA7A0C2)
val TextMutedDark = Color(0xFF7B7299)

val ReadTickCyan = Color(0xFF38BDF8)
val SentTickLavender = Color(0xFFC4B5FD)
val OnlineEmerald = Color(0xFF34D399)
val MissedRose = Color(0xFFFB7185)
val DividerDark = Color(0xFF241D3D)

// Light Violet Palette
val LightVioletBg = Color(0xFFFAF8FF)
val LightVioletTopBar = Color(0xFF5B21B6)
val LightVioletSurface = Color(0xFFFFFFFF)
val LightVioletCard = Color(0xFFF3EEFF)
val OutgoingBubbleLight = Color(0xFFEDE9FE)
val IncomingBubbleLight = Color(0xFFFFFFFF)
val TextPrimaryLight = Color(0xFF19122B)
val TextSecondaryLight = Color(0xFF5E547A)
val DividerLight = Color(0xFFE4DCF7)

enum class WallpaperPreset(
    val id: String,
    val titleAr: String,
    val darkBg: Color,
    val darkPattern: Color,
    val lightBg: Color,
    val lightPattern: Color,
) {
    MIDNIGHT_VIOLET(
        id = "midnight_violet",
        titleAr = "بنفسجي ليلي فخم",
        darkBg = Color(0xFF07050F),
        darkPattern = Color(0xFF9333EA),
        lightBg = Color(0xFFF2ECFF),
        lightPattern = Color(0xFF7C3AED),
    ),
    AMOLED_PURE(
        id = "amoled_pure",
        titleAr = "أسود AMOLED خالص",
        darkBg = Color(0xFF000000),
        darkPattern = Color(0xFFA855F7),
        lightBg = Color(0xFFF8F7FC),
        lightPattern = Color(0xFF9333EA),
    ),
    ROYAL_PLUM(
        id = "royal_plum",
        titleAr = "أرجواني ملكي",
        darkBg = Color(0xFF120824),
        darkPattern = Color(0xFFC084FC),
        lightBg = Color(0xFFF5E8FF),
        lightPattern = Color(0xFF9333EA),
    ),
    DEEP_INDIGO(
        id = "deep_indigo",
        titleAr = "نيلي داكن",
        darkBg = Color(0xFF070B1E),
        darkPattern = Color(0xFF6366F1),
        lightBg = Color(0xFFEEF2FF),
        lightPattern = Color(0xFF4F46E5),
    );

    companion object {
        fun fromId(id: String?): WallpaperPreset =
            entries.firstOrNull { it.id == id } ?: MIDNIGHT_VIOLET
    }
}

fun parseHexColor(hex: String?, fallback: Color = VioletPrimary): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val clean = hex.removePrefix("#")
        val colorInt = when (clean.length) {
            6 -> 0xFF000000L or clean.toLong(16)
            8 -> clean.toLong(16)
            else -> return fallback
        }
        Color(colorInt)
    } catch (_: Exception) {
        fallback
    }
}
