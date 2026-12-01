package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// Base Warm Alabaster & Deep Obsidian Fintech Neutrals
val LightBackground = Color(0xFFFAF8F4)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFF2EFE8)
val LightOnSurface = Color(0xFF151C19)
val LightOnSurfaceVariant = Color(0xFF56615C)
val LightOutline = Color(0xFFE2DDD2)

val DarkBackground = Color(0xFF0E1412)
val DarkSurface = Color(0xFF16201C)
val DarkSurfaceVariant = Color(0xFF1F2D27)
val DarkOnSurface = Color(0xFFF3F6F4)
val DarkOnSurfaceVariant = Color(0xFFA6B4AE)
val DarkOutline = Color(0xFF2B3B34)

/**
 * 7 Curated Accent Presets (Blue, Teal, Green, Purple, Orange, Rose, Indigo) + Custom HEX.
 * Maintains seamless backward compatibility for previously saved keys
 * (EMERALD -> GREEN, SAPPHIRE -> BLUE, TERRACOTTA -> ORANGE, PLUM -> PURPLE).
 */
enum class AccentPreset(
    val displayName: String,
    val primaryLight: Color,
    val primaryContainerLight: Color,
    val secondaryLight: Color,
    val primaryDark: Color,
    val primaryContainerDark: Color,
    val heroStart: Color,
    val heroEnd: Color
) {
    BLUE(
        displayName = "Blue",
        primaryLight = Color(0xFF1D4ED8),
        primaryContainerLight = Color(0xFFDBEAFE),
        secondaryLight = Color(0xFF0284C7),
        primaryDark = Color(0xFF60A5FA),
        primaryContainerDark = Color(0xFF172554),
        heroStart = Color(0xFF1E3A8A),
        heroEnd = Color(0xFF2563EB)
    ),
    TEAL(
        displayName = "Teal",
        primaryLight = Color(0xFF0F766E),
        primaryContainerLight = Color(0xFFCCFBF1),
        secondaryLight = Color(0xFFD97706),
        primaryDark = Color(0xFF2DD4BF),
        primaryContainerDark = Color(0xFF134E4A),
        heroStart = Color(0xFF115E59),
        heroEnd = Color(0xFF0D9488)
    ),
    GREEN(
        displayName = "Green",
        primaryLight = Color(0xFF0B6B4F),
        primaryContainerLight = Color(0xFFD5F5E9),
        secondaryLight = Color(0xFFD97706),
        primaryDark = Color(0xFF34D399),
        primaryContainerDark = Color(0xFF0D4433),
        heroStart = Color(0xFF084B37),
        heroEnd = Color(0xFF0F7657)
    ),
    PURPLE(
        displayName = "Purple",
        primaryLight = Color(0xFF7E22CE),
        primaryContainerLight = Color(0xFFF3E8FF),
        secondaryLight = Color(0xFFD97706),
        primaryDark = Color(0xFFC084FC),
        primaryContainerDark = Color(0xFF471375),
        heroStart = Color(0xFF581C87),
        heroEnd = Color(0xFF7E22CE)
    ),
    ORANGE(
        displayName = "Orange",
        primaryLight = Color(0xFFC2410C),
        primaryContainerLight = Color(0xFFFFEDD5),
        secondaryLight = Color(0xFF0D6B4F),
        primaryDark = Color(0xFFFB923C),
        primaryContainerDark = Color(0xFF5C2406),
        heroStart = Color(0xFF9A3412),
        heroEnd = Color(0xFFEA580C)
    ),
    ROSE(
        displayName = "Rose",
        primaryLight = Color(0xFFBE123C),
        primaryContainerLight = Color(0xFFFFE4E6),
        secondaryLight = Color(0xFFD97706),
        primaryDark = Color(0xFFFB7185),
        primaryContainerDark = Color(0xFF5F1027),
        heroStart = Color(0xFF881337),
        heroEnd = Color(0xFFE11D48)
    ),
    INDIGO(
        displayName = "Indigo",
        primaryLight = Color(0xFF3730A3),
        primaryContainerLight = Color(0xFFE0E7FF),
        secondaryLight = Color(0xFFD97706),
        primaryDark = Color(0xFF818CF8),
        primaryContainerDark = Color(0xFF241E6B),
        heroStart = Color(0xFF28227A),
        heroEnd = Color(0xFF4338CA)
    ),
    CUSTOM(
        displayName = "Custom",
        primaryLight = Color(0xFF0B6B4F),
        primaryContainerLight = Color(0xFFD5F5E9),
        secondaryLight = Color(0xFFD97706),
        primaryDark = Color(0xFF34D399),
        primaryContainerDark = Color(0xFF0D4433),
        heroStart = Color(0xFF084B37),
        heroEnd = Color(0xFF0F7657)
    );

    companion object {
        val standardPresets: List<AccentPreset> = listOf(BLUE, TEAL, GREEN, PURPLE, ORANGE, ROSE, INDIGO)

        fun fromKey(raw: String?): AccentPreset = when (raw?.trim()?.uppercase()) {
            "EMERALD", "GREEN" -> GREEN
            "SAPPHIRE", "BLUE" -> BLUE
            "TEAL" -> TEAL
            "PLUM", "PURPLE" -> PURPLE
            "TERRACOTTA", "ORANGE" -> ORANGE
            "ROSE" -> ROSE
            "INDIGO" -> INDIGO
            "CUSTOM" -> CUSTOM
            else -> GREEN
        }
    }
}

// Semantic Financial Colors
val ReceivableRedLight = Color(0xFFDC2626)
val ReceivableRedBgLight = Color(0xFFFEE2E2)
val ReceivableRedDark = Color(0xFFF87171)
val ReceivableRedBgDark = Color(0xFF3F1518)

val CollectedGreenLight = Color(0xFF059669)
val CollectedGreenBgLight = Color(0xFFD1FAE5)
val CollectedGreenDark = Color(0xFF34D399)
val CollectedGreenBgDark = Color(0xFF0C3B2B)

val WarningAmberLight = Color(0xFFB45309)
val WarningAmberBgLight = Color(0xFFFEF3C7)
val WarningAmberDark = Color(0xFFFBBF24)
val WarningAmberBgDark = Color(0xFF422C08)

val AdvanceBlueLight = Color(0xFF1D4ED8)
val AdvanceBlueBgLight = Color(0xFFDBEAFE)
val AdvanceBlueDark = Color(0xFF60A5FA)
val AdvanceBlueBgDark = Color(0xFF132A4F)

val WhatsAppGreen = Color(0xFF128C7E)
val WhatsAppGreenDark = Color(0xFF25D366)

fun parseHexColorOrNull(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val cleaned = hex.trim().removePrefix("#")
    if (cleaned.length != 6) return null
    if (!cleaned.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
    return try {
        val rgb = cleaned.toLong(16)
        Color(0xFF000000L or rgb)
    } catch (_: Exception) {
        null
    }
}

fun normalizeHexOrNull(hex: String?): String? {
    if (hex.isNullOrBlank()) return null
    val cleaned = hex.trim().removePrefix("#").uppercase()
    if (cleaned.length != 6) return null
    if (!cleaned.all { it in '0'..'9' || it in 'A'..'F' }) return null
    return "#$cleaned"
}

/**
 * Computes an accessible foreground color (dark ink or white) for any dynamic/custom accent color.
 */
fun accessibleOnColor(background: Color): Color =
    if (background.luminance() > 0.45f) Color(0xFF111815) else Color.White
