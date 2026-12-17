package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BlurMaskConfig
import com.example.data.BrandingConfig
import com.example.data.EditorToolTab
import com.example.data.SubtitleStyleConfig

@Composable
fun FourEditorTilesBar(
    activeTab: EditorToolTab,
    onSelectTab: (EditorToolTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        EditorTileButton(
            label = "စာတန်းထိုးအရောင်",
            icon = Icons.Rounded.FormatColorText,
            selected = activeTab == EditorToolTab.SUBTITLE_STYLE,
            onClick = { onSelectTab(EditorToolTab.SUBTITLE_STYLE) },
            modifier = Modifier
                .weight(1f)
                .testTag("tile_subtitle_color")
        )
        EditorTileButton(
            label = "မူရင်းစာတန်းဝါး",
            icon = Icons.Rounded.BlurOn,
            selected = activeTab == EditorToolTab.ORIGINAL_BLUR,
            onClick = { onSelectTab(EditorToolTab.ORIGINAL_BLUR) },
            modifier = Modifier
                .weight(1f)
                .testTag("tile_original_blur")
        )
        EditorTileButton(
            label = "Key ချိန်း",
            icon = Icons.Rounded.Key,
            selected = activeTab == EditorToolTab.API_KEYS,
            onClick = { onSelectTab(EditorToolTab.API_KEYS) },
            modifier = Modifier
                .weight(1f)
                .testTag("tile_change_key")
        )
        EditorTileButton(
            label = "Logo & Watermark",
            icon = Icons.Rounded.AutoFixHigh,
            selected = activeTab == EditorToolTab.LOGO_WATERMARK,
            onClick = { onSelectTab(EditorToolTab.LOGO_WATERMARK) },
            modifier = Modifier
                .weight(1f)
                .testTag("tile_logo_watermark")
        )
    }
}

