package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.StudioStrings
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.LightBlue
import com.example.ui.theme.MutedGray
import com.example.ui.theme.PendingBgGray
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SoftBlue
import com.example.ui.theme.SoftSkyBlue

/**
 * Friendly, airy welcome screen shown before a video is uploaded.
 * Keeps the compact `upload_video_button` centered and prominent; once a video is picked,
 * it disappears so the actual native-ratio video preview takes center stage.
 */
@Composable
fun EditorWelcomeContent(
    strings: StudioStrings,
    compactMode: Boolean,
    onPickVideoClick: () -> Unit,
    onOpenVoiceTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (compactMode) 4.dp else 12.dp, vertical = if (compactMode) 8.dp else 10.dp)
            .testTag("welcome_home_content"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (compactMode) 10.dp else 14.dp)
        ) {
            // Subtle studio hero artwork
            Image(
                painter = painterResource(id = R.drawable.img_welcome_studio_1797733071541),
                contentDescription = strings.welcomeTitle,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth(if (compactMode) 0.92f else 0.84f)
                    .height(if (compactMode) 96.dp else 142.dp)
                    .clip(RoundedCornerShape(16.dp))
            )

            // Welcome pill + title + intro copy
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = SoftSkyBlue,
                    border = BorderStroke(1.dp, CardBorderBlue)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = SoftBlue,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = strings.welcomeBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = SoftBlue,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Text(
                    text = strings.welcomeTitle,
                    style = if (compactMode) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                    color = DarkNavy,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                if (!compactMode) {
                    Text(
                        text = strings.welcomeSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MutedGray,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }
            }

            // Compact Upload Video button (preserved testTag & native-ratio preview flow)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onPickVideoClick,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LightBlue,
                        contentColor = DarkNavy
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 1.dp,
                        pressedElevation = 0.dp
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("upload_video_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.UploadFile,
                        contentDescription = strings.uploadVideo,
                        tint = SoftBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.uploadVideo,
                        style = MaterialTheme.typography.labelLarge,
                        color = DarkNavy,
                        maxLines = 1
                    )
                }

                if (!compactMode) {
                    Text(
                        text = strings.uploadHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedGray,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (!compactMode) {
                // 3-step How to Use card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("welcome_guide_card"),
                    shape = RoundedCornerShape(18.dp),
                    color = PendingBgGray,
                    border = BorderStroke(1.dp, CardBorderBlue)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = strings.howToTitle,
                            style = MaterialTheme.typography.titleSmall,
                            color = DarkNavy,
                            fontWeight = FontWeight.SemiBold
                        )
                        GuideStepRow(number = "1", title = strings.step1Title, description = strings.step1Desc)
                        GuideStepRow(number = "2", title = strings.step2Title, description = strings.step2Desc)
                        GuideStepRow(number = "3", title = strings.step3Title, description = strings.step3Desc)
                    }
                }

                // 2x2 Feature highlights
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FeatureHighlightTile(
                            icon = Icons.Rounded.AutoAwesome,
                            title = strings.highlightGeminiTitle,
                            subtitle = strings.highlightGeminiDesc,
                            modifier = Modifier.weight(1f)
                        )
                        FeatureHighlightTile(
                            icon = Icons.Rounded.Subtitles,
                            title = strings.highlightSubTitle,
                            subtitle = strings.highlightSubDesc,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FeatureHighlightTile(
                            icon = Icons.Rounded.RecordVoiceOver,
                            title = strings.highlightVoiceTitle,
                            subtitle = strings.highlightVoiceDesc,
                            modifier = Modifier.weight(1f)
                        )
                        FeatureHighlightTile(
                            icon = Icons.Rounded.MovieCreation,
                            title = strings.highlightExportTitle,
                            subtitle = strings.highlightExportDesc,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Friendly Gemini zero-key tip banner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CardBorderBlue),
                    color = SoftSkyBlue
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(SoftSkyBlue, PureWhite)
                                )
                            )
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(LightBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = SoftBlue,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.tipTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = DarkNavy,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = strings.tipBody,
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedGray
                            )
                        }
                        TextButton(
                            onClick = onOpenVoiceTab,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("welcome_open_voice_button")
                        ) {
                            Text(
                                text = strings.tipAction,
                                style = MaterialTheme.typography.labelSmall,
                                color = SoftBlue,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStepRow(
    number: String,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(LightBlue),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = number,
                style = MaterialTheme.typography.labelSmall,
                color = DarkNavy,
                fontWeight = FontWeight.Bold
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = DarkNavy
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MutedGray
            )
        }
    }
}

@Composable
private fun FeatureHighlightTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = PureWhite,
        border = BorderStroke(1.dp, CardBorderBlue)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(SoftSkyBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = SoftBlue,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = DarkNavy,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedGray,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
