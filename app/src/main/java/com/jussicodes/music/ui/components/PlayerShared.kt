package com.jussicodes.music.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player as Media3Player
import com.jussicodes.music.animation.MotionSpring
import com.jussicodes.music.ui.icons.PauseFill
import com.jussicodes.music.ui.icons.Repeat
import com.jussicodes.music.ui.icons.RepeatOne
import com.jussicodes.music.ui.icons.Shuffle
import com.jussicodes.music.ui.icons.SkipNextFill
import com.jussicodes.music.ui.icons.SkipPreviousFill
import com.jussicodes.music.ui.theme.LocalAppDarkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** RetroMusicPlayer 深色主题的主色（darkColorPrimary / darkColorSurface）。 */
private val RetroDarkControlIcon = Color(0xFF202124)

/**
 * 播放控制三键（上一首 / 播放暂停 / 下一首）。
 *
 * 竖屏播放器、横屏播放器、私人 FM 三处共用这一份实现 —— 按钮样式
 * （FilledTonal 侧键 + Filled 主键）与点击反馈完全一致，避免同一功能
 * 在不同页面长得不一样。
 */
@Composable
fun PlayerControlButtons(
    isPlaying: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier,
    playButtonSize: Dp = 56.dp,
    sideButtonSize: Dp = 48.dp,
    spacing: Dp = 20.dp,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(spacing),
    // RetroMusicPlayer 五键布局：循环在上一首左侧、随机在下一首右侧。
    // 回调为 null 时不渲染该键，横屏播放器/私人 FM 沿用原来的三键。
    repeatMode: Int = Media3Player.REPEAT_MODE_OFF,
    shuffleModeEnabled: Boolean = false,
    onToggleRepeat: (() -> Unit)? = null,
    onToggleShuffle: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    // 深色模式采用 RetroMusicPlayer 模糊播放页的控件配色：
    // 播放键白底深图标，上一首/下一首无实底、白图标。
    val retroDark = LocalAppDarkTheme.current
    val sideColors = IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = if (retroDark) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (retroDark) Color.White else MaterialTheme.colorScheme.onSecondaryContainer,
    )
    val playColors = IconButtonDefaults.filledIconButtonColors(
        containerColor = if (retroDark) Color.White else MaterialTheme.colorScheme.primary,
        contentColor = if (retroDark) RetroDarkControlIcon else MaterialTheme.colorScheme.onPrimary,
    )
    // 循环/随机键：开启用亮色（Retro 白 / 浅色主题 primary），关闭用灰。
    val modeActiveColor = if (retroDark) Color.White else MaterialTheme.colorScheme.primary
    val modeInactiveColor = if (retroDark) {
        Color(0xFF9E9E9E) // Retro md_grey_500
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = horizontalArrangement,
    ) {
        if (onToggleRepeat != null) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleRepeat()
                },
                modifier = Modifier.size(sideButtonSize),
            ) {
                Icon(
                    imageVector = if (repeatMode == Media3Player.REPEAT_MODE_ONE) RepeatOne else Repeat,
                    contentDescription = "循环播放",
                    tint = if (repeatMode == Media3Player.REPEAT_MODE_OFF) modeInactiveColor else modeActiveColor,
                )
            }
        }
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onPrevious()
            },
            modifier = Modifier.size(sideButtonSize),
            colors = sideColors,
        ) {
            Icon(SkipPreviousFill, contentDescription = null)
        }
        FilledIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onTogglePlay()
            },
            modifier = Modifier.size(playButtonSize),
            colors = playColors,
        ) {
            Icon(
                imageVector = if (isPlaying) PauseFill else Icons.Filled.PlayArrow,
                contentDescription = null,
                // Retro FAB 的图标固定 24dp，不随容器缩放。
                modifier = Modifier.size(24.dp)
            )
        }
        FilledTonalIconButton(
            onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onNext()
            },
            modifier = Modifier.size(sideButtonSize),
            colors = sideColors,
        ) {
            Icon(SkipNextFill, contentDescription = null)
        }
        if (onToggleShuffle != null) {
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleShuffle()
                },
                modifier = Modifier.size(sideButtonSize),
            ) {
                Icon(
                    imageVector = Shuffle,
                    contentDescription = "随机播放",
                    tint = if (shuffleModeEnabled) modeActiveColor else modeInactiveColor,
                )
            }
        }
    }
}

