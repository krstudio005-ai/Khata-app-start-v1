package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.accessibleOnColor
import com.example.ui.theme.normalizeHexOrNull
import com.example.ui.theme.parseHexColorOrNull

/**
 * Compact Light / Dark / System theme switcher designed for the Home Dashboard header.
 * Applies globally across all screens, dialogs, charts, bottom bar, and previews.
 */
@Composable
fun HomeThemeModeToggleButton(
    currentThemeMode: String,
    onSelectThemeMode: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val normalized = currentThemeMode.uppercase()
    val (icon, shortLabel) = when (normalized) {
        "LIGHT" -> Icons.Rounded.LightMode to "Light"
        "DARK" -> Icons.Rounded.DarkMode to "Dark"
        else -> Icons.Rounded.BrightnessAuto to "Auto"
    }

    Box(modifier = modifier) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(14.dp))
                .clickable { expanded = true }
                .testTag("home_theme_toggle")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = "Switch Theme ($shortLabel)",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            listOf(
                Triple("LIGHT", "Light Theme", Icons.Rounded.LightMode),
                Triple("DARK", "Dark Theme", Icons.Rounded.DarkMode),
                Triple("SYSTEM", "System Default", Icons.Rounded.BrightnessAuto)
            ).forEach { (mode, label, modeIcon) ->
                DropdownMenuItem(
                    text = {
                        Text(
                            label,
                            fontWeight = if (normalized == mode) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = modeIcon,
                            contentDescription = label,
                            tint = if (normalized == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        if (normalized == mode) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectThemeMode(mode)
                    }
                )
            }
        }
    }
}

/**
 * Complete Theme Mode + 7 Accent Presets (Blue, Teal, Green, Purple, Orange, Rose, Indigo)
 * + Custom HEX Picker with live preview, validation, Apply, and Reset to Default.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeAndAccentCustomizationCard(
    currentThemeMode: String,
    currentAccentPreset: String,
    currentCustomHex: String?,
    onThemeModeChange: (String) -> Unit,
    onAccentPresetSelect: (String, String?) -> Unit,
    onResetDefault: () -> Unit,
    scopeLabel: String = "Applies to this shop",
    modifier: Modifier = Modifier
) {
    val activePreset = AccentPreset.fromKey(currentAccentPreset)
    var hexInput by remember(currentCustomHex) { mutableStateOf(currentCustomHex ?: "#0B6B4F") }
    val parsedPreview = remember(hexInput) { parseHexColorOrNull(hexInput) }
    val normalizedHex = remember(hexInput) { normalizeHexOrNull(hexInput) }
    val isHexValid = parsedPreview != null && normalizedHex != null

    KhataSurfaceCard(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Theme & Accent Color", style = MaterialTheme.typography.titleMedium)
                        Text(scopeLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedButton(
                    onClick = {
                        hexInput = "#0B6B4F"
                        onResetDefault()
                    },
                    modifier = Modifier.testTag("reset_theme_default_btn")
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reset")
                }
            }

            // Theme mode chips
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("LIGHT" to "Light", "DARK" to "Dark", "SYSTEM" to "System").forEach { (key, label) ->
                    FilterChip(
                        selected = currentThemeMode.equals(key, ignoreCase = true),
                        onClick = { onThemeModeChange(key) },
                        label = { Text(label) },
                        modifier = Modifier.weight(1f).testTag("theme_mode_${key.lowercase()}")
                    )
                }
            }

            Text(
                "Accent Presets (7 Curated Colors)",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                AccentPreset.standardPresets.forEach { preset ->
                    val selected = activePreset == preset
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) preset.primaryContainerLight else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) preset.primaryLight else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onAccentPresetSelect(preset.name, null) }
                            .minimumInteractiveComponentSize()
                            .testTag("accent_preset_${preset.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(preset.primaryLight),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Selected",
                                        tint = accessibleOnColor(preset.primaryLight),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Text(
                                text = preset.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) preset.primaryLight else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // Custom HEX picker with live preview & validation
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Custom HEX Accent", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(parsedPreview ?: MaterialTheme.colorScheme.outlineVariant)
                                .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (parsedPreview != null) {
                                Text(
                                    "Aa",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accessibleOnColor(parsedPreview),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { raw ->
                                val cleaned = raw.trim().take(7)
                                hexInput = if (cleaned.isNotEmpty() && !cleaned.startsWith("#")) "#$cleaned" else cleaned
                            },
                            label = { Text("HEX (#RRGGBB)") },
                            placeholder = { Text("#2563EB") },
                            singleLine = true,
                            isError = hexInput.isNotBlank() && !isHexValid,
                            modifier = Modifier.weight(1f).testTag("custom_hex_input")
                        )
                        Button(
                            enabled = isHexValid,
                            onClick = {
                                if (normalizedHex != null) {
                                    onAccentPresetSelect(AccentPreset.CUSTOM.name, normalizedHex)
                                }
                            },
                            modifier = Modifier.testTag("apply_custom_hex_btn")
                        ) {
                            Text("Apply")
                        }
                    }
                    if (hexInput.isNotBlank() && !isHexValid) {
                        Text(
                            "Enter a valid 6-digit HEX code (e.g., #1D4ED8 or #BE123C)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (parsedPreview != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = parsedPreview
                            ) {
                                Text(
                                    "Live Button Preview",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accessibleOnColor(parsedPreview),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                            Text(
                                "Valid HEX: $normalizedHex",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
