package com.example.ui.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.media.extractVideoThumbnail
import com.example.data.model.AspectRatioPreset
import com.example.data.model.CaptionStyle
import com.example.data.model.ProjectStatus
import com.example.data.model.StudioLanguage
import com.example.data.model.formatTimecode
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavySurface
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StudioBrushes
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.VoidBlack

@Composable
fun SkBrandLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp
) {
    val preview = if (LocalInspectionMode.current) painterResource(R.drawable.sk_logo_mark) else null
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, StudioBrushes.cardBorderGlow, RoundedCornerShape(12.dp))
            .background(Color(0xFF060A18)),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = R.drawable.sk_logo_mark,
            contentDescription = "SK Clip AI Studio logo",
            placeholder = preview,
            error = preview,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun NeonGlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlightBorder: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    val borderBrush = if (highlightBorder) StudioBrushes.cardBorderGlow else Brush.linearGradient(
        listOf(NavyBorder, NavyBorder.copy(alpha = 0.6f))
    )
    Surface(
        modifier = modifier
            .clip(shape)
            .border(1.dp, borderBrush, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = NavySurface.copy(alpha = 0.92f),
        tonalElevation = 2.dp
    ) {
        Box(
            modifier = Modifier
                .background(StudioBrushes.cardGlassFill)
                .padding(contentPadding)
        ) {
            content()
        }
    }
}

