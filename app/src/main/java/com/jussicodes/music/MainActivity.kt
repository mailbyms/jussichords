package com.jussicodes.music

import android.os.Build
import android.os.Bundle
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import androidx.media3.common.util.UnstableApi
import com.jussicodes.music.constants.uiScaleKey
import com.jussicodes.music.constants.fontScaleKey
import com.jussicodes.music.data.MsgSessionCache
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.activity.result.contract.ActivityResultContracts
import com.jussicodes.music.extensions.init
import com.jussicodes.music.playback.PlayerController
import com.jussicodes.music.playback.PlayerState
import com.jussicodes.music.playback.state
import com.jussicodes.music.ui.components.LandscapeStatusBarImmersive
import com.jussicodes.music.ui.screen.MainScreen
import com.jussicodes.music.ui.theme.JetMeloTheme
import com.jussicodes.music.ui.theme.LocalAppDarkTheme
import com.jussicodes.music.utils.rememberPreference
import com.jussicodes.music.widget.WidgetUpdater
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

@UnstableApi
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private lateinit var playerController: PlayerController
    private var playerState by mutableStateOf<PlayerState?>(null)
    private var homeFullyDrawnReported = false
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        playerController = PlayerController
        consumeWidgetIntent(intent)
        // 在安装内容前登记绘制监听，避免错过首页首次绘制。
        val firstDraw = lifecycleScope.async(start = CoroutineStart.UNDISPATCHED) {
            awaitFirstDraw()
        }
        lifecycleScope.launch {
            // 正常首帧后立即请求；绘制异常时最多等待 5 秒，且只在前台请求。
            withTimeoutOrNull(5000) { firstDraw.await() }
            lifecycle.withResumed { requestNotificationPermission() }
        }
        setContent {
            var uiScale by rememberPreference(uiScaleKey, com.jussicodes.music.ui.components.ScaledDialogDensity.scale)
            var liveUiScale by remember { mutableFloatStateOf(com.jussicodes.music.ui.components.ScaledDialogDensity.scale) }
            var fontScale by rememberPreference(fontScaleKey, com.jussicodes.music.ui.components.ScaledDialogDensity.fontScale)
            var liveFontScale by remember { mutableFloatStateOf(com.jussicodes.music.ui.components.ScaledDialogDensity.fontScale) }

            LaunchedEffect(uiScale, fontScale) {
                liveUiScale = uiScale
                liveFontScale = fontScale
                // 同步给进程级 holder：弹窗是独立窗口，不继承这里的缩放 Density，
                // 靠 ScaledDialogContent 读这个值跨窗口复刻缩放。
                com.jussicodes.music.ui.components.ScaledDialogDensity.scale = uiScale
                com.jussicodes.music.ui.components.ScaledDialogDensity.fontScale = fontScale
            }

            LaunchedEffect(Unit) {
                firstDraw.await()
                // 首帧已绘制完成，立即连接播放服务，不再额外等 1 秒（小播放器要尽早出现）。
                playerController.init(applicationContext)

                // 私信会话预热；退到后台取消，回到前台时允许重试。
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    MsgSessionCache.ensureLoaded(this)?.join()
                }
            }

            playerController.controller?.run {
                if (playerState?.player !== this) {
                    playerState?.dispose()
                    init(applicationContext)
                    playerState = state(applicationContext)
                }
            }
            val baseDensity = LocalDensity.current
            val scaledDensity = remember(baseDensity, liveUiScale, liveFontScale) {
                val scale = liveUiScale.coerceIn(0.7f, 1.1f)
                val fScale = liveFontScale.coerceIn(0.8f, 1.3f)
                Density(
                    density = baseDensity.density * scale,
                    fontScale = baseDensity.fontScale * scale * fScale
                )
            }
            CompositionLocalProvider(LocalDensity provides scaledDensity) {
                JetMeloTheme(artwork = playerState?.mediaMetadata?.artworkUri) {
                    val darkTheme = LocalAppDarkTheme.current
                    SideEffect {
                        val controller = WindowCompat.getInsetsController(window, window.decorView)
                        controller.isAppearanceLightStatusBars = !darkTheme
                        controller.isAppearanceLightNavigationBars = !darkTheme
                    }
                    CompositionLocalProvider(
                        LocalPlayerController provides playerController,
                        LocalPlayerState provides playerState,
                        LocalUiScaleController provides UiScaleController(
                            scale = liveUiScale,
                            setScale = {
                                val scale = it.coerceIn(0.7f, 1.1f)
                                liveUiScale = scale
                                uiScale = scale
                                // 同步进程级 holder（可观察 state）：主窗口拖动「界面缩放」
                                // 滑块时，已打开的弹窗窗口（独立 composition）读到的
                                // ScaledDialogDensity.scale 实时变化，弹窗内 dp/sp 即时
                                // 跟随缩放，无需关弹窗重开。
                                com.jussicodes.music.ui.components.ScaledDialogDensity.scale = scale
                            },
                            fontScale = liveFontScale,
                            setFontScale = {
                                val fScale = it.coerceIn(0.8f, 1.3f)
                                liveFontScale = fScale
                                fontScale = fScale
                                com.jussicodes.music.ui.components.ScaledDialogDensity.fontScale = fScale
                            }
                        )
                    ) {
                        // 横屏沉浸式：横屏一律隐藏状态栏（全局），竖屏恢复。
                        // 放在 composition 顶层，任何页面转到横屏都生效。
                        LandscapeStatusBarImmersive()
                        MainScreen()
                }
                }
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    /** 首页状态已进入组合后，再等待一次实际绘制才报告完全显示。 */
    fun reportHomeFullyDrawn() {
        if (homeFullyDrawnReported) return
        homeFullyDrawnReported = true
        lifecycleScope.launch(start = CoroutineStart.UNDISPATCHED) {
            window.decorView.invalidate()
            awaitFirstDraw()
            reportFullyDrawn()
        }
    }

    override fun onDestroy() {
        playerState?.dispose()
        playerState = null
        super.onDestroy()
    }

    private suspend fun awaitFirstDraw() = suspendCancellableCoroutine<Unit> { continuation ->
        val view = window.decorView
        var posted = false
        val listener = object : ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                if (posted) return
                posted = true
                // onDraw 中不能移除监听，投递到本次绘制遍历完成之后处理。
                view.post {
                    if (view.viewTreeObserver.isAlive) {
                        view.viewTreeObserver.removeOnDrawListener(this)
                    }
                    if (continuation.isActive) continuation.resume(Unit)
                }
            }
        }
        view.viewTreeObserver.addOnDrawListener(listener)
        continuation.invokeOnCancellation {
            view.post {
                if (view.viewTreeObserver.isAlive) {
                    view.viewTreeObserver.removeOnDrawListener(listener)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 回到前台时校准组件的登录 / 红心标记：登录状态可能在 App 内刚刚变化，
        // 没有播放事件也要跟上（内部会比对，未变化就不重绘）。
        lifecycleScope.launch { WidgetUpdater.syncFavoriteFlags(this@MainActivity) }
        // 兜底再对齐一次播放态：进程被系统回收过、或服务刚恢复时，组件可能还停在旧快照。
        // onResume 可能先于 Compose 里 playerState 的赋值：player 为 null 时 refresh
        // 会静默返回，冷启动回前台的这次对齐就失效了——等一拍再取一次。
        lifecycleScope.launch {
            val player = playerState?.player ?: run { delay(300); playerState?.player }
            WidgetUpdater.refresh(this@MainActivity, player)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeWidgetIntent(intent)
    }

    /** 桌面组件点封面/文字时带 OPEN_PLAYER 进来：请求把迷你播放条展开成全屏播放页。 */
    private fun consumeWidgetIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) {
            intent.removeExtra(EXTRA_OPEN_PLAYER)
            com.jussicodes.music.utils.PlayerExpandBus.expand()
        }
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "com.jussicodes.music.extra.OPEN_PLAYER"
    }
}

val LocalPlayerController = staticCompositionLocalOf<PlayerController> {
    error("No PlayerController provided")
}

val LocalPlayerState = staticCompositionLocalOf<PlayerState?> {
    error("No PlayerState provided")
}

data class UiScaleController(
    val scale: Float,
    val setScale: (Float) -> Unit,
    val fontScale: Float = 0.9f,
    val setFontScale: (Float) -> Unit = {},
)

val LocalUiScaleController = staticCompositionLocalOf<UiScaleController> {
    UiScaleController(
        scale = 1f,
        setScale = {},
        fontScale = 0.9f,
        setFontScale = {},
    )
}
