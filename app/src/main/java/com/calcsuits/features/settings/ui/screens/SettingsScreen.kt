/*
 * CalcSuits — Suite matemática y técnica de precisión para Android
 * Copyright (C) 2026 Victor R. Lopez
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package com.calcsuits.features.settings.ui.screens

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.calcsuits.BuildConfig
import com.calcsuits.R
import com.calcsuits.data.local.datastore.AppSettings
import com.calcsuits.ui.components.CalcCard
import com.calcsuits.ui.components.CalcFilterChip
import com.calcsuits.ui.components.CalcSuitsHeader
import com.calcsuits.ui.components.calcSegmentedButtonColors
import com.calcsuits.ui.theme.AppThemeMode
import com.calcsuits.ui.theme.CalcSuitsTheme
import com.calcsuits.ui.theme.JetBrainsMonoFontFamily
import com.calcsuits.ui.util.formatDecimal
import com.calcsuits.ui.util.rememberCurrentLocale
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt

private const val AUTHOR_NAME = "Victor R. Lopez"
private const val SOURCE_REPO_URL = "https://github.com/victorlpz3293/CalcSuits"
internal const val PRIVACY_POLICY_URL = "https://github.com/victorlpz3293/CalcSuits/blob/main/PRIVACY.md"
private const val GPL_V3_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

private enum class AppLanguageOption(
    val tag: String,
    @StringRes val labelRes: Int
) {
    SYSTEM("", R.string.settings_language_system),
    SPANISH("es", R.string.settings_language_spanish),
    ENGLISH("en", R.string.settings_language_english)
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onMenuClick: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onUseOledBlackChange: (Boolean) -> Unit,
    onUseRadiansChange: (Boolean) -> Unit,
    onDecimalPrecisionChange: (Int) -> Unit,
    onHapticChange: (Boolean) -> Unit,
    onClearHistory: () -> Unit
) {
    var showClearDialog by remember { mutableStateOf(false) }
    var showGplDialog by remember { mutableStateOf(false) }
    var showThirdPartyDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var historyClearedFeedback by remember { mutableStateOf(false) }
    val extColors = CalcSuitsTheme.colors
    val locale = rememberCurrentLocale()
    val uriHandler = LocalUriHandler.current
    val configuration = LocalConfiguration.current
    val systemDark = isSystemInDarkTheme()
    val isEffectiveDark = when (settings.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
    }

    val selectedLanguage = remember(configuration) {
        val currentLocales = AppCompatDelegate.getApplicationLocales()
        when {
            currentLocales.isEmpty -> AppLanguageOption.SYSTEM
            currentLocales[0]?.language == "es" -> AppLanguageOption.SPANISH
            currentLocales[0]?.language == "en" -> AppLanguageOption.ENGLISH
            else -> AppLanguageOption.SYSTEM
        }
    }

    Scaffold(
        topBar = {
            CalcSuitsHeader(
                title = stringResource(R.string.settings),
                subtitle = stringResource(R.string.header_default_subtitle),
                onMenuClick = onMenuClick
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionHeader(
                icon = Icons.Default.Palette,
                title = stringResource(R.string.settings_section_appearance),
                locale = locale
            )
            CalcCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.settings_theme_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppThemeMode.entries.forEachIndexed { index, mode ->
                            SegmentedButton(
                                selected = settings.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = AppThemeMode.entries.size
                                ),
                                colors = calcSegmentedButtonColors(),
                                modifier = Modifier.testTag("theme_option_${mode.storageKey}")
                            ) {
                                Text(
                                    text = stringResource(mode.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = stringResource(R.string.settings_oled_black_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isEffectiveDark) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                }
                            )
                            Text(
                                text = stringResource(R.string.settings_oled_black_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isEffectiveDark) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                }
                            )
                        }
                        Switch(
                            checked = settings.useOledBlack,
                            onCheckedChange = onUseOledBlackChange,
                            enabled = isEffectiveDark,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainer,
                                uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                                disabledCheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                disabledCheckedTrackColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f),
                                disabledCheckedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                disabledUncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.5f),
                                disabledUncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.testTag("settings_oled_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = stringResource(R.string.settings_language_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        AppLanguageOption.entries.forEachIndexed { index, option ->
                            SegmentedButton(
                                selected = selectedLanguage == option,
                                onClick = {
                                    val targetLocales = if (option.tag.isEmpty()) {
                                        LocaleListCompat.getEmptyLocaleList()
                                    } else {
                                        LocaleListCompat.forLanguageTags(option.tag)
                                    }
                                    AppCompatDelegate.setApplicationLocales(targetLocales)
                                },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = AppLanguageOption.entries.size
                                ),
                                colors = calcSegmentedButtonColors(),
                                modifier = Modifier.testTag(
                                    "settings_lang_${option.tag.ifEmpty { "system" }}"
                                )
                            ) {
                                Text(
                                    text = stringResource(option.labelRes),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            SectionHeader(
                icon = Icons.Default.Tune,
                title = stringResource(R.string.settings_section_engine),
                locale = locale
            )
            CalcCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_angle_unit_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.settings_angle_unit_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CalcFilterChip(
                                selected = !settings.useRadians,
                                onClick = { onUseRadiansChange(false) },
                                label = { Text("DEG") },
                                modifier = Modifier.testTag("settings_deg_chip")
                            )
                            CalcFilterChip(
                                selected = settings.useRadians,
                                onClick = { onUseRadiansChange(true) },
                                label = { Text("RAD") },
                                modifier = Modifier.testTag("settings_rad_chip")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.settings_decimal_precision),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = extColors.technicalContainer,
                                border = BorderStroke(1.dp, extColors.technicalAccent.copy(alpha = 0.4f))
                            ) {
                                Text(
                                    text = pluralStringResource(
                                        R.plurals.settings_digits_count,
                                        settings.decimalPrecision,
                                        settings.decimalPrecision
                                    ),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = extColors.onTechnicalContainer
                                )
                            }
                        }
                        Slider(
                            value = settings.decimalPrecision.toFloat(),
                            onValueChange = { onDecimalPrecisionChange(it.roundToInt()) },
                            valueRange = 2f..12f,
                            steps = 9,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                activeTickColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f),
                                inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant,
                                inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.testTag("settings_precision_slider")
                        )
                        val preview = formatDecimal(
                            value = PI,
                            locale = locale,
                            minFraction = settings.decimalPrecision,
                            maxFraction = settings.decimalPrecision
                        )
                        Text(
                            text = stringResource(R.string.settings_precision_example, preview),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                    }
                }
            }

            SectionHeader(
                icon = Icons.Default.Vibration,
                title = stringResource(R.string.settings_section_interaction),
                locale = locale
            )
            CalcCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_haptic_title),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = stringResource(R.string.settings_haptic_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = settings.hapticEnabled,
                            onCheckedChange = onHapticChange,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainer,
                                uncheckedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.testTag("settings_haptic_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_clear_history_button"),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = extColors.destructiveText
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.7f))
                    ) {
                        Icon(
                            Icons.Default.DeleteSweep,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.settings_clear_history_button),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (historyClearedFeedback) {
                        Text(
                            text = stringResource(R.string.settings_history_cleared),
                            style = MaterialTheme.typography.bodySmall,
                            color = extColors.positive
                        )
                    }
                }
            }

            SectionHeader(
                icon = Icons.Default.Info,
                title = stringResource(R.string.settings_section_about),
                locale = locale
            )
            CalcCard(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = stringResource(R.string.settings_about_tagline),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.settings_about_author, AUTHOR_NAME),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.settings_about_copyright, AUTHOR_NAME),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("settings_about_copyright")
                        )
                        Text(
                            text = stringResource(R.string.settings_about_version, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Text(
                        text = stringResource(R.string.settings_about_gpl_warranty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("settings_about_gpl_warranty")
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    AboutActionButton(
                        icon = Icons.Default.Gavel,
                        label = stringResource(R.string.settings_about_license_button),
                        onClick = { showGplDialog = true },
                        modifier = Modifier.testTag("settings_about_license_button")
                    )
                    AboutActionButton(
                        icon = Icons.Default.Description,
                        label = stringResource(R.string.settings_about_third_party_button),
                        onClick = { showThirdPartyDialog = true },
                        modifier = Modifier.testTag("settings_about_third_party_button")
                    )
                    AboutActionButton(
                        icon = Icons.Default.Code,
                        label = stringResource(R.string.settings_about_source_button),
                        trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                        onClick = { runCatching { uriHandler.openUri(SOURCE_REPO_URL) } },
                        modifier = Modifier.testTag("settings_about_source_button")
                    )
                    AboutActionButton(
                        icon = Icons.Default.Policy,
                        label = stringResource(R.string.settings_about_privacy_button),
                        onClick = { showPrivacyDialog = true },
                        modifier = Modifier.testTag("settings_about_privacy_button")
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.settings_clear_dialog_title)) },
            text = { Text(stringResource(R.string.settings_clear_dialog_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onClearHistory()
                        showClearDialog = false
                        historyClearedFeedback = true
                    }
                ) {
                    Text(
                        text = stringResource(R.string.settings_clear_dialog_confirm),
                        color = extColors.destructiveText
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text(stringResource(R.string.settings_clear_dialog_cancel))
                }
            }
        )
    }

    if (showGplDialog) {
        AlertDialog(
            onDismissRequest = { showGplDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.settings_about_license_button)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_gpl_dialog_body, AUTHOR_NAME),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showGplDialog = false }) {
                    Text(stringResource(R.string.settings_about_close))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        runCatching { uriHandler.openUri(GPL_V3_URL) }
                    }
                ) {
                    Text(stringResource(R.string.settings_about_view_full_license))
                }
            }
        )
    }

    if (showThirdPartyDialog) {
        AlertDialog(
            onDismissRequest = { showThirdPartyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.settings_about_third_party_button)) },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_third_party_dialog_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showThirdPartyDialog = false }) {
                    Text(stringResource(R.string.settings_about_close))
                }
            }
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.settings_about_privacy_button),
                    modifier = Modifier.testTag("settings_about_privacy_dialog_title")
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = stringResource(R.string.settings_about_privacy_dialog_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("settings_about_privacy_dialog_body")
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrivacyDialog = false },
                    modifier = Modifier.testTag("settings_about_privacy_close_button")
                ) {
                    Text(stringResource(R.string.settings_about_close))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        runCatching { uriHandler.openUri(PRIVACY_POLICY_URL) }
                    },
                    modifier = Modifier.testTag("settings_about_privacy_full_button")
                ) {
                    Text(stringResource(R.string.settings_about_view_full_privacy))
                }
            }
        )
    }
}

@Composable
private fun AboutActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingIcon: ImageVector? = null
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(
    icon: ImageVector,
    title: String,
    locale: Locale
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title.uppercase(locale),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold
        )
    }
}
