package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.ApiKeysConfig
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.NaraConnectionStatus
import com.example.data.NaraTtsDiagnosticsState
import com.example.data.NaraVoice
import com.example.data.SttProvider
import com.example.data.SubtitleStyleConfig
import com.example.data.TranslationProvider
import com.example.ui.StudioStrings
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.LightBlue
import com.example.ui.theme.LightBorderGray
import com.example.ui.theme.MutedGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import com.example.ui.theme.SoftGreenBg
import com.example.ui.theme.SoftGreenBorder
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftSkyBlue

@Composable
fun SubtitleSettingsSection(
    subtitleStyle: SubtitleStyleConfig,
    blurMask: BlurMaskConfig,
    onUpdateSubtitle: ((SubtitleStyleConfig) -> SubtitleStyleConfig) -> Unit,
    onUpdateBlur: ((BlurMaskConfig) -> BlurMaskConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val textColors = listOf(
        AndroidColor.WHITE,
        AndroidColor.parseColor("#FACC15"),
        AndroidColor.parseColor("#56A8EE"),
        AndroidColor.parseColor("#22C55E"),
        AndroidColor.parseColor("#FB7185"),
        AndroidColor.parseColor("#FB923C")
    )
    val outlineColors = listOf(
        AndroidColor.BLACK,
        AndroidColor.parseColor("#1F3244"),
        AndroidColor.parseColor("#991B1B"),
        AndroidColor.parseColor("#581C87"),
        AndroidColor.WHITE,
        AndroidColor.TRANSPARENT
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("subtitle_settings_section"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Card 1: Ultra-compact Burmese Subtitle Styling
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, CardBorderBlue),
            shadowElevation = 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.FormatColorText, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                        Text(
                            "Subtitle",
                            style = MaterialTheme.typography.titleMedium,
                            color = DarkNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Bold", style = MaterialTheme.typography.labelSmall, color = MutedGray)
                        Switch(
                            checked = subtitleStyle.isBold,
                            onCheckedChange = { bold -> onUpdateSubtitle { it.copy(isBold = bold) } },
                            colors = lightSwitchColors(),
                            modifier = Modifier.testTag("sub_bold_switch")
                        )
                    }
                }

                ColorSwatchRow(
                    label = "စာသား",
                    colors = textColors,
                    selectedArgb = subtitleStyle.textColorArgb,
                    onSelect = { argb -> onUpdateSubtitle { it.copy(textColorArgb = argb) } },
                    testTagPrefix = "sub_text_color"
                )

                ColorSwatchRow(
                    label = "အနားကွပ်",
                    colors = outlineColors,
                    selectedArgb = subtitleStyle.outlineColorArgb,
                    onSelect = { argb -> onUpdateSubtitle { it.copy(outlineColorArgb = argb) } },
                    testTagPrefix = "sub_outline_color"
                )

                CompactSlider(
                    label = "နေရာ (Y)",
                    value = subtitleStyle.verticalPositionFraction,
                    valueRange = 0.12f..0.92f,
                    displayValue = "${(subtitleStyle.verticalPositionFraction * 100).toInt()}%",
                    onValueChange = { v -> onUpdateSubtitle { it.copy(verticalPositionFraction = v) } },
                    testTag = "sub_position_slider"
                )

                CompactSlider(
                    label = "အရွယ်",
                    value = subtitleStyle.fontSizeSp,
                    valueRange = 10f..26f,
                    displayValue = "${subtitleStyle.fontSizeSp.toInt()}sp",
                    onValueChange = { v -> onUpdateSubtitle { it.copy(fontSizeSp = v) } },
                    testTag = "sub_size_slider"
                )

                CompactSlider(
                    label = "အနားကွပ်အထူ",
                    value = subtitleStyle.outlineWidthPx,
                    valueRange = 0f..16f,
                    displayValue = "${subtitleStyle.outlineWidthPx.toInt()}px",
                    onValueChange = { v -> onUpdateSubtitle { it.copy(outlineWidthPx = v) } },
                    testTag = "sub_outline_width_slider"
                )
            }
        }

        // Card 2: Ultra-compact Dark Smoked Blur Mask
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, CardBorderBlue),
            shadowElevation = 1.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.BlurOn, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                        Column {
                            Text("မူရင်းစာတန်း ဝါးရန် (Dark Blur)", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                            Text("အနက်အကြည် မှုန်ဝါးဝါး ဖြစ်စေသည်", style = MaterialTheme.typography.labelSmall, color = MutedGray)
                        }
                    }
                    Switch(
                        checked = blurMask.enabled,
                        onCheckedChange = { enabled -> onUpdateBlur { it.copy(enabled = enabled) } },
                        colors = lightSwitchColors(),
                        modifier = Modifier.testTag("blur_enabled_switch")
                    )
                }

                if (blurMask.enabled) {
                    CompactSlider(
                        label = "နေရာ (Y)",
                        value = blurMask.verticalPositionFraction,
                        valueRange = 0.10f..0.94f,
                        displayValue = "${(blurMask.verticalPositionFraction * 100).toInt()}%",
                        onValueChange = { v -> onUpdateBlur { it.copy(verticalPositionFraction = v) } },
                        testTag = "blur_position_slider"
                    )
                    CompactSlider(
                        label = "အကျယ်",
                        value = blurMask.widthFraction,
                        valueRange = 0.25f..0.98f,
                        displayValue = "${(blurMask.widthFraction * 100).toInt()}%",
                        onValueChange = { v -> onUpdateBlur { it.copy(widthFraction = v) } },
                        testTag = "blur_width_slider"
                    )
                    CompactSlider(
                        label = "အမြင့်",
                        value = blurMask.heightFraction,
                        valueRange = 0.04f..0.32f,
                        displayValue = "${(blurMask.heightFraction * 100).toInt()}%",
                        onValueChange = { v -> onUpdateBlur { it.copy(heightFraction = v) } },
                        testTag = "blur_height_slider"
                    )
                    CompactSlider(
                        label = "မှုန်ဝါးမှု",
                        value = blurMask.frostIntensity,
                        valueRange = 0.15f..0.75f,
                        displayValue = "${(blurMask.frostIntensity * 100).toInt()}%",
                        onValueChange = { v -> onUpdateBlur { it.copy(frostIntensity = v) } },
                        testTag = "blur_frost_slider"
                    )
                }
            }
        }
    }
}