/**
 * 统一的细进度条：3dp 细轨道 + 竖条小滑块。
 *
 * 竖屏播放器 / 横屏播放器 / 私人 FM 共用，保证三处视觉一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerProgressSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    isLoading: Boolean = false,
) {
    // RetroMusicPlayer 深色播放页的未播放轨道是约 10% 白的半透明色，
    // 保持半透明才能叠在模糊封面背景上不显脏。
    val retroDarkTrack = LocalAppDarkTheme.current
    // 自定义 track 需要显式传同一份 colors，否则 SliderDefaults.Track 会用默认色，
    // 传给 Slider 的 colors 对轨道无效。
    val sliderColors = SliderDefaults.colors(
        activeTrackColor = MaterialTheme.colorScheme.primary,
        inactiveTrackColor = if (retroDarkTrack) {
            Color.White.copy(alpha = 0.10f)
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
        },
        thumbColor = MaterialTheme.colorScheme.primary,
    )
    Box(modifier = modifier.height(28.dp), contentAlignment = Alignment.Center) {
        Slider(
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            colors = sliderColors,
            track = { sliderState ->
                SliderDefaults.Track(
                    sliderState = sliderState,
                    colors = sliderColors,
                    modifier = Modifier.height(3.dp),
                    thumbTrackGapSize = 0.dp,
                    drawStopIndicator = null,
                )
            },
            thumb = {
                Box(
                    modifier = Modifier
                        .size(width = 4.dp, height = 16.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp),
        )
        if (isLoading) {
            // 缓冲中不再把整条滑块换成跑条：seek 之后必然 BUFFERING，那一瞬间滑块
            // 消失会让人以为「卡住了、跳不过去」，也没法继续拖动微调。这里保留轨道
            // 和拖动能力，只叠一条半透明细指示表示正在加载。
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(RoundedCornerShape(1.dp)),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                trackColor = Color.Transparent,
            )
        }
    }
}

/** 播放模式（循环 + 随机合并成一个按钮）的状态。 */
enum class PlaybackModeState {
    /** 顺序播放 */
    SEQUENTIAL,

    /** 列表循环 */
    REPEAT_ALL,

    /** 单曲循环 */
    REPEAT_ONE,

    /** 随机播放 */
    SHUFFLE,
}

/** 由播放器的真实状态推导当前播放模式。 */
fun currentPlaybackMode(shuffleOn: Boolean, repeatMode: Int): PlaybackModeState = when {
    shuffleOn -> PlaybackModeState.SHUFFLE
    repeatMode == 2 -> PlaybackModeState.REPEAT_ALL
    repeatMode == 1 -> PlaybackModeState.REPEAT_ONE
    else -> PlaybackModeState.SEQUENTIAL
}

/** 播放模式按钮的循环顺序：顺序 → 列表循环 → 单曲循环 → 随机 → 顺序。 */
fun nextPlaybackMode(state: PlaybackModeState): PlaybackModeState = when (state) {
    PlaybackModeState.SEQUENTIAL -> PlaybackModeState.REPEAT_ALL
    PlaybackModeState.REPEAT_ALL -> PlaybackModeState.REPEAT_ONE
    PlaybackModeState.REPEAT_ONE -> PlaybackModeState.SHUFFLE
    PlaybackModeState.SHUFFLE -> PlaybackModeState.SEQUENTIAL
}

/** 播放模式对应的图标。 */
fun playbackModeIcon(state: PlaybackModeState): ImageVector = when (state) {
    PlaybackModeState.SEQUENTIAL -> Repeat
    PlaybackModeState.REPEAT_ALL -> Repeat
    PlaybackModeState.REPEAT_ONE -> RepeatOne
    PlaybackModeState.SHUFFLE -> Shuffle
}

