package com.jussicodes.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Tracks
import com.rcmiku.ncmapi.api.player.SongLevel

data class AudioQualitySpec(
    val label: String,
    val isHiRes: Boolean,
    val isLossless: Boolean
)

/** 当前实际选中的音轨 Format；未解析出来时返回 null。 */
private fun selectedAudioFormat(tracks: Tracks?): Format? {
    if (tracks == null) return null
    val audioGroup = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
        ?: return null
    for (i in 0 until audioGroup.length) {
        if (audioGroup.isTrackSelected(i)) return audioGroup.getTrackFormat(i)
    }
    return audioGroup.getTrackFormat(0)
}

/** 封面顶部展示的音频格式信息：格式、码率、采样率。 */
data class AudioFormatInfo(
    val format: String?,
    val bitrateKbps: Int?,
    val sampleRateKHz: Float?,
) {
    val details: String
        get() = buildList {
            bitrateKbps?.takeIf { it > 0 }?.let { add("$it kb/s") }
            sampleRateKHz?.takeIf { it > 0f }?.let {
                val value = if (it % 1f == 0f) {
                    it.toInt().toString()
                } else {
                    String.format(java.util.Locale.US, "%.1f", it)
                }
                add("$value kHz")
            }
        }.joinToString(" • ")
}

/** 从 Media3 已选音轨解析展示信息；RetroMusicPlayer 同样用这三个字段。 */
fun resolveAudioFormatInfo(tracks: Tracks?): AudioFormatInfo {
    val format = selectedAudioFormat(tracks) ?: return AudioFormatInfo(null, null, null)
    val mime = format.sampleMimeType.orEmpty().lowercase()
    val label = when {
        mime.isBlank() -> null
        mime.contains("mpeg") || mime.contains("mp3") -> "MP3"
        mime.contains("flac") -> "FLAC"
        mime.contains("wav") -> "WAV"
        mime.contains("m4a") || mime.contains("mp4") -> "M4A"
        mime.contains("aac") -> "AAC"
        mime.contains("ogg") -> "OGG"
        mime.contains("opus") -> "OPUS"
        else -> mime.substringAfterLast("/").uppercase()
    }
    val kbps = format.bitrate.takeIf { it > 0 }?.let { it / 1000 }
    val khz = format.sampleRate.takeIf { it > 0 }?.let { it / 1000f }
    return AudioFormatInfo(label, kbps, khz)
}

/** 封面顶部音质条：格式胶囊 + 码率/采样率，样式对齐 RetroMusicPlayer。 */
@Composable
fun AudioFormatInfoStrip(
    info: AudioFormatInfo,
    modifier: Modifier = Modifier,
) {
    // 常显：切歌瞬间 Media3 还没解析出 Format，如果这时隐藏整条，封面容器高度会
    // 变化导致整页上下跳动。缺失信息时用「未知」占位，保证高度恒定。
    val chipColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val textColor = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp)
    Row(
        modifier = modifier.height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = info.format ?: "未知",
            style = labelStyle,
            color = textColor,
            modifier = Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(chipColor)
                .padding(horizontal = 8.dp, vertical = 3.dp),
        )
        if (info.details.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Text(text = info.details, style = labelStyle, color = textColor)
        }
    }
}

fun resolveAudioQualitySpec(tracks: Tracks?, preferredLevel: SongLevel): AudioQualitySpec {
    val selectedFormat = selectedAudioFormat(tracks)

    if (selectedFormat != null) {
        val mime = selectedFormat.sampleMimeType.orEmpty().lowercase()
        val sampleRate = selectedFormat.sampleRate
        val bitrate = selectedFormat.bitrate
        val pcmEncoding = selectedFormat.pcmEncoding

        val isFlacOrWav = mime.contains("flac") || mime.contains("wav") || mime.contains("audio/x-flac")
        val isHiRes = isFlacOrWav && (sampleRate >= 48000 || pcmEncoding == C.ENCODING_PCM_24BIT || pcmEncoding == C.ENCODING_PCM_32BIT || bitrate > 1_000_000)

        if (isHiRes) {
            return AudioQualitySpec(
                label = if (preferredLevel == SongLevel.JYMASTER) "超清母带" else "Hi-Res",
                isHiRes = true,
                isLossless = true
            )
        }

        if (isFlacOrWav) {
            return AudioQualitySpec(
                label = "无损",
                isHiRes = false,
                isLossless = true
            )
        }

        val kbps = if (bitrate > 0) bitrate / 1000 else 0
        if (kbps >= 250 || preferredLevel == SongLevel.EXHIGH) {
            return AudioQualitySpec(
                label = "极高",
                isHiRes = false,
                isLossless = false
            )
        } else {
            return AudioQualitySpec(
                label = "标准",
                isHiRes = false,
                isLossless = false
            )
        }
    }

    // tracks 尚未解析出 format 时的兜底显示（基于当前选中的偏好档位）
    return when (preferredLevel) {
        SongLevel.STANDARD -> AudioQualitySpec("标准", isHiRes = false, isLossless = false)
        SongLevel.HIGHER -> AudioQualitySpec("较高", isHiRes = false, isLossless = false)
        SongLevel.EXHIGH -> AudioQualitySpec("极高", isHiRes = false, isLossless = false)
        SongLevel.LOSSLESS -> AudioQualitySpec("无损", isHiRes = false, isLossless = true)
        SongLevel.HIRES -> AudioQualitySpec("Hi-Res", isHiRes = true, isLossless = true)
        SongLevel.JYMASTER -> AudioQualitySpec("超清母带", isHiRes = true, isLossless = true)
        else -> AudioQualitySpec("标准", isHiRes = false, isLossless = false)
    }
}

@Composable
fun AudioQualityBadge(
    tracks: Tracks?,
    preferredLevel: SongLevel,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val spec = resolveAudioQualitySpec(tracks, preferredLevel)

    val (badgeBg, borderColor, textColor) = when {
        spec.isHiRes -> Triple(
            Color(0xFFE5A93C).copy(alpha = 0.15f),
            Color(0xFFE5A93C).copy(alpha = 0.45f),
            Color(0xFFE5A93C)
        )
        spec.isLossless -> Triple(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
            MaterialTheme.colorScheme.primary
        )
        else -> Triple(
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(badgeBg)
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = spec.label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp
            ),
            color = textColor
        )
    }
}