@Composable
private fun EditorTileButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(74.dp),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ActiveToolControlsPanel(
    activeTab: EditorToolTab,
    subtitleStyle: SubtitleStyleConfig,
    blurMask: BlurMaskConfig,
    branding: BrandingConfig,
    onUpdateSubtitle: ((SubtitleStyleConfig) -> SubtitleStyleConfig) -> Unit,
    onUpdateBlur: ((BlurMaskConfig) -> BlurMaskConfig) -> Unit,
    onUpdateBranding: ((BrandingConfig) -> BrandingConfig) -> Unit,
    onPickLogoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = activeTab != EditorToolTab.NONE && activeTab != EditorToolTab.API_KEYS,
        enter = expandVertically(),
        exit = shrinkVertically(),
        modifier = modifier
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (activeTab) {
                    EditorToolTab.SUBTITLE_STYLE -> {
                        SubtitleStyleControls(
                            style = subtitleStyle,
                            onUpdate = onUpdateSubtitle
                        )
                    }
                    EditorToolTab.ORIGINAL_BLUR -> {
                        BlurMaskControls(
                            blur = blurMask,
                            onUpdate = onUpdateBlur
                        )
                    }
                    EditorToolTab.LOGO_WATERMARK -> {
                        LogoWatermarkControls(
                            branding = branding,
                            onUpdate = onUpdateBranding,
                            onPickLogoClick = onPickLogoClick
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun SubtitleStyleControls(
    style: SubtitleStyleConfig,
    onUpdate: ((SubtitleStyleConfig) -> SubtitleStyleConfig) -> Unit
) {
    val textColors = listOf(
        AndroidColor.WHITE,
        AndroidColor.parseColor("#FACC15"), // Yellow
        AndroidColor.parseColor("#22D3EE"), // Cyan
        AndroidColor.parseColor("#4ADE80"), // Lime
        AndroidColor.parseColor("#FB7185"), // Coral Pink
        AndroidColor.parseColor("#FB923C")  // Orange
    )
    val outlineColors = listOf(
        AndroidColor.BLACK,
        AndroidColor.parseColor("#0F172A"), // Navy
        AndroidColor.parseColor("#991B1B"), // Crimson
        AndroidColor.parseColor("#581C87"), // Purple
        AndroidColor.WHITE,
        AndroidColor.TRANSPARENT // No outline
    )

    Text("စာတန်းထိုး စတိုင်ပြင်ဆင်ရန်", style = MaterialTheme.typography.titleMedium)

    Text("စာလုံးအရောင် (Text Color)", style = MaterialTheme.typography.bodyMedium)
    ColorSwatchRow(
        colors = textColors,
        selectedArgb = style.textColorArgb,
        onSelect = { argb -> onUpdate { it.copy(textColorArgb = argb) } },
        testTagPrefix = "sub_text_color"
    )

    Text("အနားကွပ်အရောင် (Outline Color)", style = MaterialTheme.typography.bodyMedium)
    ColorSwatchRow(
        colors = outlineColors,
        selectedArgb = style.outlineColorArgb,
        onSelect = { argb -> onUpdate { it.copy(outlineColorArgb = argb) } },
        testTagPrefix = "sub_outline_color"
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("စာလုံးအထူ (Bold Font)", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text("Noto Sans Myanmar Bold", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = style.isBold,
            onCheckedChange = { bold -> onUpdate { it.copy(isBold = bold) } },
            modifier = Modifier.testTag("sub_bold_switch")
        )
    }

    LabeledSlider(
        label = "အပေါ် / အောက် နေရာ",
        value = style.verticalPositionFraction,
        valueRange = 0.12f..0.92f,
        displayValue = "${(style.verticalPositionFraction * 100).toInt()}%",
        onValueChange = { v -> onUpdate { it.copy(verticalPositionFraction = v) } },
        testTag = "sub_position_slider"
    )

    LabeledSlider(
        label = "စာလုံးအရွယ်အစား",
        value = style.fontSizeSp,
        valueRange = 14f..34f,
        displayValue = "${style.fontSizeSp.toInt()}sp",
        onValueChange = { v -> onUpdate { it.copy(fontSizeSp = v) } },
        testTag = "sub_size_slider"
    )

    LabeledSlider(
        label = "အနားကွပ် အထူ",
        value = style.outlineWidthPx,
        valueRange = 0f..16f,
        displayValue = "${style.outlineWidthPx.toInt()}px",
        onValueChange = { v -> onUpdate { it.copy(outlineWidthPx = v) } },
        testTag = "sub_outline_width_slider"
    )
}

@Composable
private fun BlurMaskControls(
    blur: BlurMaskConfig,
    onUpdate: ((BlurMaskConfig) -> BlurMaskConfig) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("မူရင်းစာတန်း ဝါးရန် (Frosted Blur)", style = MaterialTheme.typography.titleMedium)
            Text("အမဲကွက်မဟုတ်ဘဲ မှုန်မှုန်အကြည်လေး ဖြစ်စေသည်", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = blur.enabled,
            onCheckedChange = { enabled -> onUpdate { it.copy(enabled = enabled) } },
            modifier = Modifier.testTag("blur_enabled_switch")
        )
    }

    if (blur.enabled) {
        LabeledSlider(
            label = "အပေါ် / အောက် နေရာ",
            value = blur.verticalPositionFraction,
            valueRange = 0.10f..0.94f,
            displayValue = "${(blur.verticalPositionFraction * 100).toInt()}%",
            onValueChange = { v -> onUpdate { it.copy(verticalPositionFraction = v) } },
            testTag = "blur_position_slider"
        )
        LabeledSlider(
            label = "အကျယ် (Width Size)",
            value = blur.widthFraction,
            valueRange = 0.25f..0.98f,
            displayValue = "${(blur.widthFraction * 100).toInt()}%",
            onValueChange = { v -> onUpdate { it.copy(widthFraction = v) } },
            testTag = "blur_width_slider"
        )
        LabeledSlider(
            label = "အမြင့် (Height Size)",
            value = blur.heightFraction,
            valueRange = 0.04f..0.32f,
            displayValue = "${(blur.heightFraction * 100).toInt()}%",
            onValueChange = { v -> onUpdate { it.copy(heightFraction = v) } },
            testTag = "blur_height_slider"
        )
        LabeledSlider(
            label = "မှုန်မှုန်အကြည် အတိုင်းအတာ",
            value = blur.frostIntensity,
            valueRange = 0.15f..0.75f,
            displayValue = "${(blur.frostIntensity * 100).toInt()}%",
            onValueChange = { v -> onUpdate { it.copy(frostIntensity = v) } },
            testTag = "blur_frost_slider"
        )
    }
}

@Composable
private fun LogoWatermarkControls(
    branding: BrandingConfig,
    onUpdate: ((BrandingConfig) -> BrandingConfig) -> Unit,
    onPickLogoClick: () -> Unit
) {
    Text("Logo ပုံအဝိုင်း & Watermark ပြင်ဆင်ရန်", style = MaterialTheme.typography.titleMedium)
    Text(
        text = "9:16 Preview ပေါ်မှာ Logo ပုံအဝိုင်းနဲ့ Watermark ကို လက်နဲ့ဆွဲပြီး ကြိုက်တဲ့နေရာ ရွှေ့ထားနိုင်ပါတယ်။",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onPickLogoClick,
            modifier = Modifier
                .weight(1f)
                .testTag("pick_logo_button")
        ) {
            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (branding.logoUriString == null) "Logo ပုံရွေးရန်" else "Logo ပြောင်းရန်")
        }
        if (branding.logoUriString != null) {
            OutlinedButton(
                onClick = { onUpdate { it.copy(logoUriString = null) } },
                modifier = Modifier.testTag("remove_logo_button")
            ) {
                Text("ဖယ်ရှား")
            }
        }
    }

    LabeledSlider(
        label = "Logo အဝိုင်း အရွယ်အစား",
        value = branding.logoSizeFraction,
        valueRange = 0.08f..0.32f,
        displayValue = "${(branding.logoSizeFraction * 100).toInt()}%",
        onValueChange = { v -> onUpdate { it.copy(logoSizeFraction = v) } },
        testTag = "logo_size_slider"
    )

    OutlinedTextField(
        value = branding.watermarkText,
        onValueChange = { txt -> onUpdate { it.copy(watermarkText = txt) } },
        label = { Text("Watermark Name") },
        singleLine = true,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("watermark_name_input")
    )

    LabeledSlider(
        label = "Watermark အရွယ်အစား",
        value = branding.watermarkSizeSp,
        valueRange = 10f..30f,
        displayValue = "${branding.watermarkSizeSp.toInt()}sp",
        onValueChange = { v -> onUpdate { it.copy(watermarkSizeSp = v) } },
        testTag = "watermark_size_slider"
    )

    LabeledSlider(
        label = "Watermark အကြည်နှုန်း",
        value = branding.watermarkAlpha,
        valueRange = 0.25f..1.0f,
        displayValue = "${(branding.watermarkAlpha * 100).toInt()}%",
        onValueChange = { v -> onUpdate { it.copy(watermarkAlpha = v) } },
        testTag = "watermark_alpha_slider"
    )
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
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isTransparent) Color.DarkGray else Color(argb))
                    .border(
                        width = if (isSelected) 3.dp else 1.5.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.4f),
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) }
                    .testTag("${testTagPrefix}_$idx"),
                contentAlignment = Alignment.Center
            ) {
                if (isTransparent) {
                    Text("×", color = Color.White, fontWeight = FontWeight.Bold)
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
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                displayValue,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}