/**
 * 播放模式按钮：把「循环模式切换」和「随机开关」合并成一个按钮，
 * 点击在 顺序 / 列表循环 / 单曲循环 / 随机 之间依次切换。
 */
@Composable
fun PlaybackModeButton(
    state: PlaybackModeState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    touchSize: Dp = 40.dp,
) {
    val primary = MaterialTheme.colorScheme.primary
    val dim = MaterialTheme.colorScheme.onSurfaceVariant
    val (icon, tint) = when (state) {
        PlaybackModeState.SEQUENTIAL -> Repeat to dim
        PlaybackModeState.REPEAT_ALL -> Repeat to primary
        PlaybackModeState.REPEAT_ONE -> RepeatOne to primary
        PlaybackModeState.SHUFFLE -> Shuffle to primary
    }
    Box(
        modifier = modifier
            .size(touchSize)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size)
        )
    }
}

/**
 * 封面手势状态：横向拖动切歌、纵向拖动下拉收起。
 *
 * 从竖屏播放器抽出来的公共实现，横屏播放器直接复用（横屏不接点击进歌词页，
 * 由调用方决定要不要挂 onTap）。
 */
@Stable
class PlayerCoverGestures internal constructor(
    private val scope: CoroutineScope,
    private val haptics: HapticFeedback,
    private val swipeThresholdPx: Float,
    private val coverDragLimitPx: Float,
    private val swipeEdgeHapticPx: Float,
    private val dismissThresholdPx: Float,
    private val coverDismissLimitPx: Float,
    private val dragDirectionSlopPx: Float,
) {
    /** 切下一首的回调（每次重组更新，避免手势状态被重建）。 */
    internal var onSwipeNext: () -> Unit = {}
    internal var onSwipePrevious: () -> Unit = {}
    internal var onDismiss: () -> Unit = {}
    /** 横向拖动位移（封面自身平移 + 轻微旋转）。 */
    var offsetX by mutableFloatStateOf(0f)

    /** 纵向拖动位移（整体下拉）。 */
    var offsetY by mutableFloatStateOf(0f)

    private var swipeThresholdHapticFired = false
    private var swipeCancelHapticFired = false
    private var offsetXJob: Job? = null
    private var offsetYJob: Job? = null

    /** 拖动进度（0..1），用于做缩放等视觉反馈。 */
    val dragProgress: Float
        get() = maxOf(
            abs(offsetX) / swipeThresholdPx,
            offsetY / dismissThresholdPx
        ).coerceIn(0f, 1f)

    private fun animateOffsetXTo(target: Float) {
        offsetXJob?.cancel()
        offsetXJob = scope.launch {
            animate(
                initialValue = offsetX,
                targetValue = target,
                animationSpec = MotionSpring.artworkHorizontal
            ) { value, _ -> offsetX = value }
        }
    }

    private fun animateOffsetYTo(target: Float) {
        offsetYJob?.cancel()
        offsetYJob = scope.launch {
            animate(
                initialValue = offsetY,
                targetValue = target,
                animationSpec = MotionSpring.artworkDismiss
            ) { value, _ -> offsetY = value }
        }
    }

    /** 横向拖动手势：左右滑动切歌。 */
    fun coverSwipeGestures(): Modifier = Modifier
        .pointerInput(Unit) {
            detectHorizontalDragGestures(
                onDragStart = {
                    offsetXJob?.cancel()
                    swipeThresholdHapticFired = false
                    swipeCancelHapticFired = false
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    offsetX = (offsetX + dragAmount).coerceIn(-coverDragLimitPx, coverDragLimitPx)
                    if (abs(offsetX) >= swipeEdgeHapticPx && !swipeThresholdHapticFired) {
                        swipeThresholdHapticFired = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                },
                onDragEnd = {
                    val switched = when {
                        offsetX <= -swipeThresholdPx -> {
                            onSwipeNext(); true
                        }
                        offsetX >= swipeThresholdPx -> {
                            onSwipePrevious(); true
                        }
                        else -> false
                    }
                    if (switched) {
                        swipeThresholdHapticFired = false
                        swipeCancelHapticFired = false
                    } else if (swipeThresholdHapticFired && !swipeCancelHapticFired) {
                        swipeCancelHapticFired = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    animateOffsetXTo(0f)
                },
                onDragCancel = {
                    swipeThresholdHapticFired = false
                    swipeCancelHapticFired = false
                    animateOffsetXTo(0f)
                }
            )
        }

    /** 纵向拖动手势：下拉收起播放器。 */
    fun coverDismissGestures(enabled: Boolean): Modifier = Modifier
        .pointerInput(enabled, dismissThresholdPx) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                offsetYJob?.cancel()

                var totalDragX = 0f
                var totalDragY = 0f
                var isVerticalDrag: Boolean? = null
                var isDismissed = false

                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break

                    val positionChange = change.positionChange()
                    totalDragX += positionChange.x
                    totalDragY += positionChange.y

                    if (isVerticalDrag == null &&
                        (abs(totalDragX) > dragDirectionSlopPx || abs(totalDragY) > dragDirectionSlopPx)
                    ) {
                        isVerticalDrag = abs(totalDragY) > abs(totalDragX)
                    }

                    if (isVerticalDrag == false) break

                    if (isVerticalDrag == true) {
                        offsetY = (offsetY + positionChange.y).coerceIn(0f, coverDismissLimitPx)
                        if (offsetY > 0f) change.consume()
                    }
                }

                if (isVerticalDrag == true) {
                    if (offsetY >= dismissThresholdPx) {
                        offsetY = 0f
                        isDismissed = true
                        onDismiss()
                    } else {
                        animateOffsetYTo(0f)
                    }
                }

                if (!isDismissed && isVerticalDrag != true && offsetY > 0f) {
                    animateOffsetYTo(0f)
                }
            }
        }

    /** 封面自身的变换：横向平移 + 旋转 + 缩放。 */
    fun coverGraphics(): Modifier = Modifier.graphicsLayer {
        translationX = offsetX
        rotationZ = (offsetX / swipeThresholdPx).coerceIn(-1f, 1f) * 6f
        val scale = 1f - dragProgress * 0.04f
        scaleX = scale
        scaleY = scale
    }

    /** 整体下拉时的位移 + 轻微缩放（挂在左栏容器上）。 */
    fun dismissGraphics(): Modifier = Modifier.graphicsLayer {
        translationY = offsetY
        val scale = 1f - (offsetY / dismissThresholdPx).coerceIn(0f, 1f) * 0.02f
        scaleX = scale
        scaleY = scale
    }
}

/** 创建封面手势状态。阈值与竖屏播放器保持一致。 */
@Composable
fun rememberPlayerCoverGestures(
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
    onDismiss: () -> Unit,
): PlayerCoverGestures {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val gestures = remember {
        val swipeThresholdPx = with(density) { 72.dp.toPx() }
        val dismissThresholdPx = with(density) { 96.dp.toPx() }
        PlayerCoverGestures(
            scope = scope,
            haptics = haptics,
            swipeThresholdPx = swipeThresholdPx,
            coverDragLimitPx = swipeThresholdPx * 1.6f,
            swipeEdgeHapticPx = swipeThresholdPx * 0.7f,
            dismissThresholdPx = dismissThresholdPx,
            coverDismissLimitPx = dismissThresholdPx * 1.1f,
            dragDirectionSlopPx = with(density) { 3.dp.toPx() },
        )
    }
    // 回调每次重组刷新，但手势状态对象本身保持稳定（否则拖动中会被重建）。
    gestures.onSwipeNext = onSwipeNext
    gestures.onSwipePrevious = onSwipePrevious
    gestures.onDismiss = onDismiss
    return gestures
}
