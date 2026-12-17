package com.example.ui.components

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
        AndroidColor.parseColor("#4A9FD8"),
        AndroidColor.parseColor("#22C55E"),
        AndroidColor.parseColor("#FB7185"),
        AndroidColor.parseColor("#FB923C")
    )
    val outlineColors = listOf(
        AndroidColor.BLACK,
        AndroidColor.parseColor("#263746"),
        AndroidColor.parseColor("#991B1B"),
        AndroidColor.parseColor("#581C87"),
        AndroidColor.WHITE,
        AndroidColor.TRANSPARENT
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("subtitle_settings_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Burmese Subtitle Styling
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, CardBorderBlue),
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.FormatColorText, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(20.dp))
                    Text("Subtitle Settings", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                }

                Text("စာလုံးအရောင် (Text Color)", style = MaterialTheme.typography.bodyMedium, color = DarkNavy)
                ColorSwatchRow(
                    colors = textColors,
                    selectedArgb = subtitleStyle.textColorArgb,
                    onSelect = { argb -> onUpdateSubtitle { it.copy(textColorArgb = argb) } },
                    testTagPrefix = "sub_text_color"
                )

                Text("အနားကွပ်အရောင် (Outline Color)", style = MaterialTheme.typography.bodyMedium, color = DarkNavy)
                ColorSwatchRow(
                    colors = outlineColors,
                    selectedArgb = subtitleStyle.outlineColorArgb,
                    onSelect = { argb -> onUpdateSubtitle { it.copy(outlineColorArgb = argb) } },
                    testTagPrefix = "sub_outline_color"
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("စာလုံးအထူ (Bold Font)", style = MaterialTheme.typography.bodyLarge, color = DarkNavy)
                        Text("Noto Sans Myanmar", style = MaterialTheme.typography.bodySmall, color = MutedGray)
                    }
                    Switch(
                        checked = subtitleStyle.isBold,
                        onCheckedChange = { bold -> onUpdateSubtitle { it.copy(isBold = bold) } },
                        colors = lightSwitchColors(),
                        modifier = Modifier.testTag("sub_bold_switch")
                    )
                }

                LabeledSlider(
                    label = "အပေါ် / အောက် နေရာ",
                    value = subtitleStyle.verticalPositionFraction,
                    valueRange = 0.12f..0.92f,
                    displayValue = "${(subtitleStyle.verticalPositionFraction * 100).toInt()}%",
                    onValueChange = { v -> onUpdateSubtitle { it.copy(verticalPositionFraction = v) } },
                    testTag = "sub_position_slider"
                )

                LabeledSlider(
                    label = "စာလုံးအရွယ်အစား",
                    value = subtitleStyle.fontSizeSp,
                    valueRange = 10f..26f,
                    displayValue = "${subtitleStyle.fontSizeSp.toInt()}sp",
                    onValueChange = { v -> onUpdateSubtitle { it.copy(fontSizeSp = v) } },
                    testTag = "sub_size_slider"
                )

                LabeledSlider(
                    label = "အနားကွပ် အထူ",
                    value = subtitleStyle.outlineWidthPx,
                    valueRange = 0f..16f,
                    displayValue = "${subtitleStyle.outlineWidthPx.toInt()}px",
                    onValueChange = { v -> onUpdateSubtitle { it.copy(outlineWidthPx = v) } },
                    testTag = "sub_outline_width_slider"
                )
            }
        }

        // Card 2: Original Subtitle Frosted Blur
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, CardBorderBlue),
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.BlurOn, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(20.dp))
                        Column {
                            Text("မူရင်းစာတန်း ဝါးရန် (Dark Smoked Blur)", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                            Text("အနက်အကြည် မှုန်ဝါးဝါး ဖြစ်စေသည်", style = MaterialTheme.typography.bodySmall, color = MutedGray)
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
                    LabeledSlider(
                        label = "အပေါ် / အောက် နေရာ",
                        value = blurMask.verticalPositionFraction,
                        valueRange = 0.10f..0.94f,
                        displayValue = "${(blurMask.verticalPositionFraction * 100).toInt()}%",
                        onValueChange = { v -> onUpdateBlur { it.copy(verticalPositionFraction = v) } },
                        testTag = "blur_position_slider"
                    )
                    LabeledSlider(
                        label = "အကျယ် (Width)",
                        value = blurMask.widthFraction,
                        valueRange = 0.25f..0.98f,
                        displayValue = "${(blurMask.widthFraction * 100).toInt()}%",
                        onValueChange = { v -> onUpdateBlur { it.copy(widthFraction = v) } },
                        testTag = "blur_width_slider"
                    )
                    LabeledSlider(
                        label = "အမြင့် (Height)",
                        value = blurMask.heightFraction,
                        valueRange = 0.04f..0.32f,
                        displayValue = "${(blurMask.heightFraction * 100).toInt()}%",
                        onValueChange = { v -> onUpdateBlur { it.copy(heightFraction = v) } },
                        testTag = "blur_height_slider"
                    )
                    LabeledSlider(
                        label = "မှုန်မှုန်အကြည် အတိုင်းအတာ",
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
    onSelectNaraVoice: (NaraVoice) -> Unit,
    onToggleNormalizeNumbers: (Boolean) -> Unit,
    onTestNaraVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("voice_settings_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = PureWhite,
            border = BorderStroke(1.dp, CardBorderBlue),
            shadowElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.RecordVoiceOver, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(20.dp))
                    Text("Voice & Transcribe Settings", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                }

                Text("Transcribe Engine", style = MaterialTheme.typography.bodyMedium, color = DarkNavy)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SttProvider.entries.forEach { provider ->
                        FilterChip(
                            selected = apiKeys.sttProvider == provider,
                            onClick = { onSelectSttProvider(provider) },
                            label = { Text(provider.displayName, style = MaterialTheme.typography.bodySmall) },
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

                Text("Nara Mini V1 Burmese Voice", style = MaterialTheme.typography.bodyMedium, color = DarkNavy)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NaraVoice.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                            style = MaterialTheme.typography.bodySmall,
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("မြန်မာဂဏန်းများကို စာသားဖြင့် ဖတ်ရန်", style = MaterialTheme.typography.bodyMedium, color = DarkNavy)
                    Switch(
                        checked = apiKeys.naraNormalizeNumbers,
                        onCheckedChange = onToggleNormalizeNumbers,
                        colors = lightSwitchColors()
                    )
                }

                if (naraDiagnostics.connectionStatus == NaraConnectionStatus.CONNECTED) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SoftGreenBg,
                        border = BorderStroke(1.dp, SoftGreenBorder)
                    ) {
                        Text(
                            text = "Nara Mini V1 Connected ✓ (${naraDiagnostics.testAudioDurationMs}ms sample ready)",
                            style = MaterialTheme.typography.bodySmall,
                            color = SoftGreenText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Button(
                    onClick = onTestNaraVoice,
                    enabled = !naraDiagnostics.isTestingVoice,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SoftSkyBlue,
                        contentColor = SoftBlue
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("voice_tab_test_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (naraDiagnostics.isTestingVoice) "Nara Mini V1 Testing..." else "Test Nara Mini V1 Voice",
                        style = MaterialTheme.typography.labelLarge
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
        shape = RoundedCornerShape(18.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, CardBorderBlue),
        shadowElevation = 2.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Title, contentDescription = null, tint = SoftBlue, modifier = Modifier.size(20.dp))
                Column {
                    Text("Logo & Watermark Settings", style = MaterialTheme.typography.titleMedium, color = DarkNavy)
                    Text(
                        text = "Logo အဝိုင်းနှင့် Watermark ကို Preview ပေါ်တွင် ဆွဲရွှေ့နိုင်သည်",
                        style = MaterialTheme.typography.bodySmall,
                        color = MutedGray
                    )
                }
            }

            // Circular Channel Logo Upload & Sizing
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SoftSkyBlue,
                border = BorderStroke(1.dp, CardBorderBlue)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val logoUri = branding.logoUriString
                        if (!logoUri.isNullOrBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(Uri.parse(logoUri))
                                    .build(),
                                contentDescription = "Selected Circular Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, SoftBlue, CircleShape)
                                    .testTag("selected_logo_thumbnail")
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = LightBlue,
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddPhotoAlternate,
                                        contentDescription = null,
                                        tint = SoftBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text("Circular Logo (အဝိုင်းပုံ Logo)", style = MaterialTheme.typography.bodyLarge, color = DarkNavy)
                            Text(
                                text = if (branding.logoUriString.isNullOrBlank()) "Logo ထည့်မထားသေးပါ" else "Logo ထည့်သွင်းပြီးပါပြီ",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedGray
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onPickLogoClick,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SoftBlue,
                                contentColor = PureWhite
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_logo_button")
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (branding.logoUriString.isNullOrBlank()) "Logo ထည့်ရန်" else "Logo ပြောင်းရန်",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        if (!branding.logoUriString.isNullOrBlank()) {
                            OutlinedButton(
                                onClick = onRemoveLogoClick,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CardBorderBlue),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = PureWhite,
                                    contentColor = DarkNavy
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("remove_logo_button")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove Logo", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("ဖယ်ရှား", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }

                    if (!branding.logoUriString.isNullOrBlank()) {
                        LabeledSlider(
                            label = "Logo အရွယ်အစား (Size)",
                            value = branding.logoSizeFraction,
                            valueRange = 0.08f..0.28f,
                            displayValue = "${(branding.logoSizeFraction * 100).toInt()}%",
                            onValueChange = { v -> onUpdateBranding { it.copy(logoSizeFraction = v) } },
                            testTag = "logo_size_slider"
                        )
                        LabeledSlider(
                            label = "Logo အလျားလိုက် နေရာ (X)",
                            value = branding.logoXFraction,
                            valueRange = 0.08f..0.92f,
                            displayValue = "${(branding.logoXFraction * 100).toInt()}%",
                            onValueChange = { v -> onUpdateBranding { it.copy(logoXFraction = v) } },
                            testTag = "logo_x_slider"
                        )
                        LabeledSlider(
                            label = "Logo အပေါ် / အောက် နေရာ (Y)",
                            value = branding.logoYFraction,
                            valueRange = 0.06f..0.94f,
                            displayValue = "${(branding.logoYFraction * 100).toInt()}%",
                            onValueChange = { v -> onUpdateBranding { it.copy(logoYFraction = v) } },
                            testTag = "logo_y_slider"
                        )
                    }
                }
            }

            HorizontalDivider(color = CardBorderBlue, thickness = 1.dp)

            OutlinedTextField(
                value = branding.watermarkText,
                onValueChange = { txt -> onUpdateBranding { it.copy(watermarkText = txt) } },
                label = { Text("Watermark Text") },
                placeholder = { Text("NT Recap") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge,
                shape = RoundedCornerShape(14.dp),
                colors = lightFieldColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("watermark_name_input")
            )

            LabeledSlider(
                label = "အလျားလိုက် နေရာ (Horizontal Position)",
                value = branding.watermarkXFraction,
                valueRange = 0.10f..0.90f,
                displayValue = "${(branding.watermarkXFraction * 100).toInt()}%",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkXFraction = v) } },
                testTag = "watermark_x_slider"
            )

            LabeledSlider(
                label = "အပေါ် / အောက် နေရာ (Vertical Position)",
                value = branding.watermarkYFraction,
                valueRange = 0.05f..0.95f,
                displayValue = "${(branding.watermarkYFraction * 100).toInt()}%",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkYFraction = v) } },
                testTag = "watermark_y_slider"
            )

            LabeledSlider(
                label = "စာလုံးအရွယ်အစား (Size)",
                value = branding.watermarkSizeSp,
                valueRange = 10f..30f,
                displayValue = "${branding.watermarkSizeSp.toInt()}sp",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkSizeSp = v) } },
                testTag = "watermark_size_slider"
            )

            LabeledSlider(
                label = "အကြည်နှုန်း (Opacity)",
                value = branding.watermarkAlpha,
                valueRange = 0.20f..1.0f,
                displayValue = "${(branding.watermarkAlpha * 100).toInt()}%",
                onValueChange = { v -> onUpdateBranding { it.copy(watermarkAlpha = v) } },
                testTag = "watermark_alpha_slider"
            )
        }
    }
}

@Composable
private fun ColorSwatchRow(
    colors: List<Int>,
    selectedArgb: Int,
    onSelect: (Int) -> Unit,
    testTagPrefix: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        colors.forEachIndexed { idx, argb ->
            val isSelected = selectedArgb == argb
            val isTransparent = android.graphics.Color.alpha(argb) == 0
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isTransparent) MutedGray else Color(argb))
                    .border(
                        width = if (isSelected) 2.5.dp else 1.2.dp,
                        color = if (isSelected) SoftBlue else LightBorderGray,
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) }
                    .testTag("${testTagPrefix}_$idx"),
                contentAlignment = Alignment.Center
            ) {
                if (isTransparent) {
                    Text("×", color = PureWhite, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = DarkNavy)
            Text(
                text = displayValue,
                style = MaterialTheme.typography.labelMedium,
                color = SoftBlue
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
}
