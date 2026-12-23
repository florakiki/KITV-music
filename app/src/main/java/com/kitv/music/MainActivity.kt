package com.kitv.music

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import com.kitv.music.ui.RootScreen
import com.kitv.music.ui.mobile.MobileRootScreen
import com.kitv.music.ui.mobile.MobileTheme
import com.kitv.music.ui.theme.AppColors
import com.kitv.music.ui.theme.AppPalette
import com.kitv.music.data.store.MobileThemeStyle
import com.kitv.music.data.store.TvThemeStyle
import com.kitv.music.ui.theme.WalkmanTvTheme
import com.kitv.music.di.CrashDiagnostics

class MainActivity : ComponentActivity() {
    private var isMobileUi = false

    /**
     * 系统栏跟随主题（Yang 2026-12-22：顶栏白条没全屏）。
     * 手机/平板：沉浸式，状态栏和导航栏透明，页面底色/海报延伸到栏下，
     * 图标明暗按主题（夜视深底用浅图标，QQ绿浅色用深图标），切换主题立刻跟随。
     * 电视：栏底色与页面深棕一致。
     */
    private fun applySystemBars() {
        val night = AppColors.isDark
        // 窗口底色跟主题走（切换主题时一起换，透明系统栏透出的也是新底色）。
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(AppColors.BgDeep.toArgb()),
        )
        if (isMobileUi) {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
        } else {
            window.statusBarColor = AppColors.BgDeep.toArgb()
            window.navigationBarColor = AppColors.BgDeep.toArgb()
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !night
        controller.isAppearanceLightNavigationBars = !night
    }