@Composable
fun NeonGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    testTag: String = ""
) {
    val shape = RoundedCornerShape(14.dp)
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        shape = shape,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            disabledContainerColor = NavySurfaceElevated
        ),
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
            .clip(shape)
            .background(
                if (enabled && !isLoading) StudioBrushes.brandGradient
                else Brush.horizontalGradient(listOf(NavySurfaceElevated, NavySurfaceElevated))
            )
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = VoidBlack,
                strokeWidth = 2.dp
            )
        } else {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (enabled) VoidBlack else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (enabled) VoidBlack else TextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusPill(
    status: ProjectStatus,
    modifier: Modifier = Modifier
) {
    val (bg, fg) = when (status) {
        ProjectStatus.DRAFT -> NavySurfaceElevated to TextMuted
        ProjectStatus.UPLOADED -> RoyalBlue.copy(alpha = 0.2f) to RoyalBlue
        ProjectStatus.PROCESSING -> StatusWarning.copy(alpha = 0.2f) to StatusWarning
        ProjectStatus.READY -> ElectricCyan.copy(alpha = 0.18f) to ElectricCyan
        ProjectStatus.EXPORTED -> StatusSuccess.copy(alpha = 0.2f) to StatusSuccess
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = status.displayName.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

@Composable
fun TimecodeChip(
    text: String,
    accent: Color = ElectricCyan,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(VoidBlack.copy(alpha = 0.72f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
fun LanguageSelectorRow(
    selected: StudioLanguage,
    onSelect: (StudioLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StudioLanguage.entries.forEach { lang ->
            val isSelected = lang == selected
            FilterChip(
                selected = isSelected,
                onClick = { onSelect(lang) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("lang_chip_${lang.name.lowercase()}"),
                label = {
                    Text(
                        text = if (lang == StudioLanguage.ENGLISH) "EN" else "${lang.displayName} · ${lang.nativeLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                    selectedLabelColor = ElectricCyan,
                    containerColor = NavySurfaceElevated,
                    labelColor = TextMuted
                ),
                border = FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = isSelected,
                    borderColor = NavyBorder,
                    selectedBorderColor = ElectricCyan
                )
            )
        }
    }
}

@Composable
fun PremiumLockBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(ElectricPurple.copy(alpha = 0.22f))
            .border(1.dp, ElectricPurple.copy(alpha = 0.55f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = "Premium",
            tint = ElectricPurple,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = "PRO",
            style = MaterialTheme.typography.labelSmall,
            color = ElectricPurple
        )
    }
}

@Composable
fun VideoPreviewSurface(
    videoUri: String,
    durationMs: Long,
    trimStartMs: Long,
    trimEndMs: Long,
    audioMuted: Boolean,
    brightness: Float,
    aspectRatioPreset: AspectRatioPreset,
    captionStyle: CaptionStyle,
    captionText: String,
    onToggleMute: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var isPlaying by remember { mutableStateOf(false) }
    var thumbnail by remember(videoUri, trimStartMs) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(videoUri, trimStartMs) {
        if (videoUri.isNotBlank()) {
            thumbnail = extractVideoThumbnail(context, videoUri, trimStartMs)
        }
    }

    val boxRatio = when (aspectRatioPreset) {
        AspectRatioPreset.RATIO_9_16 -> 0.85f
        AspectRatioPreset.RATIO_16_9 -> 16f / 9f
        AspectRatioPreset.RATIO_1_1 -> 1f
    }

    val overlayAlpha = (brightness * 0.35f).coerceIn(-0.4f, 0.4f)
    val previewPlaceholder = if (LocalInspectionMode.current) painterResource(R.drawable.img_studio_hero) else null

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(VoidBlack)
            .border(1.dp, NavyBorder, RoundedCornerShape(18.dp))
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(if (aspectRatioPreset == AspectRatioPreset.RATIO_9_16) 0.58f else 1f)
                .aspectRatio(boxRatio)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF0A1024))
                .border(1.dp, StudioBrushes.cardBorderGlow, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (videoUri.isNotBlank() && isPlaying) {
                AndroidView(
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            setVideoURI(Uri.parse(videoUri))
                            setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                            setOnPreparedListener { mp ->
                                mp.isLooping = true
                                val vol = if (audioMuted) 0f else 1f
                                mp.setVolume(vol, vol)
                                seekTo(trimStartMs.toInt())
                                start()
                            }
                            setOnErrorListener { _, _, _ ->
                                isPlaying = false
                                true
                            }
                        }
                    },
                    update = { view ->
                        view.alpha = (1f + brightness * 0.25f).coerceIn(0.6f, 1.0f)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (thumbnail != null) {
                Image(
                    bitmap = thumbnail!!.asImageBitmap(),
                    contentDescription = "Video frame preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                AsyncImage(
                    model = R.drawable.img_studio_hero,
                    contentDescription = "Video preview placeholder",
                    placeholder = previewPlaceholder,
                    error = previewPlaceholder,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (overlayAlpha > 0f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = overlayAlpha))
                )
            } else if (overlayAlpha < 0f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = -overlayAlpha))
                )
            }

            // Top bar badges
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TimecodeChip(
                    text = "${formatTimecode(trimStartMs)} – ${formatTimecode(if (trimEndMs > 0L) trimEndMs else durationMs)}"
                )
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(VoidBlack.copy(alpha = 0.6f))
                        .testTag("preview_mute_button")
                ) {
                    Icon(
                        imageVector = if (audioMuted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                        contentDescription = if (audioMuted) "Unmute audio" else "Mute audio",
                        tint = if (audioMuted) StatusError else ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Play / Pause control
            if (videoUri.isNotBlank()) {
                IconButton(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(VoidBlack.copy(alpha = 0.65f))
                        .border(1.5.dp, ElectricCyan, CircleShape)
                        .testTag("preview_play_pause_button")
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause preview" else "Play preview",
                        tint = ElectricCyan,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Caption overlay preview
            if (captionText.isNotBlank()) {
                val (bg, fg, borderCol) = when (captionStyle) {
                    CaptionStyle.BASIC -> Triple(VoidBlack.copy(alpha = 0.72f), TextPrimary, Color.Transparent)
                    CaptionStyle.NEON_GLOW -> Triple(VoidBlack.copy(alpha = 0.80f), ElectricCyan, ElectricCyan)
                    CaptionStyle.KARAOKE -> Triple(ElectricPurple.copy(alpha = 0.85f), Color.White, ElectricCyan)
                    CaptionStyle.CINEMA -> Triple(Color.Black.copy(alpha = 0.90f), Color(0xFFFFE57F), Color.Transparent)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bg)
                        .border(if (borderCol != Color.Transparent) 1.dp else 0.dp, borderCol, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = captionText.take(64),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = StatusError.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, StatusError.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "Dismiss",
                style = MaterialTheme.typography.labelLarge,
                color = StatusError,
                modifier = Modifier
                    .clickable(onClick = onDismiss)
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
            )
        }
    }
}
