package com.kitv.music.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.kitv.music.data.model.Track
import com.kitv.music.playback.LyricParser
import com.kitv.music.playback.RepeatMode
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.components.Artwork
import com.kitv.music.ui.components.TvFocusable
import com.kitv.music.ui.components.TvPill
import com.kitv.music.ui.theme.AppColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2

// 1.0.15：播放页改深色（按 player-live.jpg）。AppColors 是浅色主题，只给播放页另设
// 一套深色字色，别的界面不动。歌词当前行用亮绿（BrandPrimary），深底上才看得清。
private val PlayerBg = Color(0xFF101210)
private val PlayerText = Color(0xFFF2F5F2)
private val PlayerTextSecondary = Color(0xFFB9C0BB)
private val PlayerTextMuted = Color(0xFF8F978F)
private val PlayerLyricActive = AppColors.BrandPrimary
private val PlayerTrack = Color.White.copy(alpha = 0.22f)

@Composable
fun PlayerScreen(onClose: () -> Unit, modifier: Modifier = Modifier) {
  val controller = appContainer.playbackController
  val state by controller.state.collectAsState()
  val lyrics by controller.lyrics.collectAsState()
  // 远程播放器（:playback 进程里）：连上才有，死了/重建时是 null，PlayerView 跟着换。
  val remotePlayer by controller.playerFlow.collectAsState()
  val love by appContainer.libraryStore.love.collectAsState()
  val settings by appContainer.settingsStore.settings.collectAsState()
  val lyricSize = settings.lyricSize
  val scope = rememberCoroutineScope()
  val context = androidx.compose.ui.platform.LocalContext.current
  var showMvQueue by remember { mutableStateOf(false) }
  val playFocus = remember { FocusRequester() }
  val progressFocus = remember { FocusRequester() }

  val track = state.currentTrack

  var showEqDialog by remember { mutableStateOf(false) }
  var showPicker by remember { mutableStateOf(false) }

  // 核心自适应算法：获取屏幕物理总高度（DP），彻底摆脱内部组件相互挤压的局限
  val configuration = androidx.compose.ui.platform.LocalConfiguration.current
  val screenHeight = configuration.screenHeightDp.dp
  // 右侧大封面边长锚定为全屏高度的 67%（大屏自动等比放大，且视觉效果极为饱满）。
  val coverSize = screenHeight * 0.67f

  val wantsFocus = !state.isMv && !showMvQueue && !showEqDialog && !showPicker
  LaunchedEffect(wantsFocus) {
    if (wantsFocus) tryRequestFocus(playFocus)
  }

  // 播放控件自动隐藏：空闲 5 秒隐藏进度条 + 控制栏。隐藏后 Compose 内没有焦点，按键只会落到
  // Activity，所以在 Activity.dispatchKeyEvent 层拦截：方向键 / 确认键只负责唤出控件（吞掉该次
  // 按键，避免确认键误触暂停）；返回、菜单、媒体键照常放行。
  var controlsVisible by remember { mutableStateOf(true) }
  // 手动隐藏（遥控器在控制栏上按一下方向键下）：和 5 秒自动隐藏分开记，免得自动隐藏逻辑一启动
  // 就把手动隐藏顶掉（autoHide 关着时旧逻辑会无条件把 controlsVisible 顶回 true）。
  var manualHidden by remember { mutableStateOf(false) }
  var idleTick by remember { mutableStateOf(0) }
  val autoHideActive = settings.autoHidePlayerControls && wantsFocus
  LaunchedEffect(autoHideActive, controlsVisible, idleTick) {
    if (!autoHideActive) {
      if (!manualHidden) controlsVisible = true
      return@LaunchedEffect
    }
    if (controlsVisible) {
      delay(AUTO_HIDE_MS)
      controlsVisible = false
    }
  }
  androidx.compose.runtime.DisposableEffect(autoHideActive || manualHidden) {
    val events = appContainer.events
    // 唤出控件那一次按键的后续（长按重复 + 抬起）也吞掉，否则抬起时焦点已在播放键上会触发暂停。
    var wakeKey: Int? = null
    val interceptor: (android.view.KeyEvent) -> Boolean = interceptor@{ e ->
      idleTick++
      if (e.keyCode == wakeKey) {
        if (e.action == android.view.KeyEvent.ACTION_UP) wakeKey = null
        return@interceptor true
      }
      if (controlsVisible || e.keyCode !in WAKE_KEYS) return@interceptor false
      if (e.action == android.view.KeyEvent.ACTION_DOWN) {
        wakeKey = e.keyCode
        controlsVisible = true
        manualHidden = false
        scope.launch { tryRequestFocus(playFocus) }
      }
      true
    }
    // 手动隐藏后也要装拦截器，否则方向键/确认键唤不回来（旧逻辑只在自动隐藏开着时装）。
    if (autoHideActive || manualHidden) events.keyInterceptor = interceptor
    onDispose { if (events.keyInterceptor === interceptor) events.keyInterceptor = null }
  }

  BackHandler(enabled = true) {
    when {
      showMvQueue -> showMvQueue = false
      state.isMv -> controller.exitMv()
      else -> onClose()
    }
  }

  LaunchedEffect(Unit) {
    appContainer.events.menuKey.collect { showMvQueue = !showMvQueue }
  }

  if (state.isMv) {
    Box(modifier = modifier.fillMaxSize().background(AppColors.BgDeep)) {
      AndroidView(
        factory = { ctx -> PlayerView(ctx).apply { useController = true } },
        update = { view -> view.player = remotePlayer },
        modifier = Modifier.fillMaxSize(),
      )
      MvQueueDrawer(
        visible = showMvQueue,
        queue = state.queue,
        currentIndex = state.index,
        onSelect = { idx ->
          showMvQueue = false
          controller.playAt(idx)
        },
        modifier = Modifier.align(Alignment.CenterEnd),
      )
    }
    return
  }

  Box(modifier = modifier.fillMaxSize().background(PlayerBg)) {
    CoverBackdrop(picURL = track?.picURL)

    if (track == null) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("暂无播放", color = PlayerTextSecondary)
      }
      return@Box
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp)) {
      // 主展示内容区 Row
      Row(modifier = Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
        // 左侧歌词自适应收缩区：吃掉除去右侧唱片尺寸后剩下的全部横向空间
        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
          Text(
            track.name,
            color = PlayerText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            track.singer,
            color = PlayerTextSecondary,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          // 播放状态行（1.0.15，Yang 2026-11-30 更正）：整行都不显示——黄色的换线
          // 信息（正在获取播放地址… / 正在换源…）和红色的播失败错误都不画出来，看着烦。
          // state.error / state.warning 还在 state 里留着（诊断 / 别的界面还用），
          // 播失败的兜底还在 PlaybackController 里（换源 / 跳下一首照常跑），只是
          // 播放页歌名下面这行字整个不渲染。

          Spacer(Modifier.height(18.dp))
          LyricPane(
            lyrics,
            state.positionMs,
            lyricSize = lyricSize,
            showTranslation = settings.showLyricTranslation,
            modifier = Modifier.fillMaxWidth().weight(1f),
          )
        }

        Spacer(Modifier.width(36.dp))

        // 右侧黑胶唱片机（1.0.16 按烟熏黑设计图重做：底座带厚度 + 启停键/电源旋钮，唱针加粗加实）。
        // 封面贴中间当标签、固定不动；只转纹路那圈，转得慢而稳（一圈 45 秒），播时转、暂停停住。
        // 位置大小不变（coverSize）。
        Box(
          modifier = Modifier.size(coverSize),
          contentAlignment = Alignment.Center,
        ) {
          Turntable(
            picURL = track.picURL,
            isPlaying = state.isPlaying,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }

      Spacer(Modifier.height(10.dp))
      val audioLevel by controller.audioLevel.collectAsState()
      com.kitv.music.ui.components.Waveform(
        isPlaying = state.isPlaying,
        level = audioLevel,
        modifier = Modifier.fillMaxWidth().height(40.dp),
      )
      AnimatedVisibility(visible = controlsVisible) {
        Column {
          Spacer(Modifier.height(6.dp))
          ProgressBar(
            state.positionMs,
            state.durationMs,
            onSeek = { controller.seekTo(it) },
            focusRequester = progressFocus,
            downFocusRequester = playFocus,
          )
          Spacer(Modifier.height(14.dp))
          val audioSpec by controller.audioSpec.collectAsState()
          TransportBar(
            state = state,
            love = love,
            audioSpec = audioSpec,
            onTogglePlay = { controller.togglePlay() },
            onPrev = { controller.prev() },
            onNext = { controller.next() },
            onCycleRepeat = {
              val mode = state.repeatMode
              val shuffle = state.shuffle
              when {
                mode == RepeatMode.ALL && !shuffle -> {
                  controller.setRepeatMode(RepeatMode.ONE)
                }
                mode == RepeatMode.ONE && !shuffle -> {
                  controller.setRepeatMode(RepeatMode.ALL)
                  if (!state.shuffle) controller.toggleShuffle()
                }
                else -> {
                  controller.setRepeatMode(RepeatMode.ALL)
                  if (state.shuffle) controller.toggleShuffle()
                }
              }
            },
            onToggleFav = { showPicker = true },
            onMv = {
              android.widget.Toast.makeText(context, "正在获取 MV…", android.widget.Toast.LENGTH_SHORT).show()
              scope.launch {
                val info = runCatching { appContainer.mvResolver.getMvUrl(track) }.getOrNull()
                val url = info?.bestUrl()
                if (url != null) {
                  controller.playMvUrl(url)
                } else {
                  android.widget.Toast.makeText(context, "暂无可用 MV", android.widget.Toast.LENGTH_SHORT).show()
                }
              }
            },
            onShowQueue = { showMvQueue = true },
            onTuneClick = { showEqDialog = true },
            // 控制栏上按一下方向键下：隐藏整栏，再按任意方向键/确认键唤回。
            onHideControls = { controlsVisible = false; manualHidden = true },
            playFocusRequester = playFocus,
            progressFocusRequester = progressFocus,
          )
        }
      }
    }

    MvQueueDrawer(
      visible = showMvQueue,
      queue = state.queue,
      currentIndex = state.index,
      onSelect = { idx -> controller.playAt(idx) },
      modifier = Modifier.align(Alignment.CenterEnd),
    )

    if (showEqDialog) {
      EqualizerDialog(onDismiss = { showEqDialog = false })
    }
    if (showPicker) {
      com.kitv.music.ui.components.PlaylistPickerDialog(
        track = track,
        onDismiss = { showPicker = false },
        showDownloadButton = true,
      )
    }
  }
}