    /** 启动入口 alias 跟主题：只启用当前主题那个，下次冷启动第一帧就是对应激光图。 */
    private fun syncSplashAlias() {
        val target = when (AppColors.palette) {
            AppPalette.AMBER_NIGHT -> ".MainActivityAmber"
            AppPalette.LIGHT_QQ -> ".MainActivityGreen"
            AppPalette.DEEP_BLUE -> ".MainActivityDeepBlue"
        }
        runCatching {
            listOf(".MainActivityDeepBlue", ".MainActivityAmber", ".MainActivityGreen").forEach { name ->
                packageManager.setComponentEnabledSetting(
                    android.content.ComponentName(packageName, packageName + name),
                    if (name == target) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    else android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    android.content.pm.PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

    override fun onStop() {
        // 退出/切后台存一次当前歌+位置+队列（Yang 2026-12-23 续播）。
        runCatching { App.container.saveSnapshotNow() }
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 内置诊断记录：抓未捕获的 Kotlin 层异常，连同页面/焦点/按键/播歌写进本机文件
        // （设置页“调试”里能看到）。只抓 Kotlin 层崩溃，原生 SIGSEGV 抓不住；
        // 记完仍按默认方式死掉，绝不吞掉崩溃。
        CrashDiagnostics.install(applicationContext)
        CrashDiagnostics.nowPlayingProvider = {
            runCatching {
                App.container.playbackController.state.value.currentTrack
                    ?.let { "${it.name} - ${it.singer}" }
            }.getOrNull()
        }
        // 手机 flavor（src/mobile/res/values/bools.xml）为 true → 触屏竖屏界面；
        // 电视版为 false → 原来的遥控界面。包名不同，两版可以共存。
        val isMobile = resources.getBoolean(R.bool.is_mobile)
        isMobileUi = isMobile
        // 配色首帧定版（Yang 2026-12-22 主题闪烁）：SettingsStore 构造时已同步
        // 读盘，这里直接拿存的主题定 palette + 窗口底色 + 系统栏，全在 setContent
        // 之前；下面 LaunchedEffect 拿到的第一份 settings 也是存的值，不会再先
        // 琥珀金/QQ绿一帧再跳。设置页切换时 LaunchedEffect 跟着换、立刻生效。
        val saved = App.container.settingsStore.settings.value
        AppColors.palette = if (isMobile) {
            when (saved.mobileTheme) {
                MobileThemeStyle.DEEP_BLUE -> AppPalette.DEEP_BLUE
                MobileThemeStyle.AMBER_NIGHT -> AppPalette.AMBER_NIGHT
                MobileThemeStyle.QQ_LIGHT -> AppPalette.LIGHT_QQ
            }
        } else {
            when (saved.tvTheme) {
                TvThemeStyle.DEEP_BLUE -> AppPalette.DEEP_BLUE
                TvThemeStyle.AMBER -> AppPalette.AMBER_NIGHT
            }
        }
        // 窗口底色也换成主题底色：启动图/首帧之间、手机透明系统栏透出的都是
        // 存的主题色，不闪浅色启动底。
        window.setBackgroundDrawable(
            android.graphics.drawable.ColorDrawable(AppColors.BgDeep.toArgb()),
        )
        applySystemBars()
        syncSplashAlias()
        setContent {
            run {
                val settings by App.container.settingsStore.settings.collectAsState()
                LaunchedEffect(settings.mobileTheme, settings.tvTheme) {
                    AppColors.palette = if (isMobile) {
                        when (settings.mobileTheme) {
                            MobileThemeStyle.DEEP_BLUE -> AppPalette.DEEP_BLUE
                            MobileThemeStyle.AMBER_NIGHT -> AppPalette.AMBER_NIGHT
                            MobileThemeStyle.QQ_LIGHT -> AppPalette.LIGHT_QQ
                        }
                    } else {
                        when (settings.tvTheme) {
                            TvThemeStyle.DEEP_BLUE -> AppPalette.DEEP_BLUE
                            TvThemeStyle.AMBER -> AppPalette.AMBER_NIGHT
                        }
                    }
                    applySystemBars()
                    syncSplashAlias()
                }
            }
            // Keep the screen awake while audio/video is playing.
            val playing = App.container.playbackController.state.collectAsState().value.isPlaying
            LaunchedEffect(playing) {
                if (playing) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            // 第二十四轮：等首帧画完再连 :playback 播放进程——冷启动时两个进程同时抢
            // 电视弱 CPU 会拖慢首帧。播歌前 ensureConnected() 也会主动发起连接，
            // 所以晚几百毫秒连不影响播放。
            // 第二十六轮：量首帧耗时（App.onCreate → 第一帧画出来），写进诊断记录
            // 供 Yang 在设置页“查看诊断记录”里看秒数。withFrameNanos 的帧时间是
            // uptime 纳秒，和 App.onCreateStartMs（uptime 毫秒）同源可减。
            // 只记一次（首帧）；超过 60 秒就是热启动（Application 早建好了），
            // 数字没意义，不记。写盘放 IO 线程，不占主线程。
            LaunchedEffect(Unit) {
                withFrameNanos { frameTimeNanos ->
                    val startMs = App.onCreateStartMs
                    if (startMs > 0L) {
                        val elapsedMs = frameTimeNanos / 1_000_000 - startMs
                        if (elapsedMs in 0..60_000L) {
                            launch(Dispatchers.IO) {
                                runCatching { CrashDiagnostics.recordFirstFrame(applicationContext, elapsedMs) }
                            }
                        }
                    }
                }
                App.container.playbackController.startConnection()
            }
            Box(Modifier.fillMaxSize().background(AppColors.BgDeep)) {
                if (isMobile) {
                    MobileTheme {
                        MobileRootScreen(modifier = Modifier.fillMaxSize().background(AppColors.BgDeep))
                    }
                } else {
                    WalkmanTvTheme {
                        RootScreen(modifier = Modifier.fillMaxSize().background(AppColors.BgDeep))
                    }
                }
                // 激光线条启动图（Yang 2026-12-22 定版，手机竖屏同款）：第一帧就按
                // 存的主题显示对应图（palette 上面已同步定版，不闪白不闪旧色），
                // 停约 1.1 秒淡出进首页。电视横图/手机竖图同名资源 flavor 覆盖。
                var showSplash by remember { mutableStateOf(true) }
                LaunchedEffect(Unit) { delay(1100); showSplash = false }
                if (showSplash) {
                    Image(
                        painter = painterResource(
                            when (AppColors.palette) {
                                AppPalette.DEEP_BLUE -> R.drawable.splash_laser_deepblue
                                AppPalette.AMBER_NIGHT -> R.drawable.splash_laser_amber
                                AppPalette.LIGHT_QQ -> R.drawable.splash_laser_green
                            },
                        ),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }

    /**
     * Forward the remote's "Menu / Options / 三条横线" button into the Compose tree via
     * [App.container.events]. Needed because the AndroidView-hosted [androidx.media3.ui.PlayerView]
     * in MV mode owns focus and Compose's onPreviewKeyEvent never sees the event.
     *
     * Several keycodes are accepted because OEM remotes are inconsistent — Sony BRAVIA Z9K maps
     * its three-line button to KEYCODE_MENU, but other vendors send KEYCODE_TV_CONTENTS_MENU
     * or KEYCODE_BUTTON_MODE for the same physical key.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // 诊断记录：记最近按的键（只记按下那一下，长按重复不记，免得同一个键刷屏）。
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            CrashDiagnostics.noteKey(KeyEvent.keyCodeToString(event.keyCode))
        }
        if (App.container.events.keyInterceptor?.invoke(event) == true) return true
        return try {
            super.dispatchKeyEvent(event)
        } catch (e: IllegalStateException) {
            // 1.0.1 兜底：Compose 1.6.8 的焦点搜索（TwoDimensionalFocusSearch.activeNode）
            // 在焦点节点已脱离组合时抛 "Searching for active node in inactive hierarchy"，
            // 按方向键移焦点就闪退。只认这一条：把这次按键吃掉、记一条诊断，App 不闪退；
            // 其他 IllegalStateException 原样抛出去，不吞。
            if (e.message?.contains("inactive hierarchy") == true) {
                android.util.Log.w(
                    "FocusGuard",
                    "swallowed focus-search crash on ${KeyEvent.keyCodeToString(event.keyCode)}",
                    e,
                )
                runCatching {
                    CrashDiagnostics.recordFocusGuard(
                        applicationContext,
                        "按键 ${KeyEvent.keyCodeToString(event.keyCode)} 移焦点时节点已脱离，已拦住未闪退",
                    )
                }
                true
            } else throw e
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_TV_CONTENTS_MENU,
            KeyEvent.KEYCODE_BUTTON_MODE,
            KeyEvent.KEYCODE_GUIDE -> {
                App.container.events.postMenuKey()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
