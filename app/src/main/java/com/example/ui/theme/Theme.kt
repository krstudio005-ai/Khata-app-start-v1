package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
data class KhataSemanticColors(
    val receivable: Color,
    val receivableContainer: Color,
    val collected: Color,
    val collectedContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val advance: Color,
    val advanceContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val cardBorder: Color,
    val whatsapp: Color,
    val isDark: Boolean
)

@Immutable
data class KhataSpacing(
    val screenPadding: Dp = 16.dp,
    val cardPadding: Dp = 16.dp,
    val itemGap: Dp = 12.dp,
    val sectionGap: Dp = 20.dp
)

val LocalKhataColors = staticCompositionLocalOf {
    KhataSemanticColors(
        receivable = ReceivableRedLight,
        receivableContainer = ReceivableRedBgLight,
        collected = CollectedGreenLight,
        collectedContainer = CollectedGreenBgLight,
        warning = WarningAmberLight,
        warningContainer = WarningAmberBgLight,
        advance = AdvanceBlueLight,
        advanceContainer = AdvanceBlueBgLight,
        heroStart = AccentPreset.GREEN.heroStart,
        heroEnd = AccentPreset.GREEN.heroEnd,
        cardBorder = LightOutline,
        whatsapp = WhatsAppGreen,
        isDark = false
    )
}

val LocalKhataSpacing = staticCompositionLocalOf { KhataSpacing() }

val KhataShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KhataStockTheme(
    themeMode: String = "SYSTEM",
    accentPresetKey: String = "GREEN",
    customAccentHex: String? = null,
    densityMode: String = "COMFORTABLE",
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode.uppercase()) {
        "DARK" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }

    val preset = AccentPreset.fromKey(accentPresetKey)
    val customColor = if (preset == AccentPreset.CUSTOM) parseHexColorOrNull(customAccentHex) else null

    val primaryLight = customColor ?: preset.primaryLight
    val primaryContainerLight = customColor?.let { lerp(it, Color.White, 0.85f) } ?: preset.primaryContainerLight
    val primaryDark = customColor?.let { lerp(it, Color.White, 0.35f) } ?: preset.primaryDark
    val primaryContainerDark = customColor?.let { lerp(it, Color.Black, 0.55f) } ?: preset.primaryContainerDark
    val heroStart = customColor?.let { lerp(it, Color.Black, 0.30f) } ?: preset.heroStart
    val heroEnd = customColor ?: preset.heroEnd

    val colorScheme = if (darkTheme) {
        darkColorScheme(
            primary = primaryDark,
            onPrimary = accessibleOnColor(primaryDark),
            primaryContainer = primaryContainerDark,
            onPrimaryContainer = Color(0xFFF0FDF8),
            secondary = Color(0xFFFBBF24),
            onSecondary = Color(0xFF2B1B00),
            secondaryContainer = Color(0xFF473108),
            onSecondaryContainer = Color(0xFFFEF3C7),
            background = DarkBackground,
            onBackground = DarkOnSurface,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceVariant,
            outline = DarkOutline,
            outlineVariant = Color(0xFF23302A),
            error = ReceivableRedDark,
            errorContainer = ReceivableRedBgDark
        )
    } else {
        lightColorScheme(
            primary = primaryLight,
            onPrimary = accessibleOnColor(primaryLight),
            primaryContainer = primaryContainerLight,
            onPrimaryContainer = Color(0xFF0E1D17),
            secondary = preset.secondaryLight,
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFFEF3C7),
            onSecondaryContainer = Color(0xFF451A03),
            background = LightBackground,
            onBackground = LightOnSurface,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceVariant,
            outline = LightOutline,
            outlineVariant = Color(0xFFECE8DF),
            error = ReceivableRedLight,
            errorContainer = ReceivableRedBgLight
        )
    }

    val semanticColors = if (darkTheme) {
        KhataSemanticColors(
            receivable = ReceivableRedDark,
            receivableContainer = ReceivableRedBgDark,
            collected = CollectedGreenDark,
            collectedContainer = CollectedGreenBgDark,
            warning = WarningAmberDark,
            warningContainer = WarningAmberBgDark,
            advance = AdvanceBlueDark,
            advanceContainer = AdvanceBlueBgDark,
            heroStart = heroStart,
            heroEnd = heroEnd,
            cardBorder = DarkOutline,
            whatsapp = WhatsAppGreenDark,
            isDark = true
        )
    } else {
        KhataSemanticColors(
            receivable = ReceivableRedLight,
            receivableContainer = ReceivableRedBgLight,
            collected = CollectedGreenLight,
            collectedContainer = CollectedGreenBgLight,
            warning = WarningAmberLight,
            warningContainer = WarningAmberBgLight,
            advance = AdvanceBlueLight,
            advanceContainer = AdvanceBlueBgLight,
            heroStart = heroStart,
            heroEnd = heroEnd,
            cardBorder = LightOutline,
            whatsapp = WhatsAppGreen,
            isDark = false
        )
    }

    val spacing = if (densityMode.equals("COMPACT", ignoreCase = true)) {
        KhataSpacing(cardPadding = 12.dp, itemGap = 8.dp, sectionGap = 14.dp)
    } else {
        KhataSpacing(cardPadding = 16.dp, itemGap = 12.dp, sectionGap = 20.dp)
    }

    CompositionLocalProvider(
        LocalKhataColors provides semanticColors,
        LocalKhataSpacing provides spacing
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KhataTypography,
            shapes = KhataShapes,
            content = content
        )
    }
}