// ============== 下方其余交互逻辑组件保持完全不变 =================================================================

@Composable
private fun EqualizerDialog(onDismiss: () -> Unit) {
  val eq = appContainer.equalizerManager
  val presets = remember { eq.presets }
  var selected by remember { mutableStateOf(eq.currentPresetIndex) }
  val activeRowFocus = remember { FocusRequester() }
  LaunchedEffect(Unit) {
    tryRequestFocus(activeRowFocus)
  }

  androidx.compose.ui.window.Dialog(
    onDismissRequest = onDismiss,
    properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Column(
      modifier = Modifier
        .width(360.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(AppColors.BgPanel)
        .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
      Text("均衡器", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
      Spacer(Modifier.height(4.dp))
      Text(
        if (presets.isEmpty()) "本机不支持系统均衡器" else "选择一个预设，立即生效",
        color = AppColors.TextSecondary,
        fontSize = 12.sp,
      )
      Spacer(Modifier.height(14.dp))
      if (presets.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          presets.forEachIndexed { idx, label ->
            val active = idx == selected
            val rowModifier = Modifier
              .fillMaxWidth()
              .let { if (active) it.focusRequester(activeRowFocus) else it }
            TvFocusable(
              onClick = {
                selected = idx
                eq.applyPreset(idx)
              },
              modifier = rowModifier,
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  label,
                  color = if (active) AppColors.AccentGreen else AppColors.TextPrimary,
                  fontSize = 14.sp,
                  fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                  modifier = Modifier.weight(1f),
                )
                if (active) {
                  Text("✓", color = AppColors.AccentGreen, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun TransportBar(
  state: com.kitv.music.playback.PlaybackState,
  love: com.kitv.music.data.model.Playlist,
  audioSpec: com.kitv.music.playback.AudioSpec?,
  onTogglePlay: () -> Unit,
  onPrev: () -> Unit,
  onNext: () -> Unit,
  onCycleRepeat: () -> Unit,
  onToggleFav: () -> Unit,
  onMv: () -> Unit,
  onShowQueue: () -> Unit,
  onTuneClick: () -> Unit,
  // 遥控器在控制栏上按一下方向键下，隐藏整栏（进度条 + 控制键），再按任意方向键/确认键唤回。
  onHideControls: () -> Unit = {},
  playFocusRequester: FocusRequester? = null,
  progressFocusRequester: FocusRequester? = null,
) {
  val track = state.currentTrack
  val faved = track?.let { t -> love.tracks.any { it.id == t.id } } ?: false
  val tuneFocus = remember { FocusRequester() }
  val qualityFocus = remember { FocusRequester() }
  val repeatFocus = remember { FocusRequester() }
  val prevFocus = remember { FocusRequester() }
  val playFocus = playFocusRequester ?: remember { FocusRequester() }
  val nextFocus = remember { FocusRequester() }
  val faveFocus = remember { FocusRequester() }
  val mvFocus = remember { FocusRequester() }
  val queueFocus = remember { FocusRequester() }
  // 播放页盖在主界面上，主界面的控件仍在下面参与焦点查找。交给系统按位置找的话，会找到被盖住的
  // 控件（比如推荐页迷你播放条的上一曲，#24），所以控制栏每个方向都写死。
  // 音质标签只在成功播放过后才有（第一首就失败时没有），两侧的跳转按有无标签切换。
  val hasQuality = state.quality != null

  // 向下拦住（控制栏在最底部），向上统一回进度条。
  // 在控制栏上按一下方向键下：隐藏整栏（进度条 + 控制键），再按任意方向键/确认键唤回。
  Box(
    modifier = Modifier.fillMaxWidth().focusProperties {
      down = FocusRequester.Cancel
      if (progressFocusRequester != null) up = progressFocusRequester
    }.onPreviewKeyEvent { e ->
      if (e.key == Key.DirectionDown && e.type == KeyEventType.KeyDown) {
        onHideControls()
        true
      } else false
    },
  ) {
    Row(
      modifier = Modifier.align(Alignment.CenterStart),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconPill(
        Icons.Filled.Tune,
        onClick = onTuneClick,
        focusRequester = tuneFocus,
        modifier = Modifier.focusProperties {
          left = FocusRequester.Cancel
          right = if (hasQuality) qualityFocus else repeatFocus
        },
      )
      val displayed = com.kitv.music.playback.displayQuality(state.quality, audioSpec)
      displayed?.let { q ->
        TvPill(
          onClick = { },
          selected = true,
          focusRequester = qualityFocus,
          modifier = Modifier.focusProperties {
            left = tuneFocus
            right = repeatFocus
          },
          contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Text(q.badgeLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        audioSpec?.let { spec ->
          Text(
            spec.displayText,
            color = PlayerTextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
          )
        }
      }
    }
    Row(
      modifier = Modifier.align(Alignment.Center),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      val repeatIcon = when {
        state.shuffle -> Icons.Filled.Shuffle
        state.repeatMode == RepeatMode.ONE -> Icons.Filled.RepeatOne
        else -> Icons.Filled.Repeat
      }
      IconPill(
        repeatIcon,
        active = true,
        focusRequester = repeatFocus,
        onClick = onCycleRepeat,
        modifier = Modifier.focusProperties {
          left = if (hasQuality) qualityFocus else tuneFocus
          right = prevFocus
        },
      )
      IconPill(
        Icons.Filled.SkipPrevious,
        focusRequester = prevFocus,
        onClick = onPrev,
        modifier = Modifier.focusProperties {
          left = repeatFocus
          right = playFocus
        },
      )
      IconPill(
        if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        large = true,
        focusRequester = playFocus,
        filled = true,
        onClick = onTogglePlay,
        modifier = Modifier.focusProperties {
          left = prevFocus
          right = nextFocus
        },
      )
      IconPill(
        Icons.Filled.SkipNext,
        focusRequester = nextFocus,
        onClick = onNext,
        modifier = Modifier.focusProperties {
          left = playFocus
          right = faveFocus
        },
      )
      IconPill(
        if (faved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
        active = faved,
        focusRequester = faveFocus,
        onClick = onToggleFav,
        modifier = Modifier.focusProperties {
          left = nextFocus
          right = mvFocus
        },
      )
    }
    Row(
      modifier = Modifier.align(Alignment.CenterEnd),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TvPill(
        onClick = onMv,
        containerColor = Color.White.copy(alpha = 0.12f),
        contentColor = PlayerText,
        focusRequester = mvFocus,
        modifier = Modifier.focusProperties {
          left = faveFocus
          right = queueFocus
        },
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp),
      ) {
        Text("MV", fontSize = 12.sp, fontWeight = FontWeight.Bold)
      }
      IconPill(
        Icons.AutoMirrored.Filled.QueueMusic,
        focusRequester = queueFocus,
        onClick = onShowQueue,
        modifier = Modifier.focusProperties {
          left = mvFocus
          right = FocusRequester.Cancel
        },
      )
    }
  }
}

private const val AUTO_HIDE_MS = 5_000L
/** 控件隐藏时用来唤出控件的键：方向键 + 确认键。 */
private val WAKE_KEYS = setOf(
  android.view.KeyEvent.KEYCODE_DPAD_UP,
  android.view.KeyEvent.KEYCODE_DPAD_DOWN,
  android.view.KeyEvent.KEYCODE_DPAD_LEFT,
  android.view.KeyEvent.KEYCODE_DPAD_RIGHT,
  android.view.KeyEvent.KEYCODE_DPAD_CENTER,
  android.view.KeyEvent.KEYCODE_ENTER,
  android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
)
private const val SCRUB_TAP_MS = 220L
private const val SCRUB_TAP_STEP_MS = 5_000L
private const val SCRUB_BASE_PER_SEC = 6_000f
private const val SCRUB_MAX_PER_SEC = 60_000f
private const val SCRUB_ACCEL_PER_SEC2 = 40_000f
private const val SCRUB_RELEASE_TIMEOUT_MS = 1_000L

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun ProgressBar(
  positionMs: Long,
  durationMs: Long,
  onSeek: (Long) -> Unit,
  focusRequester: FocusRequester,
  downFocusRequester: FocusRequester,
) {
  var focused by remember { mutableStateOf(false) }
  var scrubDir by remember { mutableStateOf(0) }
  var previewMs by remember { mutableStateOf(0L) }
  var scrubStartPos by remember { mutableStateOf(0L) }
  var scrubStartAt by remember { mutableStateOf(0L) }
  var lastKeyAt by remember { mutableStateOf(0L) }

  fun commit() {
    if (scrubDir == 0) return
    val held = android.os.SystemClock.uptimeMillis() - scrubStartAt
    val target = if (held <= SCRUB_TAP_MS) {
      (scrubStartPos + scrubDir * SCRUB_TAP_STEP_MS).coerceIn(0L, durationMs)
    } else {
      previewMs.coerceIn(0L, durationMs)
    }
    onSeek(target)
    scrubDir = 0
  }

  LaunchedEffect(scrubDir) {
    if (scrubDir == 0) return@LaunchedEffect
    var lastT = android.os.SystemClock.uptimeMillis()
    while (scrubDir != 0) {
      withFrameNanos { }
      val now = android.os.SystemClock.uptimeMillis()
      val dt = (now - lastT).coerceAtLeast(0L)
      lastT = now
      val heldSec = (now - scrubStartAt) / 1000f
      val speed = (SCRUB_BASE_PER_SEC + SCRUB_ACCEL_PER_SEC2 * heldSec).coerceAtMost(SCRUB_MAX_PER_SEC)
      previewMs = (previewMs + scrubDir * speed * (dt / 1000f)).toLong().coerceIn(0L, durationMs)
      if (now - lastKeyAt > SCRUB_RELEASE_TIMEOUT_MS) commit()
    }
  }

  val shownMs = if (scrubDir != 0) previewMs else positionMs
  val fraction = if (durationMs > 0) (shownMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
  Column(
    modifier = Modifier
      .fillMaxWidth()
      // 播放页是盖在主界面上的浮层，进度条上方没有可聚焦控件；不拦住的话再按上键焦点会
      // 穿到被盖住的顶部导航，之后怎么按都回不来。
      .focusRequester(focusRequester)
      .focusProperties {
        up = FocusRequester.Cancel
        down = downFocusRequester
      }
      .onFocusChanged { fs ->
        focused = fs.isFocused
        if (!fs.isFocused && scrubDir != 0) commit()
      }
      .onPreviewKeyEvent { evt ->
        if (durationMs <= 0) return@onPreviewKeyEvent false
        val dir = when (evt.key) {
          Key.DirectionLeft -> -1
          Key.DirectionRight -> 1
          else -> return@onPreviewKeyEvent false
        }
        when (evt.type) {
          KeyEventType.KeyDown -> {
            lastKeyAt = android.os.SystemClock.uptimeMillis()
            if (scrubDir == 0) {
              scrubStartPos = positionMs
              previewMs = positionMs
              scrubStartAt = lastKeyAt
            }
            scrubDir = dir
            true
          }
          KeyEventType.KeyUp -> {
            commit(); true
          }
          else -> false
        }
      }
      .focusable(),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(if (focused) 6.dp else 3.dp)
        .clip(RoundedCornerShape(3.dp))
        .background(if (focused) Color.White.copy(alpha = 0.45f) else PlayerTrack),
    ) {
      Box(
        modifier = Modifier
          .fillMaxWidth(fraction)
          .fillMaxHeight()
          .background(AppColors.AccentGreen),
      )
    }
    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(
        fmt(shownMs),
        color = if (focused) AppColors.AccentGreen else PlayerTextMuted,
        fontSize = 11.sp,
        fontWeight = if (focused) FontWeight.Bold else FontWeight.Normal,
      )
      Text(fmt(durationMs), color = PlayerTextMuted, fontSize = 11.sp)
    }
  }
}

@Composable
private fun LyricPane(
  lyrics: List<com.kitv.music.playback.LyricLine>,
  positionMs: Long,
  lyricSize: com.kitv.music.data.store.LyricSize,
  showTranslation: Boolean,
  modifier: Modifier = Modifier,
) {
  if (lyrics.isEmpty()) {
    Box(modifier, contentAlignment = Alignment.Center) { Text("暂无歌词", color = PlayerTextMuted) }
    return
  }
  val active = LyricParser.activeIndex(positionMs / 1000.0, lyrics)
  val listState = rememberLazyListState()
  LaunchedEffect(active) {
    if (active >= 0) runCatching { listState.animateScrollToItem(active, scrollOffset = -160) }
  }
  LazyColumn(
    state = listState,
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 80.dp),
  ) {
    itemsIndexed(lyrics) { i, line ->
      val isActive = i == active
      val distance = if (active >= 0) abs(i - active) else 0
      val a = if (isActive) 1f else (1f - distance * 0.22f).coerceAtLeast(0.18f)
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
          line.text,
          color = if (isActive) PlayerLyricActive else PlayerTextSecondary,
          fontSize = if (isActive) lyricSize.activeSp.sp else lyricSize.inactiveSp.sp,
          // 显式行高：默认行高跟不上大字号，长歌词换行时上下两行会重叠（#21）。
          lineHeight = ((if (isActive) lyricSize.activeSp else lyricSize.inactiveSp) * 1.3f).sp,
          fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
          textAlign = TextAlign.Center,
          modifier = Modifier.alpha(a),
        )
        line.translation?.takeIf { showTranslation }?.let {
          Text(
            it,
            color = if (isActive) PlayerLyricActive.copy(alpha = 0.7f) else PlayerTextMuted,
            fontSize = lyricSize.translationSp.sp,
            lineHeight = (lyricSize.translationSp * 1.3f).sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.alpha(a),
          )
        }
      }
    }
  }
}

@Composable
private fun IconPill(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  active: Boolean = false,
  large: Boolean = false,
  focusRequester: FocusRequester? = null,
  modifier: Modifier = Modifier,
  filled: Boolean = false,
  onClick: () -> Unit,
) {
  // 1.0.15 深色播放页：按钮是深色半透明底 + 浅色图标；播放键是绿底（设计图里发光的绿暂停键）。
  TvPill(
    onClick = onClick,
    modifier = modifier,
    shape = androidx.compose.foundation.shape.CircleShape,
    contentPadding = androidx.compose.foundation.layout.PaddingValues(if (large) 14.dp else 10.dp),
    containerColor = if (filled) AppColors.AccentGreen else Color.White.copy(alpha = 0.12f),
    contentColor = if (filled) Color(0xFF101210) else PlayerText,
    selected = active,
    focusRequester = focusRequester,
  ) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(if (large) 30.dp else 22.dp))
  }
}

private fun fmt(ms: Long): String {
  val s = (ms / 1000).toInt()
  return "%02d:%02d".format(s / 60, s % 60)
}

private suspend fun tryRequestFocus(target: FocusRequester) {
  // requestFocus() returns Unit and never throws, so checking isSuccess is always true
  // and the old early-return made this retry loop dead (it never retried). Retry
  // unconditionally a few times; requesting focus on an already-focused node is a no-op.
  repeat(5) {
    runCatching { target.requestFocus() }
    kotlinx.coroutines.delay(50)
  }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun MvQueueDrawer(
  visible: Boolean,
  queue: List<Track>,
  currentIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val firstFocus = remember { FocusRequester() }
  // 抽屉里有没有焦点：重试只在焦点还没进抽屉时继续，一旦落上（或用户自己移进来了）
  // 就停，不把用户随后移走的焦点抢回来。
  var drawerHasFocus by remember { mutableStateOf(false) }

  LaunchedEffect(visible) {
    if (visible && queue.isNotEmpty()) {
      val target = currentIndex.coerceIn(0, queue.size - 1)
      runCatching { listState.scrollToItem(target) }
      // 单次请求在慢电视上可能落在当前行还没组合好之前：重试几次直到落上。
      repeat(5) {
        if (drawerHasFocus) return@LaunchedEffect
        delay(80)
        runCatching { firstFocus.requestFocus() }
      }
    }
  }

  AnimatedVisibility(
    visible = visible,
    enter = slideInHorizontally(initialOffsetX = { it }),
    exit = slideOutHorizontally(targetOffsetX = { it }),
    modifier = modifier,
  ) {
    Box(modifier = Modifier.fillMaxHeight().width(360.dp).background(AppColors.BgPanel.copy(alpha = 0.95f)).onFocusChanged { drawerHasFocus = it.hasFocus }) {
      Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(
          "播放队列 (${queue.size})",
          color = AppColors.TextPrimary,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(10.dp))
        val rowKeys = remember(queue) { com.kitv.music.ui.components.uniqueKeys(queue.map { it.id }) }
        LazyColumn(
          state = listState,
          verticalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.fillMaxSize(),
        ) {
          itemsIndexed(queue, key = { i, _ -> rowKeys[i] }) { idx, track ->
            val isCurrent = idx == currentIndex
            QueueRow(
              track = track,
              index = idx,
              isCurrent = isCurrent,
              // 队列拉到头/尾：按下/按上停住吃键，别漏到抽屉外面去——抽屉盖住了控制栏，
              // 焦点漏出去会落在被盖住的键上，屏幕上就看不到焦点框了（2026-11-28，
              // Yang 实测：拉到最后一条 21 陀螺 (Live) 时焦点框不见了）。
              modifier = Modifier
                .then(if (isCurrent) Modifier.focusRequester(firstFocus) else Modifier)
                .then(if (idx == 0) Modifier.focusProperties { up = FocusRequester.Cancel } else Modifier)
                .then(if (idx == queue.size - 1) Modifier.focusProperties { down = FocusRequester.Cancel } else Modifier),
              onClick = { onSelect(idx) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun QueueRow(
  track: Track,
  index: Int,
  isCurrent: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  TvFocusable(onClick = onClick, modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier = Modifier.width(22.dp),
        contentAlignment = Alignment.Center,
      ) {
        if (isCurrent) {
          com.kitv.music.ui.components.MiniWaveform(
            modifier = Modifier.size(width = 18.dp, height = 14.dp),
          )
        } else {
          Text(
            "${index + 1}",
            color = AppColors.TextMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
          )
        }
      }
      Spacer(Modifier.width(8.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          track.name,
          color = if (isCurrent) AppColors.AccentGreen else AppColors.TextPrimary,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          track.singer,
          color = AppColors.TextMuted,
          fontSize = 11.sp,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

// ============== Cover backdrop =================================================================

@Composable
private fun CoverBackdrop(picURL: String?) {
  Box(modifier = Modifier.fillMaxSize()) {
    if (!picURL.isNullOrBlank()) {
      val context = androidx.compose.ui.platform.LocalContext.current
      coil.compose.AsyncImage(
        model = coil.request.ImageRequest.Builder(context)
          .data(picURL)
          // 第十九轮：采样 2f → 4f——背景本来就是重度模糊，4 倍降采样肉眼看不出
          // 区别，RenderScript 模糊的像素量减到约 1/4，每换一首歌少卡一下。
          .transformations(com.kitv.music.ui.components.BlurTransformation(context, radius = 25f, sampling = 4f))
          .crossfade(400)
          .build(),
        contentDescription = null,
        modifier = Modifier.fillMaxSize(),
        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
      )
      // 1.0.15（Yang 2026-11-30）：背景改深色（按 player-live.jpg）。黑遮罩代替白遮罩；
      // 底部跟着封面颜色“隐隐约约”保留：全屏黑遮罩 0.70 + 上下渐变（顶部 0.15、底部
      // 0.30），底部封面颜色约透 21%、顶部约透 25%，歌名歌词在深底上用浅色字。
      Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.70f)))
      Box(
        modifier = Modifier.fillMaxSize().background(
          Brush.verticalGradient(
            0f to Color.Black.copy(alpha = 0.15f),
            0.28f to Color.Transparent,
            0.72f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.30f),
          ),
        ),
      )
    } else {
      Box(
        modifier = Modifier.fillMaxSize().background(
          Brush.verticalGradient(listOf(Color(0xFF1C1F1C), PlayerBg)),
        ),
      )
    }
  }
}

// ============== Turntable (1.0.16：黑胶唱片机按烟熏黑设计图重做) ===========================================
// 唱机底座（带厚度的矩形 slab）+ 烟熏黑唱片 + 唱针。封面贴中间当唱片标签、固定不动
// （转起来看着晕）；只转纹路那圈，一圈 45 秒慢而稳，播时转、暂停停住；换歌封面跟着换。
// 唱针静止搭在盘面上。1.0.15 的底座是一块扁平圆角方框，看着像方盘子不像唱机，
// 这次底座带侧边厚度 + 顶面渐变 + 启停键/电源旋钮，唱针也加粗加实。
// 盘色写死烟熏黑——SettingsStore 里的 VinylColor 现在没在任何 UI 里用，是死设置，
// 接它反而会让已装用户沿用存着的 GREEN（默认），所以不接。

/** 黑胶配色：盘面底色 / 径向渐变 / 内外描边 / 外圈光晕。 */
private class VinylPalette(
  val base: Color,
  val body: List<Color>,
  val rim: Color,
  val glow: Color,
  val glowStrength: Float = 1f,
)

// 烟熏黑（Yang 2026-11-30 定）：低调烟熏灰黑、带一点暖调，不扎眼不鲜艳。
private val SmokeVinylPalette = VinylPalette(
  base = Color(0xFF161211),
  body = listOf(Color(0xFF100E0C), Color(0xFF1F1A16), Color(0xFF322A22)),
  rim = Color(0xFFA89A8A),
  glow = Color(0xFFFFF3E0),
  glowStrength = 0.25f,
)

@Composable
private fun Turntable(
  picURL: String?,
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
) {
  val palette = SmokeVinylPalette
  // 只转纹路那圈：一圈 45 秒，慢而稳；封面是眼睛的锚点，固定不动就不晕。
  val rotation = remember { Animatable(0f) }
  LaunchedEffect(isPlaying) {
    if (isPlaying) {
      while (true) {
        rotation.animateTo(
          rotation.value + 360f,
          animationSpec = tween(durationMillis = 45_000, easing = LinearEasing),
        )
      }
    }
  }
  val circle = androidx.compose.foundation.shape.CircleShape

  Box(modifier = modifier.aspectRatio(1f), contentAlignment = Alignment.Center) {
    // 1) 唱机底座——带厚度的矩形 slab（1.0.16 按烟熏黑设计图重做）。
    // 1.0.15 是一块扁平圆角方框（跟黑胶一样大、纯色），看着像方盘子不像唱机。
    // 这次：侧边 slab（深色，比顶面低 10dp，只在底部露出来当厚度）+ 顶面
    // （暖灰竖向渐变、上亮下暗，像顶光打下来）+ 细描边，一眼就是一台唱机。
    // 侧边：比顶面低一截，底部露出来当 slab 厚度
    Box(
      modifier = Modifier
        .fillMaxSize(0.94f)
        .offset(y = 10.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(Color(0xFF060505)),
    )
    // 顶面：暖灰渐变 + 细描边
    Box(
      modifier = Modifier
        .fillMaxSize(0.94f)
        .clip(RoundedCornerShape(18.dp))
        .background(
          Brush.verticalGradient(
            colors = listOf(Color(0xFF2E2823), Color(0xFF1A1512), Color(0xFF12100E)),
          ),
        )
        .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(18.dp)),
    )
    // 2) 外圈光晕（比唱片大一圈，压得很弱；放在唱片后面，盘面不透明所以只露一圈晕）
    Box(
      modifier = Modifier
        .fillMaxSize(0.90f)
        .aspectRatio(1f)
        .clip(circle)
        .background(
          Brush.radialGradient(
            colors = listOf(
              palette.glow.copy(alpha = 0.55f * palette.glowStrength),
              palette.glow.copy(alpha = 0.20f * palette.glowStrength),
              palette.glow.copy(alpha = 0.00f),
            ),
          ),
        ),
    )
    // 3) 唱片（88%）：纹路圈转、封面不动
    Box(
      modifier = Modifier.fillMaxSize(0.88f).aspectRatio(1f),
      contentAlignment = Alignment.Center,
    ) {
      // 3a) 纹路圈（转）：盘面 + 纹路都在这层，封面不在这层，所以封面不跟着转
      Box(
        modifier = Modifier
          .fillMaxSize()
          .graphicsLayer { rotationZ = rotation.value },
        contentAlignment = Alignment.Center,
      ) {
        VinylGrooves(palette, modifier = Modifier.fillMaxSize())
      }
      // 3b) 盘面反光（不动）：一道斜着的淡光，纹路看着有光泽；封面在它上面，不受影响
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clip(circle)
          .background(
            Brush.linearGradient(
              colors = listOf(
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.00f),
                Color.White.copy(alpha = 0.00f),
                Color.White.copy(alpha = 0.05f),
              ),
            ),
          ),
      )
      // 3c) 封面（不动，贴中间当标签）：60% 盘面，直达圆心，没有中心小黑洞
      Box(
        modifier = Modifier
          .fillMaxSize(0.60f)
          .aspectRatio(1f)
          .clip(circle)
          .background(PlayerBg),
      ) {
        Artwork(picURL, modifier = Modifier.fillMaxSize(), shape = circle)
      }
    }
    // 4) 底座小件（静止）：启停键 + 指示灯 + 电源旋钮，像一台真唱机
    PlinthDetails(modifier = Modifier.fillMaxSize())
    // 5) 唱针（静止，搭在盘面上）
    Tonearm(modifier = Modifier.fillMaxSize())
  }
}

/** 底座小件（静止）：左下启停键 + 绿指示灯、右下电源旋钮。让底座像一台真唱机，不是一块空板。 */
@Composable
private fun PlinthDetails(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    // 启停键：左下小圆角方块 + 细描边
    val btnTopLeft = Offset(w * 0.075f, h * 0.905f)
    val btnSize = Size((42.dp).toPx(), (16.dp).toPx())
    drawRoundRect(
      color = Color(0xFF2C2C2C),
      topLeft = btnTopLeft,
      size = btnSize,
      cornerRadius = CornerRadius((4.dp).toPx()),
    )
    drawRoundRect(
      color = Color(0xFF555555),
      topLeft = btnTopLeft,
      size = btnSize,
      cornerRadius = CornerRadius((4.dp).toPx()),
      style = Stroke(width = (1.dp).toPx()),
    )
    // 绿指示灯（启停键右边）
    drawCircle(
      color = Color(0xFF00C168),
      radius = (3.dp).toPx(),
      center = Offset(btnTopLeft.x + btnSize.width + (12.dp).toPx(), btnTopLeft.y + btnSize.height / 2f),
    )
    // 电源旋钮：右下圆钮 + 金属环 + 指示线
    val knob = Offset(w * 0.885f, h * 0.915f)
    val knobR = (13.dp).toPx()
    drawCircle(color = Color(0xFF1E1E1E), radius = knobR, center = knob)
    drawCircle(
      color = Color(0xFF666666),
      radius = knobR,
      center = knob,
      style = Stroke(width = (1.5.dp).toPx()),
    )
    drawLine(
      color = Color(0xFFD8D8D8),
      start = knob,
      end = knob + Offset(knobR * 0.55f, -knobR * 0.55f),
      strokeWidth = (2.dp).toPx(),
      cap = StrokeCap.Round,
    )
  }
}

/** 唱针：转轴在底座右上，唱臂斜搭到唱片右缘，唱头落在纹路圈上。静止，不做动画。
 *  1.0.16 按设计图加粗加实：转轴底座带金属环和立柱、唱臂是带高光的金属管、
 *  后面带配重、唱头是正经的唱头壳，不再是一根细线。 */
@Composable
private fun Tonearm(modifier: Modifier = Modifier) {
  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val pivot = Offset(w * 0.88f, h * 0.10f)
    val tip = Offset(w * 0.85f, h * 0.42f)
    val pivotR = w * 0.052f
    // 转轴底座：黑底座 + 金属环 + 立柱
    drawCircle(color = Color(0xFF171717), radius = pivotR, center = pivot)
    drawCircle(
      color = Color(0xFF6E6E6E),
      radius = pivotR * 0.78f,
      center = pivot,
      style = Stroke(width = (2.dp).toPx()),
    )
    drawCircle(color = Color(0xFF3A3A3A), radius = pivotR * 0.45f, center = pivot)
    drawCircle(color = Color(0xFFD8D8D8), radius = pivotR * 0.18f, center = pivot)
    // 配重：转轴后面往右上一小截
    val back = Offset(w * 0.935f, h * 0.045f)
    drawLine(
      color = Color(0xFF2A2A2A),
      start = pivot,
      end = back,
      strokeWidth = (11.dp).toPx(),
      cap = StrokeCap.Round,
    )
    drawCircle(color = Color(0xFF1C1C1C), radius = (9.dp).toPx(), center = back)
    // 唱臂：金属管（深底 + 亮面，带一道高光）
    val armDir = Offset(tip.x - pivot.x, tip.y - pivot.y)
    val armLen = armDir.getDistance()
    val perp = Offset(-armDir.y / armLen, armDir.x / armLen)
    drawLine(
      color = Color(0xFF8F8F8F),
      start = pivot,
      end = tip,
      strokeWidth = (8.dp).toPx(),
      cap = StrokeCap.Round,
    )
    drawLine(
      color = Color(0xFFE8E8E8),
      start = pivot + perp * (2.dp).toPx(),
      end = tip + perp * (2.dp).toPx(),
      strokeWidth = (3.dp).toPx(),
      cap = StrokeCap.Round,
    )
    // 唱头壳：顺着臂的方向一小块黑壳 + 上面一道灰边
    val angle = Math.toDegrees(
      atan2(armDir.y.toDouble(), armDir.x.toDouble()),
    ).toFloat()
    rotate(degrees = angle, pivot = tip) {
      drawRoundRect(
        color = Color(0xFF141414),
        topLeft = Offset(tip.x - (6.dp).toPx(), tip.y - (17.dp).toPx()),
        size = Size((12.dp).toPx(), (34.dp).toPx()),
        cornerRadius = CornerRadius((3.dp).toPx()),
      )
      drawRoundRect(
        color = Color(0xFF3D3D3D),
        topLeft = Offset(tip.x - (6.dp).toPx(), tip.y - (17.dp).toPx()),
        size = Size((12.dp).toPx(), (10.dp).toPx()),
        cornerRadius = CornerRadius((3.dp).toPx()),
      )
    }
    // 针尖
    drawCircle(color = Color(0xFFE0E0E0), radius = (2.5.dp).toPx(), center = tip)
  }
}

@Composable
private fun VinylGrooves(palette: VinylPalette, modifier: Modifier) {
  androidx.compose.foundation.Canvas(modifier = modifier.aspectRatio(1f)) {
    val center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height / 2f)
    val outerRadius = size.minDimension / 2f
    val innerRadius = outerRadius * 0.7333f

    val baseScale = outerRadius / 150.dp.toPx()

    drawCircle(color = palette.base, radius = outerRadius, center = center)

    drawCircle(
      brush = Brush.radialGradient(
        colors = palette.body,
        center = center,
        radius = outerRadius,
      ),
      radius = outerRadius,
      center = center,
    )

    val grooveCount = 32
    for (i in 0 until grooveCount) {
      val frac = i / (grooveCount - 1).toFloat()
      val r = innerRadius + (outerRadius - innerRadius) * frac
      val alpha = 0.20f + 0.10f * ((i % 5) / 5f)
      val w = (if (i % 7 == 0) 1.2.dp.toPx() else 0.6.dp.toPx()) * baseScale
      drawCircle(
        color = Color.Black.copy(alpha = alpha),
        radius = r,
        center = center,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = w),
      )
    }

    drawCircle(
      color = palette.rim.copy(alpha = 0.45f),
      radius = innerRadius + 2.dp.toPx() * baseScale,
      center = center,
      style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx() * baseScale),
    )

    drawCircle(
      color = palette.rim.copy(alpha = 0.55f),
      radius = outerRadius - 1.dp.toPx() * baseScale,
      center = center,
      style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx() * baseScale),
    )
  }
}