@Composable
fun VoiceSettingsSection(
    apiKeys: ApiKeysConfig,
    naraDiagnostics: NaraTtsDiagnosticsState,
    onSelectSttProvider: (SttProvider) -> Unit,
    onSelectTranslationProvider: (TranslationProvider) -> Unit = {},
    onSelectNaraVoice: (NaraVoice) -> Unit,
    onToggleNormalizeNumbers: (Boolean) -> Unit,
    onTestNaraVoice: () -> Unit,
    modifier: Modifier = Modifier,
    strings: StudioStrings? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_settings_section"),
        shape = RoundedCornerShape(14.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, CardBorderBlue),
        shadowElevation = 1.dp
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            val isCompact = maxWidth < 250.dp
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                    Text(
                        text = if (isCompact) {
                            strings?.voicePanelHeaderCompact ?: "Voice & STT"
                        } else {
                            strings?.voicePanelHeader ?: "Voice & Transcribe"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = DarkNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SttProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = apiKeys.sttProvider == provider,
                                onClick = { onSelectSttProvider(provider) },
                                label = {
                                    Text(
                                        provider.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LightBlue,
                                    selectedLabelColor = DarkNavy,
                                    containerColor = PureWhite,
                                    labelColor = MutedGray
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = apiKeys.sttProvider == provider,
                                    borderColor = LightBorderGray,
                                    selectedBorderColor = SoftBlue
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("stt_provider_chip_${provider.name}")
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SttProvider.entries.forEach { provider ->
                            FilterChip(
                                selected = apiKeys.sttProvider == provider,
                                onClick = { onSelectSttProvider(provider) },
                                label = {
                                    Text(
                                        provider.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LightBlue,
                                    selectedLabelColor = DarkNavy,
                                    containerColor = PureWhite,
                                    labelColor = MutedGray
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = apiKeys.sttProvider == provider,
                                    borderColor = LightBorderGray,
                                    selectedBorderColor = SoftBlue
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stt_provider_chip_${provider.name}")
                            )
                        }
                    }
                }

                if (apiKeys.sttProvider == SttProvider.GEMINI_AI) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SoftSkyBlue,
                        border = BorderStroke(1.dp, CardBorderBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_free_stt_badge")
                    ) {
                        Text(
                            text = strings?.geminiSttBadge ?: "Gemini AI Transcribe • API Key နဲ့ Billing ချိတ်ရန် မလိုပါ",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Text(
                    text = if (isCompact) {
                        strings?.translateHeaderCompact ?: "Translate AI"
                    } else {
                        strings?.translateHeader ?: "Burmese Translate AI"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = DarkNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TranslationProvider.entries.forEach { provider ->
                        FilterChip(
                            selected = apiKeys.translationProvider == provider,
                            onClick = { onSelectTranslationProvider(provider) },
                            label = {
                                Text(
                                    provider.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LightBlue,
                                selectedLabelColor = DarkNavy,
                                containerColor = PureWhite,
                                labelColor = MutedGray
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = apiKeys.translationProvider == provider,
                                borderColor = LightBorderGray,
                                selectedBorderColor = SoftBlue
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("translate_provider_chip_${provider.name}")
                        )
                    }
                }

                if (apiKeys.translationProvider == TranslationProvider.GEMINI_AI) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SoftSkyBlue,
                        border = BorderStroke(1.dp, CardBorderBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gemini_free_translate_badge")
                    ) {
                        Text(
                            text = strings?.geminiTranslateBadge ?: "Gemini AI Translate • API Key နဲ့ Billing ချိတ်ရန် မလိုပါ",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlue,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }

                Text(
                    text = if (isCompact) {
                        strings?.naraVoiceHeaderCompact ?: "Nara Burmese Voice"
                    } else {
                        strings?.naraVoiceHeader ?: "Nara Mini V1 Burmese Voice"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = DarkNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (isCompact) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        NaraVoice.entries.forEach { voice ->
                            val isSupported = naraDiagnostics.availableVoices.isEmpty() ||
                                voice.voiceId in naraDiagnostics.availableVoices
                            FilterChip(
                                selected = apiKeys.naraVoice == voice,
                                enabled = isSupported,
                                onClick = { onSelectNaraVoice(voice) },
                                label = {
                                    Text(
                                        text = voice.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = LightBlue,
                                    selectedLabelColor = DarkNavy,
                                    containerColor = PureWhite,
                                    labelColor = MutedGray
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = isSupported,
                                    selected = apiKeys.naraVoice == voice,
                                    borderColor = LightBorderGray,
                                    selectedBorderColor = SoftBlue
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_tab_chip_${voice.voiceId}")
                            )
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        NaraVoice.entries.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                pair.forEach { voice ->
                                    val isSupported = naraDiagnostics.availableVoices.isEmpty() ||
                                        voice.voiceId in naraDiagnostics.availableVoices
                                    FilterChip(
                                        selected = apiKeys.naraVoice == voice,
                                        enabled = isSupported,
                                        onClick = { onSelectNaraVoice(voice) },
                                        label = {
                                            Text(
                                                text = voice.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = LightBlue,
                                            selectedLabelColor = DarkNavy,
                                            containerColor = PureWhite,
                                            labelColor = MutedGray
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = isSupported,
                                            selected = apiKeys.naraVoice == voice,
                                            borderColor = LightBorderGray,
                                            selectedBorderColor = SoftBlue
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("voice_tab_chip_${voice.voiceId}")
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "မြန်မာဂဏန်းများ စာသားဖတ်ရန်",
                        style = MaterialTheme.typography.bodySmall,
                        color = DarkNavy,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    )
                    Switch(
                        checked = apiKeys.naraNormalizeNumbers,
                        onCheckedChange = onToggleNormalizeNumbers,
                        colors = lightSwitchColors()
                    )
                }

                if (naraDiagnostics.connectionStatus == NaraConnectionStatus.CONNECTED) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SoftGreenBg,
                        border = BorderStroke(1.dp, SoftGreenBorder)
                    ) {
                        Text(
                            text = "Nara Mini V1 Connected ✓ (${naraDiagnostics.testAudioDurationMs}ms)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftGreenText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                Button(
                    onClick = onTestNaraVoice,
                    enabled = !naraDiagnostics.isTestingVoice,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SoftSkyBlue,
                        contentColor = SoftBlue
                    ),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("voice_tab_test_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            naraDiagnostics.isTestingVoice -> "Testing..."
                            isCompact -> "Test Voice"
                            else -> "Test Nara Mini V1 Voice"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun WatermarkSettingsSection(
    branding: BrandingConfig,
    onUpdateBranding: ((BrandingConfig) -> BrandingConfig) -> Unit,
    onPickLogoClick: () -> Unit = {},
    onRemoveLogoClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("watermark_settings_section"),
        shape = RoundedCornerShape(14.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, CardBorderBlue),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.Title, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(16.dp))
                Text("Logo & Watermark", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
            }

            // Ultra-compact Circular Logo bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SoftSkyBlue,
                border = BorderStroke(1.dp, CardBorderBlue)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    val isCompactLogo = maxWidth < 220.dp
                    val logoUri = branding.logoUriString
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val logoAvatar: @Composable () -> Unit = {
                            if (!logoUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(Uri.parse(logoUri))
                                        .build(),
                                    contentDescription = "Selected Circular Logo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .border(1.2.dp, SoftBlue, CircleShape)
                                        .testTag("selected_logo_thumbnail")
                                )
                            } else {
                                Surface(
                                    shape = CircleShape,
                                    color = LightBlue,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.AddPhotoAlternate,
                                            contentDescription = null,
                                            tint = SoftBlue,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (isCompactLogo) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                logoAvatar()
                                Text(
                                    text = if (logoUri.isNullOrBlank()) "Circular Logo" else "Logo Ready",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = DarkNavy,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = onPickLogoClick,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SoftBlue,
                                    contentColor = PureWhite
                                ),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("pick_logo_button")
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (logoUri.isNullOrBlank()) "Logo ထည့်ရန်" else "Logo ပြောင်း",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!logoUri.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = onRemoveLogoClick,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CardBorderBlue),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = PureWhite,
                                        contentColor = DarkNavy
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("remove_logo_button")
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Logo", modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("ဖယ်ရှား", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                logoAvatar()
                                Button(
                                    onClick = onPickLogoClick,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = SoftBlue,
                                        contentColor = PureWhite
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("pick_logo_button")
                                ) {
                                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = if (logoUri.isNullOrBlank()) "Logo ထည့်ရန်" else "Logo ပြောင်း",
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (!logoUri.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = onRemoveLogoClick,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, CardBorderBlue),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = PureWhite,
                                            contentColor = DarkNavy
                                        ),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("remove_logo_button")
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Logo", modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("ဖယ်ရှား", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    }
                                }
                            }
                        }

                    if (!branding.logoUriString.isNullOrBlank()) {
                        CompactSlider(
                            label = "Logo Size",
                            value = branding.logoSizeFraction,
                            valueRange = 0.08f..0.28f,
                            displayValue = "${(branding.logoSizeFraction * 100).toInt()}%",
                            onValueChange = { v -> onUpdateBranding { it.copy(logoSizeFraction = v) } },
                            testTag = "logo_size_slider"
                        )
                        CompactSlider(
                            label = "Logo X",
                            value = branding.logoXFraction,
                            valueRange = 0.08f..0.92f,
                            displayValue = "${(branding.logoXFraction * 100).toInt()}%",
                            onValueChange = { v -> onUpdateBranding { it.copy(logoXFraction = v) } },
                            testTag = "logo_x_slider"
                        )
                        CompactSlider(
                            label = "Logo Y",
                            value = branding.logoYFraction,
                            valueRange = 0.06f..0.94f,
                            displayValue = "${(branding.logoYFraction * 100).toInt()}%",
                            onValueChange = { v -> onUpdateBranding { it.copy(logoYFraction = v) } },
                            testTag = "logo_y_slider"
                        )
                    }
                    }
                }
            }

            OutlinedTextField(
                value = branding.watermarkText,
                onValueChange = { txt -> onUpdateBranding { it.copy(watermarkText = txt) } },
                label = { Text("Watermark Text") },
                placeholder = { Text("NT Recap") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(12.dp),
                colors = lightFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("watermark_name_input")
            )

            CompactSlider(
                label = "Watermark X",
                value = branding.watermarkXFraction,
                valueRange = 0.10f..0.90f,
                displayValue = "${(branding.watermarkXFraction * 100).toInt()}%",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkXFraction = v) } },
                testTag = "watermark_x_slider"
            )

            CompactSlider(
                label = "Watermark Y",
                value = branding.watermarkYFraction,
                valueRange = 0.05f..0.95f,
                displayValue = "${(branding.watermarkYFraction * 100).toInt()}%",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkYFraction = v) } },
                testTag = "watermark_y_slider"
            )

            CompactSlider(
                label = "Size",
                value = branding.watermarkSizeSp,
                valueRange = 10f..30f,
                displayValue = "${branding.watermarkSizeSp.toInt()}sp",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkSizeSp = v) } },
                testTag = "watermark_size_slider"
            )

            CompactSlider(
                label = "Opacity",
                value = branding.watermarkAlpha,
                valueRange = 0.20f..1.0f,
                displayValue = "${(branding.watermarkAlpha * 100).toInt()}%",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkAlpha = v) } },
                testTag = "watermark_alpha_slider"
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorSwatchRow(
    label: String,
    colors: List<Int>,
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
    testTagPrefix: String
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 290.dp
        if (isCompact) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = DarkNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    colors.forEachIndexed { idx, argb ->
                        val isSelected = selectedArgb == argb
                        val isTransparent = android.graphics.Color.alpha(argb) == 0
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (isTransparent) MutedGray else Color(argb))
                                .border(
                                    width = if (isSelected) 2.2.dp else 1.dp,
                                    color = if (isSelected) SoftBlue else LightBorderGray,
                                    shape = CircleShape
                                )
                                .clickable { onSelect(argb) }
                                .testTag("${testTagPrefix}_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isTransparent) {
                                Text("×", color = PureWhite, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = DarkNavy,
                    modifier = Modifier.width(60.dp)
                )
                colors.forEachIndexed { idx, argb ->
                    val isSelected = selectedArgb == argb
                    val isTransparent = android.graphics.Color.alpha(argb) == 0
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(if (isTransparent) MutedGray else Color(argb))
                            .border(
                                width = if (isSelected) 2.2.dp else 1.dp,
                                color = if (isSelected) SoftBlue else LightBorderGray,
                                shape = CircleShape
                            )
                            .clickable { onSelect(argb) }
                            .testTag("${testTagPrefix}_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isTransparent) {
                            Text("×", color = PureWhite, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 250.dp
        if (isCompact) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = DarkNavy,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = displayValue,
                        style = MaterialTheme.typography.labelSmall,
                        color = SoftBlue,
                        maxLines = 1
                    )
                }
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = valueRange,
                    colors = SliderDefaults.colors(
                        thumbColor = SoftBlue,
                        activeTrackColor = SoftBlue,
                        inactiveTrackColor = LightBlue
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = DarkNavy,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(86.dp)
                )
                Slider(
                    value = value,
                    onValueChange = onValueChange,
                    valueRange = valueRange,
                    colors = SliderDefaults.colors(
                        thumbColor = SoftBlue,
                        activeTrackColor = SoftBlue,
                        inactiveTrackColor = LightBlue
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag(testTag)
                )
                Text(
                    text = displayValue,
                    style = MaterialTheme.typography.labelSmall,
                    color = SoftBlue,
                    maxLines = 1,
                    modifier = Modifier.width(38.dp)
                )
            }
        }
    }
}
