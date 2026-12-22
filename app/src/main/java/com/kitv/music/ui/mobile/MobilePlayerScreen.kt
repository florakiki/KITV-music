package com.kitv.music.ui.mobile

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kitv.music.R
import com.kitv.music.data.model.SourceID
import com.kitv.music.data.model.Track
import com.kitv.music.playback.LyricParser
import com.kitv.music.source.catalog.AlbumInfo
import com.kitv.music.source.catalog.ArtistInfo
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kitv.music.ui.components.BlurTransformation
import com.kitv.music.ui.components.groupAlbums
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.theme.AppColors
import com.kitv.music.ui.theme.AppPalette
import com.kitv.music.data.model.Quality
import com.kitv.music.playback.RepeatMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 手机播放页（QQ风设计图）：大圆黑胶封面（播的时候转）、歌名/歌手、歌词（当前行深绿）、
 * 绿色进度条、随机/上一首/播放/下一首/队列，底部收藏。报错无条件显示（防闪退加固那套）。
 */
@Composable
fun MobilePlayerScreen(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    // 全屏打开时内容要避开状态栏（海报延伸到栏下）；平板横屏右栏里父级已避开，传 false 防双倍留白。
    topInset: Boolean = true,
) {
    val controller = appContainer.playbackController
    val state by controller.state.collectAsState()
    val lyrics by controller.lyrics.collectAsState()
    val settings by appContainer.settingsStore.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var showQueue by remember { mutableStateOf(false) }
    var sliderFraction by remember { mutableStateOf<Float?>(null) }
    // 点一下封面/歌词区隐藏底部控制栏（进度条 + 控制键 + 收藏行），再点一下显示回来。
    // 底部这一栏本来就没有实底面板，是透明底，不用改颜色。
    var controlsVisible by remember { mutableStateOf(true) }
    var openArtist by remember { mutableStateOf<ArtistInfo?>(null) }
    var showFullLyrics by remember { mutableStateOf(false) }
    var openAlbum by remember { mutableStateOf<AlbumInfo?>(null) }
    var openingLink by remember { mutableStateOf<String?>(null) }
    var linkMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(linkMessage) {
        val message = linkMessage ?: return@LaunchedEffect
        delay(3000)
        if (linkMessage == message) linkMessage = null
    }

    val track = state.currentTrack
    val isFavorite = track?.let { appContainer.libraryStore.isFavorite(it.id) } ?: false
    val activeLyric = if (lyrics.isEmpty()) -1 else LyricParser.activeIndex(state.positionMs / 1000.0, lyrics)

    fun openSingerLink() {
        val current = track ?: return
        if (openingLink != null) return
        openingLink = "歌手页"
        linkMessage = null
        scope.launch {
            val artist = runCatching { resolveArtistForTrack(current) }.getOrNull()
            openingLink = null
            if (controller.state.value.currentTrack?.id != current.id) return@launch
            if (artist != null) openArtist = artist else linkMessage = "歌手页暂时拉不到"
        }
    }

    fun openAlbumLink() {
        val current = track ?: return
        if (openingLink != null) return
        openingLink = "专辑"
        linkMessage = null
        scope.launch {
            val album = runCatching { resolveAlbumForTrack(current) }.getOrNull()
            openingLink = null
            if (controller.state.value.currentTrack?.id != current.id) return@launch
            if (album != null) openAlbum = album else linkMessage = "专辑暂时拉不到"
        }
    }

    // 黑胶转动：播的时候转，暂停马上停。
    val rotation = remember { Animatable(0f) }
    LaunchedEffect(state.isPlaying) {
        if (!state.isPlaying) return@LaunchedEffect
        while (true) {
            rotation.animateTo(rotation.value + 360f, animationSpec = tween(20000, easing = LinearEasing))
        }
    }
    // 歌词跟随当前行在 MultiLineLyrics / FullscreenLyrics 里各自滚。

    Box(modifier.fillMaxSize()) {
    if (AppColors.palette == AppPalette.DEEP_BLUE) {
        // 深蓝青播放页（Yang 2026-12-22 选 C 版）：深蓝底，海报圆角卡居中完整不裁人，
        // 卡后青蓝+海报色光晕；顶栏小 K logo 无框。浅色/夜视保持原样。
        DeepBlueMobilePlayer(
            track = track,
            state = state,
            lyrics = lyrics,
            activeLyric = activeLyric,
            showTranslation = settings.showLyricTranslation,
            isFavorite = isFavorite,
            openingLink = openingLink,
            linkMessage = linkMessage,
            onClose = onClose,
            onQueue = { showQueue = true },
            onToggleFav = {
                track?.let { scope.launch { appContainer.libraryStore.toggleFavorite(it) } }
            },
            onSinger = { openSingerLink() },
            onAlbum = { openAlbumLink() },
            onPrev = { controller.prev() },
            onNext = { controller.next() },
            onTogglePlay = { controller.togglePlay() },
            onSeek = { controller.seekTo(it) },
            onOpenLyrics = { showFullLyrics = true },
            topInset = topInset,
        )
    } else if (AppColors.palette == AppPalette.AMBER_NIGHT) {
        // 琥珀金夜视播放页（Yang 2026-12-21 定版照预览图）：整页底图是每首歌的海报，
        // 全屏铺满压暗加深棕罩，切歌换海报；没封面退深棕渐变。浅色主题保持 QQ 风不动。
        NightMobilePlayer(
            track = track,
            state = state,
            lyrics = lyrics,
            activeLyric = activeLyric,
            showTranslation = settings.showLyricTranslation,
            isFavorite = isFavorite,
            openingLink = openingLink,
            linkMessage = linkMessage,
            onClose = onClose,
            onQueue = { showQueue = true },
            onToggleFav = {
                track?.let { scope.launch { appContainer.libraryStore.toggleFavorite(it) } }
            },
            onSinger = { openSingerLink() },
            onAlbum = { openAlbumLink() },
            onPrev = { controller.prev() },
            onNext = { controller.next() },
            onTogglePlay = { controller.togglePlay() },
            onSeek = { controller.seekTo(it) },
            onOpenLyrics = { showFullLyrics = true },
            topInset = topInset,
        )
    } else {
    Column(
        Modifier
            .align(Alignment.TopCenter)
            .widthIn(max = 560.dp)
            .fillMaxSize()
            .background(AppColors.BgDeep)
            .then(if (topInset) Modifier.statusBarsPadding() else Modifier)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.ArrowBack, contentDescription = "返回")
            }
            Text("KITV音乐 · 正在播放", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { showQueue = true }) {
                Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列", tint = AppColors.TextSecondary)
            }
        }

        Spacer(Modifier.height(12.dp))
        // 大圆黑胶：黑底 + 纹路圈 + 中间封面，播的时候转。点一下切换底部控制栏显示/隐藏。
        Box(
            modifier = Modifier
                .size(280.dp)
                .graphicsLayer { rotationZ = rotation.value }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { controlsVisible = !controlsVisible },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(Color(0xFF141414)),
            )
            Box(
                modifier = Modifier
                    .size(248.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            )
            Box(
                modifier = Modifier
                    .size(200.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            )
            Box(
                modifier = Modifier
                    .size(152.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape),
            )
            CoverImage(
                rememberPosterUrl(track, large = true),
                Modifier.size(124.dp).clip(CircleShape),
            )
        }

        Spacer(Modifier.height(20.dp))
        Text(
            track?.name ?: "还没放歌",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = AppColors.TextPrimary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            track?.singer ?: "去首页点一首歌开始听",
            fontSize = 15.sp,
            color = AppColors.TextSecondary,
            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(12.dp))
        // 歌词多行（Yang 2026-12-22）：当前句大字居中、上下小字半透明跟着滚，
        // 点歌词进全屏歌词页；隐藏控制时歌词区 weight 撑满不留空白。
        // 点黑胶仍是隐藏/显示控制。
        MultiLineLyrics(
            lyrics = lyrics,
            activeLyric = activeLyric,
            showTranslation = settings.showLyricTranslation,
            resolving = state.resolving,
            activeColor = AppColors.LyricActive,
            idleColor = AppColors.LyricIdle,
            accentColor = AppColors.BrandPrimary,
            alignCenter = true,
            activeSp = 21,
            idleSp = 15,
            // 歌词区固定高在海报/歌名下方上中部（Yang 2026-12-22：原来 weight
            // 撑满下半屏、当前句沉到底部），下面留白把进度控制压到底部。
            modifier = Modifier.fillMaxWidth().height(190.dp),
            onClick = { showFullLyrics = true },
        )
        Spacer(Modifier.weight(1f))

        // 进度 + 控制键 + 收藏行：点封面/歌词区可以隐藏，再点显示回来（透明底不变）。
        AnimatedVisibility(visible = controlsVisible) {
            Column {
        // 进度
        val duration = state.durationMs
        val fraction = if (duration > 0) (state.positionMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(formatMs(state.positionMs), fontSize = 12.sp, color = AppColors.TextSecondary)
            Slider(
                value = sliderFraction ?: fraction,
                onValueChange = { sliderFraction = it },
                onValueChangeFinished = {
                    sliderFraction?.let { controller.seekTo((it * duration).toLong()) }
                    sliderFraction = null
                },
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                colors = SliderDefaults.colors(
                    thumbColor = AppColors.BrandPrimary,
                    activeTrackColor = AppColors.BrandPrimary,
                    inactiveTrackColor = AppColors.Line,
                ),
            )
            Text(formatMs(duration), fontSize = 12.sp, color = AppColors.TextSecondary)
        }

        // 控制：随机 / 上一首 / 播放 / 下一首 / 队列
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { controller.toggleShuffle() }) {
                Icon(
                    Icons.Filled.Shuffle,
                    contentDescription = "随机播放",
                    tint = if (state.shuffle) AppColors.BrandPrimary else AppColors.TextSecondary,
                    modifier = Modifier.size(26.dp),
                )
            }
            IconButton(onClick = { controller.prev() }) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = "上一首", tint = AppColors.TextPrimary, modifier = Modifier.size(36.dp))
            }
            IconButton(
                onClick = { controller.togglePlay() },
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(AppColors.BrandPrimary),
            ) {
                Icon(
                    if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (state.isPlaying) "暂停" else "播放",
                    tint = Color.White,
                    modifier = Modifier.size(38.dp),
                )
            }
            IconButton(onClick = { controller.next() }) {
                Icon(Icons.Filled.SkipNext, contentDescription = "下一首", tint = AppColors.TextPrimary, modifier = Modifier.size(36.dp))
            }
            IconButton(onClick = { showQueue = true }) {
                Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列", tint = AppColors.TextSecondary, modifier = Modifier.size(26.dp))
            }
        }

        // 收藏 + 状态（报错无条件显示，不藏在调试开关后面）。
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = {
                    track?.let {
                        scope.launch { appContainer.libraryStore.toggleFavorite(it) }
                    }
                },
                enabled = track != null,
            ) {
                Icon(
                    if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "我喜欢",
                    tint = if (isFavorite) AppColors.Danger else AppColors.TextSecondary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Text("我喜欢", fontSize = 14.sp, color = AppColors.TextSecondary)
            val statusText = state.error ?: state.warning
            when {
                state.resolving -> {
                    Spacer(Modifier.weight(1f))
                    Text("正在获取播放地址…", fontSize = 12.sp, color = AppColors.TextMuted)
                }
                statusText != null -> {
                    // 警告/报错出现时临时顶替右边歌手、专辑入口，消失后入口自动恢复。
                    Spacer(Modifier.weight(1f))
                    Text(
                        statusText,
                        fontSize = 12.sp,
                        color = if (state.error != null) AppColors.Danger else AppColors.Warning,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                openingLink != null -> {
                    Spacer(Modifier.weight(1f))
                    Text("正在打开${openingLink}…", fontSize = 12.sp, color = AppColors.TextMuted)
                }
                linkMessage != null -> {
                    Spacer(Modifier.weight(1f))
                    Text(linkMessage!!, fontSize = 12.sp, color = AppColors.TextMuted)
                }
                track != null -> {
                    val singerName = primarySingerName(track.singer)
                    val albumName = validAlbumName(track.albumName)
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (singerName.isNotEmpty()) {
                            BottomLinkEntry(
                                label = "歌手",
                                name = singerName,
                                modifier = Modifier.weight(1f, fill = false),
                                onClick = { openSingerLink() },
                            )
                        }
                        if (albumName != null) {
                            if (singerName.isNotEmpty()) Spacer(Modifier.width(10.dp))
                            BottomLinkEntry(
                                label = "专辑",
                                name = albumName,
                                modifier = Modifier.weight(1.2f, fill = false),
                                onClick = { openAlbumLink() },
                            )
                        }
                    }
                }
                else -> Spacer(Modifier.weight(1f))
            }
        }
            }
        }
    }

    }
    if (showFullLyrics) {
        FullscreenLyrics(
            track = track,
            lyrics = lyrics,
            activeLyric = activeLyric,
            showTranslation = settings.showLyricTranslation,
            isPlaying = state.isPlaying,
            positionMs = state.positionMs,
            durationMs = state.durationMs,
            topInset = topInset,
            onSeek = { controller.seekTo(it) },
            onTogglePlay = { controller.togglePlay() },
            onBack = { showFullLyrics = false },
        )
    }
    openArtist?.let { artist ->
        Box(Modifier.fillMaxSize().background(AppColors.BgDeep).then(if (topInset) Modifier.statusBarsPadding() else Modifier)) {
        ArtistDetailView(
            artist = artist,
            playingId = track?.id,
            onBack = { openArtist = null },
            onOpenPlayer = {
                openArtist = null
                openAlbum = null
            },
            onOpenAlbum = { info -> openAlbum = info },
        )
        }
    }
    openAlbum?.let { album ->
        Box(Modifier.fillMaxSize().background(AppColors.BgDeep).then(if (topInset) Modifier.statusBarsPadding() else Modifier)) {
        AlbumDetailView(
            info = album,
            playingId = track?.id,
            onBack = { openAlbum = null },
            onOpenPlayer = {
                openArtist = null
                openAlbum = null
            },
        )
        }
    }
    }

    if (showQueue) {
        QueueDialog(
            onDismiss = { showQueue = false },
            onPick = { index ->
                controller.playAt(index)
                showQueue = false
            },
        )
    }
}


/**
 * 琥珀金夜视播放页（照 Yang 批的预览图）：每首歌海报全屏打底、压暗加深棕罩
 * （罩子柔和：上 55%、中 42%、下 80%，文字看得清又不亮），顶栏返回/正在播放/队列，
 * 上部当前歌词白色大字左对齐、下一句半透明，左下歌名/歌手（点进歌手页）+琥珀胶囊
 * 「专辑 名 ›」（点进专辑），爱心我喜欢一行，细进度条可拖，底部循环/上一首/
 * 中央琥珀大圆播放暂停/下一首/SQ 音质。警告/报错/获取地址状态不丢，显示在爱心行下方。
 * 点歌词区隐藏/显示底部控制（同浅色页习惯）。
 */
@Composable
private fun NightMobilePlayer(
    track: Track?,
    state: com.kitv.music.playback.PlaybackState,
    lyrics: List<com.kitv.music.playback.LyricLine>,
    activeLyric: Int,
    showTranslation: Boolean,
    isFavorite: Boolean,
    openingLink: String?,
    linkMessage: String?,
    onClose: () -> Unit,
    onQueue: () -> Unit,
    onToggleFav: () -> Unit,
    onSinger: () -> Unit,
    onAlbum: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenLyrics: () -> Unit = {},
    topInset: Boolean = true,
) {
    val controller = appContainer.playbackController
    val settings by appContainer.settingsStore.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var sliderFraction by remember { mutableStateOf<Float?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showQuality by remember { mutableStateOf(false) }
    val cream = Color(0xFFF3EAD9)
    val creamDim = Color(0xFFC9BBA3)
    val amber = AppColors.BrandPrimary

    Box(Modifier.fillMaxSize().background(AppColors.BgDeep)) {
        // 每首歌的海报全屏铺满（延伸到状态栏下）；歌曲没封面时自动兜底找专辑/歌手图，
        // 真找不到才退深棕渐变。切歌换海报（rememberPosterUrl 按歌 id 重新解析）。
        val posterUrl = rememberPosterUrl(track, large = true)
        if (!posterUrl.isNullOrEmpty()) {
            NightPosterBackground(posterUrl)
        } else {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(Color(0xFF2B1E10), Color(0xFF1B130C))),
                ),
            )
        }
        // 文字可读罩：顶栏处稍压、中间透出海报、底部压暗托住歌名和控制栏。
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color(0xFF1B130C).copy(alpha = 0.38f),
                    0.28f to Color(0xFF1B130C).copy(alpha = 0.10f),
                    0.58f to Color(0xFF1B130C).copy(alpha = 0.42f),
                    1f to Color(0xFF140D07).copy(alpha = 0.88f),
                ),
            ),
        )

        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .then(if (topInset) Modifier.statusBarsPadding() else Modifier)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = cream)
                }
                Text(
                    "正在播放",
                    fontSize = 15.sp,
                    color = cream,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onQueue) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列", tint = cream)
                }
            }

            Spacer(Modifier.height(16.dp))
            // 歌词多行（Yang 2026-12-22）：当前句白色大字居中（垂直）、上下小字
            // 半透明跟着滚，点歌词进全屏歌词页；隐藏控制时 weight 撑满下半屏，
            // 不再只剩两句+大片空白。点海报空白处仍可隐藏/显示控制（歌词行点按
            // 进全屏，滑动照常滚歌词）。
            MultiLineLyrics(
                lyrics = lyrics,
                activeLyric = activeLyric,
                showTranslation = showTranslation,
                resolving = state.resolving,
                activeColor = Color.White,
                idleColor = creamDim,
                accentColor = amber,
                alignCenter = false,
                activeSp = 27,
                idleSp = 16,
                // 歌词区上中部固定高（Yang 2026-12-22：原来 weight 撑满、当前句
                // 在下半屏）；控制隐藏时仍撑满。留白把歌名控制压到底部。
                modifier = Modifier.fillMaxWidth()
                    .then(if (controlsVisible) Modifier.height(300.dp) else Modifier.weight(1f)),
                onClick = onOpenLyrics,
            )
            if (controlsVisible) Spacer(Modifier.weight(1f))

            AnimatedVisibility(visible = controlsVisible) {
                Column {
                    Text(
                        track?.name ?: "还没放歌",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val singerName = track?.let { primarySingerName(it.singer) }.orEmpty()
                        val albumName = track?.let { validAlbumName(it.albumName) }
                        if (singerName.isNotEmpty()) {
                            Text(
                                "$singerName ›",
                                fontSize = 16.sp,
                                color = cream,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clickable(onClick = onSinger)
                                    .padding(vertical = 6.dp),
                            )
                        } else {
                            Text(
                                track?.singer ?: "去首页点一首歌开始听",
                                fontSize = 16.sp,
                                color = creamDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (albumName != null) {
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(amber.copy(alpha = 0.18f))
                                    .border(1.dp, amber.copy(alpha = 0.55f), RoundedCornerShape(50))
                                    .clickable(onClick = onAlbum)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    "专辑 $albumName ›",
                                    fontSize = 13.sp,
                                    color = amber,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onToggleFav, enabled = track != null) {
                            Icon(
                                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "我喜欢",
                                tint = if (isFavorite) amber else creamDim,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                        Text("我喜欢", fontSize = 14.sp, color = if (isFavorite) amber else creamDim)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onQueue) {
                            Icon(
                                Icons.Filled.QueueMusic,
                                contentDescription = "播放队列",
                                tint = cream,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    // 状态行：报错/警告/正在打开不丢（获取地址已在歌词区提示时这里不重复）。
                    val statusText = state.error ?: state.warning
                    when {
                        statusText != null -> Text(
                            statusText,
                            fontSize = 12.sp,
                            color = if (state.error != null) AppColors.Danger else amber,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        openingLink != null -> Text(
                            "正在打开${openingLink}…", fontSize = 12.sp, color = creamDim,
                        )
                        linkMessage != null -> Text(linkMessage, fontSize = 12.sp, color = creamDim)
                        state.resolving && lyrics.isNotEmpty() -> Text(
                            "正在获取播放地址…", fontSize = 12.sp, color = creamDim,
                        )
                    }

                    // 细进度条：已播琥珀、未播半透明米白，时间在两端下方（照预览图）。
                    val duration = state.durationMs
                    val fraction = if (duration > 0) {
                        (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                    } else 0f
                    Slider(
                        value = sliderFraction ?: fraction,
                        onValueChange = { sliderFraction = it },
                        onValueChangeFinished = {
                            sliderFraction?.let { onSeek((it * duration).toLong()) }
                            sliderFraction = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = amber,
                            activeTrackColor = amber,
                            inactiveTrackColor = cream.copy(alpha = 0.30f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatMs(state.positionMs), fontSize = 12.sp, color = creamDim)
                        Text(formatMs(duration), fontSize = 12.sp, color = creamDim)
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val modeIcon = when {
                            state.shuffle -> Icons.Filled.Shuffle
                            state.repeatMode == RepeatMode.ONE -> Icons.Filled.RepeatOne
                            else -> Icons.Filled.Repeat
                        }
                        IconButton(onClick = {
                            // 循环 → 单曲 → 随机 → 循环（同电视播放页规则）。
                            when {
                                state.repeatMode == RepeatMode.ALL && !state.shuffle ->
                                    controller.setRepeatMode(RepeatMode.ONE)
                                state.repeatMode == RepeatMode.ONE && !state.shuffle -> {
                                    controller.setRepeatMode(RepeatMode.ALL)
                                    if (!state.shuffle) controller.toggleShuffle()
                                }
                                else -> {
                                    controller.setRepeatMode(RepeatMode.ALL)
                                    if (state.shuffle) controller.toggleShuffle()
                                }
                            }
                        }) {
                            Icon(
                                modeIcon,
                                contentDescription = "播放模式",
                                tint = cream,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        IconButton(onClick = onPrev) {
                            Icon(
                                Icons.Filled.SkipPrevious,
                                contentDescription = "上一首",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        IconButton(
                            onClick = onTogglePlay,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(amber),
                        ) {
                            Icon(
                                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (state.isPlaying) "暂停" else "播放",
                                tint = AppColors.OnAccent,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        IconButton(onClick = onNext) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = "下一首",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, amber.copy(alpha = 0.7f), RoundedCornerShape(50))
                                .clickable { showQuality = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                (state.quality ?: settings.preferredQuality).badgeLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = amber,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuality) {
        Dialog(onDismissRequest = { showQuality = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppColors.BgPanel)
                    .padding(16.dp),
            ) {
                Text(
                    "播放音质",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Quality.orderedHighToLow.reversed().forEach { q ->
                    val active = q == settings.preferredQuality
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showQuality = false
                                scope.launch {
                                    appContainer.settingsStore.update { it.copy(preferredQuality = q) }
                                    controller.applyQuality(q)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            q.displayName,
                            fontSize = 15.sp,
                            color = if (active) amber else AppColors.TextPrimary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (active) Text("✓", color = amber, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}


/**
 * 深蓝青播放页（Yang 2026-12-22 定版 C 版圆角卡加光晕）：深蓝底 #0F1B2D，
 * 海报圆角卡居中完整显示不裁人，卡后青蓝+海报模糊光晕扩散；歌词当前句大字+
 * 下一句小字在卡下左对齐，歌名歌手左下带专辑胶囊，爱心我喜欢，细进度条青蓝，
 * 底部循环/上一首/大圆播放/下一首/SQ。顶栏 K 带音符 logo 无框直接放。
 * 海报走兜底链+统一 800 大图，切歌换海报，没海报退深蓝渐变+logo。
 * 点海报/歌词区隐藏/显示底部控制（同其它两套习惯）。
 */
@Composable
private fun DeepBlueMobilePlayer(
    track: Track?,
    state: com.kitv.music.playback.PlaybackState,
    lyrics: List<com.kitv.music.playback.LyricLine>,
    activeLyric: Int,
    showTranslation: Boolean,
    isFavorite: Boolean,
    openingLink: String?,
    linkMessage: String?,
    onClose: () -> Unit,
    onQueue: () -> Unit,
    onToggleFav: () -> Unit,
    onSinger: () -> Unit,
    onAlbum: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onOpenLyrics: () -> Unit = {},
    topInset: Boolean = true,
) {
    val controller = appContainer.playbackController
    val settings by appContainer.settingsStore.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var sliderFraction by remember { mutableStateOf<Float?>(null) }
    var controlsVisible by remember { mutableStateOf(true) }
    var showQuality by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val ink = Color(0xFFF2F7FA)
    val inkDim = Color(0xFFB9CBDB)
    val cyan = AppColors.BrandPrimary
    val posterUrl = rememberPosterUrl(track, large = true)

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF12233A), Color(0xFF0F1B2D), Color(0xFF0A1420))),
        ),
    ) {
        // 底色模糊全屏（Yang 2026-12-22，手机电视同版）：当前海报同图高斯模糊
        // 压暗加深蓝罩铺满边到边，海报卡/歌词浮在上面；切歌跟着换，没海报
        // 退上面的深蓝渐变。罩子别太透（0.62~0.86），文字看得清。
        if (!posterUrl.isNullOrEmpty()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(posterUrl)
                    .transformations(BlurTransformation(context, radius = 25f, sampling = 4f))
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color(0xFF0F1B2D).copy(alpha = 0.68f),
                        0.5f to Color(0xFF0F1B2D).copy(alpha = 0.62f),
                        1f to Color(0xFF0A1420).copy(alpha = 0.86f),
                    ),
                ),
            )
        }
        // 整页高度按真实屏高分配（Yang 2026-12-22 视频：海报330+歌词200
        // 固定高把进度条和播放键挤出屏幕外）。先给顶栏和底部控制栏留位，
        // 剩余高度再分给海报卡和歌词区，小屏/大屏/平板竖横都不溢出。
        BoxWithConstraints(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 640.dp)
                .fillMaxSize()
                .then(if (topInset) Modifier.statusBarsPadding() else Modifier)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp),
        ) {
            val availH = maxHeight
            // 底部区：歌名+歌手专辑+我喜欢+状态行+进度+时间+控制栏+底边距。
            val bottomReserve = 316.dp
            val topReserve = 58.dp
            val flexH = (availH - topReserve - bottomReserve - 14.dp).coerceAtLeast(180.dp)
            val posterH = if (controlsVisible) {
                (flexH * 0.58f).coerceIn(140.dp, 330.dp)
            } else {
                minOf(300.dp, availH * 0.42f)
            }
            val lyricsH = (flexH - posterH).coerceAtLeast(84.dp)
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = ink)
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 顶栏 logo 恢复以前的音符K（Yang 2026-12-22 定），无框直接放。
                    Image(
                        painter = painterResource(R.drawable.logo_k_note),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("KITV音乐 · 正在播放", fontSize = 15.sp, color = ink)
                }
                IconButton(onClick = onQueue) {
                    Icon(Icons.Filled.QueueMusic, contentDescription = "播放队列", tint = ink)
                }
            }

            // 海报圆角卡 + 光晕：控制显示时占剩余高度；控制隐藏时海报收成固定高，
            // 歌词区 weight 撑满下半屏多行显示，不留大片空白（Yang 2026-12-22）。
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
                    // 海报区固定高不再 weight 撑满（Yang 2026-12-22：原来把歌词
                    // 顶到贴着底部控制栏），歌词紧跟海报下方上中部。
                    .height(posterH)
                    .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { controlsVisible = !controlsVisible },
                contentAlignment = Alignment.Center,
            ) {
                // 海报卡缩小（Yang 2026-12-22）：约屏宽 66% 居中（上限 400dp，
                // 平板也不过大），给多行歌词留空间；底色模糊全屏不变。
                val cardSize = minOf(maxWidth * 0.66f, maxHeight, 400.dp)
                // 光晕层：海报同图模糊放大 + 青蓝径向光，卡后扩散。
                if (!posterUrl.isNullOrEmpty()) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(posterUrl)
                            .transformations(BlurTransformation(context, radius = 25f, sampling = 4f))
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        modifier = Modifier
                            .requiredSize(cardSize * 1.18f)
                            .clip(RoundedCornerShape(36.dp))
                            .graphicsLayer { alpha = 0.55f },
                        contentScale = ContentScale.Crop,
                    )
                }
                Box(
                    Modifier
                        .requiredSize(cardSize * 1.25f)
                        .background(
                            Brush.radialGradient(
                                listOf(cyan.copy(alpha = 0.30f), Color.Transparent),
                            ),
                        ),
                )
                // 海报卡：完整显示不裁人（方图整张进方卡），青蓝细边。
                Box(
                    modifier = Modifier
                        .size(cardSize)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.verticalGradient(listOf(Color(0xFF1A2C44), Color(0xFF0F1B2D))),
                        )
                        .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!posterUrl.isNullOrEmpty()) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(posterUrl)
                                .crossfade(true)
                                .build(),
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Image(
                            painter = painterResource(R.drawable.logo_k_note),
                            contentDescription = null,
                            modifier = Modifier.size(96.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            // 歌词多行：当前句大字居中（垂直）、上下小字半透明跟着滚，点进全屏
            // 歌词页；控制隐藏时撑满剩余空间。点海报仍隐藏/显示控制。
            MultiLineLyrics(
                lyrics = lyrics,
                activeLyric = activeLyric,
                showTranslation = showTranslation,
                resolving = state.resolving,
                activeColor = Color.White,
                idleColor = inkDim,
                accentColor = cyan,
                alignCenter = false,
                activeSp = 24,
                idleSp = 15,
                modifier = Modifier.fillMaxWidth()
                    .then(if (controlsVisible) Modifier.height(lyricsH) else Modifier.weight(1f)),
                onClick = onOpenLyrics,
            )
            if (controlsVisible) Spacer(Modifier.weight(1f))

            AnimatedVisibility(visible = controlsVisible) {
                Column {
                    Text(
                        track?.name ?: "还没放歌",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val singerName = track?.let { primarySingerName(it.singer) }.orEmpty()
                        val albumName = track?.let { validAlbumName(it.albumName) }
                        if (singerName.isNotEmpty()) {
                            Text(
                                "$singerName ›",
                                fontSize = 16.sp,
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .clickable(onClick = onSinger)
                                    .padding(vertical = 6.dp),
                            )
                        } else {
                            Text(
                                track?.singer ?: "去首页点一首歌开始听",
                                fontSize = 16.sp,
                                color = inkDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (albumName != null) {
                            Spacer(Modifier.width(10.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(cyan.copy(alpha = 0.14f))
                                    .border(1.dp, cyan.copy(alpha = 0.55f), RoundedCornerShape(50))
                                    .clickable(onClick = onAlbum)
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                            ) {
                                Text(
                                    "专辑 $albumName ›",
                                    fontSize = 13.sp,
                                    color = cyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onToggleFav, enabled = track != null) {
                            Icon(
                                if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                contentDescription = "我喜欢",
                                tint = if (isFavorite) cyan else inkDim,
                                modifier = Modifier.size(25.dp),
                            )
                        }
                        Text("我喜欢", fontSize = 14.sp, color = if (isFavorite) cyan else inkDim)
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = onQueue) {
                            Icon(
                                Icons.Filled.QueueMusic,
                                contentDescription = "播放队列",
                                tint = ink,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }

                    val statusText = state.error ?: state.warning
                    when {
                        statusText != null -> Text(
                            statusText,
                            fontSize = 12.sp,
                            color = if (state.error != null) AppColors.Danger else cyan,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        openingLink != null -> Text(
                            "正在打开${openingLink}…", fontSize = 12.sp, color = inkDim,
                        )
                        linkMessage != null -> Text(linkMessage, fontSize = 12.sp, color = inkDim)
                        state.resolving && lyrics.isNotEmpty() -> Text(
                            "正在获取播放地址…", fontSize = 12.sp, color = inkDim,
                        )
                    }

                    val duration = state.durationMs
                    val fraction = if (duration > 0) {
                        (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
                    } else 0f
                    Slider(
                        value = sliderFraction ?: fraction,
                        onValueChange = { sliderFraction = it },
                        onValueChangeFinished = {
                            sliderFraction?.let { onSeek((it * duration).toLong()) }
                            sliderFraction = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = SliderDefaults.colors(
                            thumbColor = cyan,
                            activeTrackColor = cyan,
                            inactiveTrackColor = ink.copy(alpha = 0.30f),
                        ),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(formatMs(state.positionMs), fontSize = 12.sp, color = inkDim)
                        Text(formatMs(duration), fontSize = 12.sp, color = inkDim)
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val modeIcon = when {
                            state.shuffle -> Icons.Filled.Shuffle
                            state.repeatMode == RepeatMode.ONE -> Icons.Filled.RepeatOne
                            else -> Icons.Filled.Repeat
                        }
                        IconButton(onClick = {
                            when {
                                state.repeatMode == RepeatMode.ALL && !state.shuffle ->
                                    controller.setRepeatMode(RepeatMode.ONE)
                                state.repeatMode == RepeatMode.ONE && !state.shuffle -> {
                                    controller.setRepeatMode(RepeatMode.ALL)
                                    if (!state.shuffle) controller.toggleShuffle()
                                }
                                else -> {
                                    controller.setRepeatMode(RepeatMode.ALL)
                                    if (state.shuffle) controller.toggleShuffle()
                                }
                            }
                        }) {
                            Icon(
                                modeIcon,
                                contentDescription = "播放模式",
                                tint = ink,
                                modifier = Modifier.size(26.dp),
                            )
                        }
                        IconButton(onClick = onPrev) {
                            Icon(
                                Icons.Filled.SkipPrevious,
                                contentDescription = "上一首",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        IconButton(
                            onClick = onTogglePlay,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(cyan),
                        ) {
                            Icon(
                                if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (state.isPlaying) "暂停" else "播放",
                                tint = AppColors.OnAccent,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        IconButton(onClick = onNext) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = "下一首",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .border(1.dp, cyan.copy(alpha = 0.7f), RoundedCornerShape(50))
                                .clickable { showQuality = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                (state.quality ?: settings.preferredQuality).badgeLabel,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = cyan,
                            )
                        }
                    }
                }
            }
        }
        }
    }

    if (showQuality) {
        Dialog(onDismissRequest = { showQuality = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(AppColors.BgPanel)
                    .padding(16.dp),
            ) {
                Text(
                    "播放音质",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = AppColors.TextPrimary,
                )
                Spacer(Modifier.height(8.dp))
                Quality.orderedHighToLow.reversed().forEach { q ->
                    val active = q == settings.preferredQuality
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                showQuality = false
                                scope.launch {
                                    appContainer.settingsStore.update { it.copy(preferredQuality = q) }
                                    controller.applyQuality(q)
                                }
                            }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            q.displayName,
                            fontSize = 15.sp,
                            color = if (active) cyan else AppColors.TextPrimary,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (active) Text("✓", color = cyan, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/** 底栏文字入口（方案一）：浅灰标签 + 灰色名字 + ›，名字太长省略号截断。 */
@Composable
private fun BottomLinkEntry(
    label: String,
    name: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontSize = 12.sp, color = AppColors.TextMuted, maxLines = 1)
        Spacer(Modifier.width(4.dp))
        Text(
            name,
            fontSize = 13.sp,
            color = AppColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(" ›", fontSize = 13.sp, color = AppColors.TextMuted, maxLines = 1)
    }
}

/** 多歌手时取第一个歌手作为底栏入口和歌手页目标。 */
private fun primarySingerName(raw: String): String {
    val name = raw.split(
        Regex("""\s*/\s*|、|，|,|\s+feat\.?\s+|\s+ft\.?\s+""", RegexOption.IGNORE_CASE),
    ).firstOrNull()?.trim().orEmpty()
    return if (name == "未知歌手" || name == "未知") "" else name
}

private fun validAlbumName(raw: String?): String? {
    val name = raw?.trim().orEmpty()
    return name.takeIf { it.isNotEmpty() && it != "未知专辑" && it != "未知" }
}

/**
 * 当前歌曲模型没有通用歌手编号（酷我搜索结果在 extras 里带 artistId）。
 * 其余情况按歌手名精确搜索：先同源，查不到再四源一起查，只认名字完全对得上的，
 * 避免点进去是另一个同名/近名歌手。
 */
private suspend fun resolveArtistForTrack(track: Track): ArtistInfo? {
    val name = primarySingerName(track.singer)
    if (name.isEmpty()) return null
    if (track.source == SourceID.KW) {
        track.extras["artistId"]?.takeIf { it.isNotBlank() }?.let { artistId ->
            return ArtistInfo(source = SourceID.KW, id = artistId, name = name)
        }
    }
    fun exact(list: List<ArtistInfo>): ArtistInfo? = list
        .filter { it.name.trim().equals(name, ignoreCase = true) }
        .sortedWith(compareBy<ArtistInfo> { if (it.source == track.source) 0 else 1 }
            .thenBy { if (it.picURL.isNullOrBlank()) 1 else 0 })
        .firstOrNull()
    if (track.source in listOf(SourceID.TX, SourceID.KG, SourceID.KW, SourceID.WY)) {
        exact(appContainer.artists.searchArtists(name, track.source))?.let { return it }
    }
    return exact(appContainer.artists.searchArtists(name, null))
}

/**
 * 专辑入口：歌曲自带 albumName / albumId（QQ 详情键优先 extras.albumMid），
 * QQ / 酷狗 / 酷我可直接进现有专辑详情。网易详情常被验证码挡、咪咕没有详情接口、
 * 或歌曲缺专辑编号时，先按「歌手 + 专辑名」搜索并按专辑聚合，拿聚合曲目兜底；
 * 搜不到也至少把当前歌放进 fallbackTracks，不进空页。
 */
private suspend fun resolveAlbumForTrack(track: Track): AlbumInfo? {
    val albumName = validAlbumName(track.albumName) ?: return null
    val singerName = primarySingerName(track.singer).ifEmpty { track.singer }
    val albumId = track.albumId?.takeIf { it.isNotBlank() }
    val detailKey = when (track.source) {
        SourceID.TX -> track.extras["albumMid"]?.takeIf { it.isNotBlank() } ?: albumId ?: albumName
        else -> albumId ?: albumName
    }
    val base = AlbumInfo(
        source = track.source,
        id = albumId ?: albumName,
        name = albumName,
        singer = track.singer,
        picURL = track.picURL,
        detailKey = detailKey,
        fallbackTracks = listOf(track),
    )
    val needsSearch = track.source == SourceID.WY || track.source == SourceID.MG ||
        track.source == SourceID.LOCAL || albumId == null ||
        (track.source == SourceID.TX && track.extras["albumMid"].isNullOrBlank())
    if (!needsSearch) return base
    val searched = runCatching {
        appContainer.catalogs.searchAll("$singerName $albumName")
    }.getOrDefault(emptyList())
    val group = groupAlbums(searched)
        .filter { it.name.trim().equals(albumName, ignoreCase = true) }
        .filter {
            val groupSinger = primarySingerName(it.singer)
            groupSinger.equals(singerName, ignoreCase = true) ||
                it.singer.contains(singerName, ignoreCase = true) ||
                singerName.contains(groupSinger, ignoreCase = true)
        }
        .sortedWith(compareByDescending<com.kitv.music.ui.components.AlbumGroup> { it.source == track.source }
            .thenByDescending { it.tracks.size })
        .firstOrNull() ?: return base
    val info = group.toAlbumInfo()
    val fallback = if (group.source == track.source) {
        (listOf(track) + info.fallbackTracks).distinctBy { it.id }
    } else {
        info.fallbackTracks
    }
    return info.copy(
        picURL = info.picURL ?: track.picURL,
        fallbackTracks = fallback,
    )
}

@Composable
private fun QueueDialog(onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state by appContainer.playbackController.state.collectAsState()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(AppColors.BgPanel)
                .padding(16.dp),
        ) {
            Text("播放队列（${state.queue.size} 首）", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = AppColors.TextPrimary)
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().height(360.dp)) {
                itemsIndexed(state.queue) { i, track ->
                    TrackRowMobile(
                        track = track,
                        index = i,
                        showCover = false,
                        isPlaying = i == state.index,
                        onClick = { onPick(i) },
                    )
                }
            }
        }
    }
}

/**
 * 夜视海报背景（Yang 2026-12-22 定版：照参考图全屏沉浸，海报铺满边到边含顶栏，
 * 人物在上部完整可见，歌词上部左对齐，色调深棕琥珀金温和）。
 * 方海报不能整张 Crop 按屏幕高度放大（800 图放大 3 倍、左右只剩中间约 45%，
 * 《宽容》只剩袖子）。做法：清晰海报放大到屏宽约 1.3 倍、锚顶居中，
 * 左右各裁约 11%，人物主体保留、放大倍数压到约 1.75 倍（800 图）；
 * 下部同图模糊压暗延伸铺满全屏，清晰层下边缘渐变融进暗底。
 * 平板横屏整屏海报：清晰层不超过屏高 1.15 倍居中、两侧同图模糊延伸补满，人物完整；内容限宽居中在上层保留。
 */
@Composable
private fun NightPosterBackground(posterUrl: String) {
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // 底层：同图模糊延伸，边到边全屏（含顶栏）。
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(posterUrl)
                .transformations(BlurTransformation(context, radius = 25f, sampling = 4f))
                .crossfade(true)
                .build(),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(Modifier.fillMaxSize().background(Color(0xFF1B130C).copy(alpha = 0.48f)))
        // 上层：清晰海报 1.3 倍屏宽锚顶居中，少裁保人物；平板按屏高封顶。
        val posterSize = minOf(maxWidth * 1.3f, maxHeight * 1.15f).coerceAtLeast(minOf(maxWidth, maxHeight))
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .requiredSize(posterSize),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(posterUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
            // 下边缘渐变融进模糊暗底，不要硬边；上部不罩，人物清楚。
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0.55f to Color.Transparent,
                            0.85f to Color(0xFF1B130C).copy(alpha = 0.55f),
                            1f to Color(0xFF1B130C).copy(alpha = 0.94f),
                        ),
                    ),
            )
        }
    }
}

/**
 * 多行歌词（Yang 2026-12-22：夜视只显示当前句+下一句，隐藏控制后下半屏全空）。
 * 三套主题共用：当前句大字居中（垂直居中在歌词区中间），上下各几句小字半透明，
 * 跟着播放/拖进度/切歌滚动对齐（activeLyric 变就滚到中间）；点歌词进全屏歌词页。
 * 没歌词/正在获取时给兜底提示，不留空白。平板同套（宽度由调用方限）。
 */
@Composable
private fun MultiLineLyrics(
    lyrics: List<com.kitv.music.playback.LyricLine>,
    activeLyric: Int,
    showTranslation: Boolean,
    resolving: Boolean,
    activeColor: Color,
    idleColor: Color,
    accentColor: Color,
    alignCenter: Boolean,
    activeSp: Int = 24,
    idleSp: Int = 15,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    if (lyrics.isEmpty()) {
        Box(
            modifier.clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { onClick() },
            contentAlignment = if (alignCenter) Alignment.Center else Alignment.CenterStart,
        ) {
            if (resolving) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = accentColor, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("正在获取播放地址…", color = idleColor, fontSize = 14.sp)
                }
            } else {
                Text("暂无歌词", color = idleColor, fontSize = 15.sp)
            }
        }
        return
    }
    val listState = rememberLazyListState()
    // 当前句滚到歌词区垂直中间：切歌（lyrics 换）、拖进度（active 跳变）都对齐。
    LaunchedEffect(activeLyric, lyrics) {
        val target = activeLyric.coerceAtLeast(0)
        val viewport = listState.layoutInfo.viewportSize.height
        val offset = if (viewport > 0) -(viewport / 2) + 48 else -160
        runCatching { listState.animateScrollToItem(target, scrollOffset = offset) }
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        horizontalAlignment = if (alignCenter) Alignment.CenterHorizontally else Alignment.Start,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 120.dp),
    ) {
        itemsIndexed(lyrics, key = { i, line -> "$i-${line.time}" }) { i, line ->
            val active = i == activeLyric
            val distance = if (activeLyric >= 0) kotlin.math.abs(i - activeLyric) else 0
            val alpha = if (active) 1f else (1f - distance * 0.16f).coerceAtLeast(0.35f)
            Column(
                horizontalAlignment = if (alignCenter) Alignment.CenterHorizontally else Alignment.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { onClick() }
                    .padding(vertical = 6.dp)
                    .graphicsLayer { this.alpha = alpha },
            ) {
                Text(
                    line.text,
                    color = if (active) activeColor else idleColor,
                    fontSize = if (active) activeSp.sp else idleSp.sp,
                    lineHeight = ((if (active) activeSp else idleSp) * 1.35f).sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    textAlign = if (alignCenter) TextAlign.Center else TextAlign.Start,
                )
                if (showTranslation && !line.translation.isNullOrEmpty()) {
                    Text(
                        line.translation,
                        color = if (active) activeColor.copy(alpha = 0.75f) else idleColor,
                        fontSize = 13.sp,
                        textAlign = if (alignCenter) TextAlign.Center else TextAlign.Start,
                    )
                }
            }
        }
    }
}

/**
 * 全屏歌词页（Yang 2026-12-22）：点播放页歌词进来，整首滚动、当前句高亮居中，
 * 点任意一句跳到那句播放（留在本页），返回回播放页。三套主题颜色跟随
 * （BgDeep 底 + BrandBright 当前句），平板限宽居中。没歌词给兜底。
 */
@Composable
private fun FullscreenLyrics(
    track: Track?,
    lyrics: List<com.kitv.music.playback.LyricLine>,
    activeLyric: Int,
    showTranslation: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    topInset: Boolean,
    onSeek: (Long) -> Unit,
    onTogglePlay: () -> Unit,
    onBack: () -> Unit,
) {
    androidx.activity.compose.BackHandler { onBack() }
    val listState = rememberLazyListState()
    LaunchedEffect(activeLyric, lyrics) {
        val target = activeLyric.coerceAtLeast(0)
        val viewport = listState.layoutInfo.viewportSize.height
        val offset = if (viewport > 0) -(viewport / 2) + 56 else -240
        runCatching { listState.animateScrollToItem(target, scrollOffset = offset) }
    }
    Box(Modifier.fillMaxSize().background(AppColors.BgDeep)) {
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .then(if (topInset) Modifier.statusBarsPadding() else Modifier)
                .navigationBarsPadding()
                .padding(horizontal = 28.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = AppColors.TextPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        track?.name ?: "还没放歌",
                        fontSize = 18.sp, fontWeight = FontWeight.Bold,
                        color = AppColors.TextPrimary, maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        track?.singer ?: "",
                        fontSize = 13.sp, color = AppColors.TextSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (lyrics.isEmpty()) {
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Text("暂无歌词", color = AppColors.TextMuted, fontSize = 16.sp)
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 220.dp),
                ) {
                    itemsIndexed(lyrics, key = { i, line -> "$i-${line.time}" }) { i, line ->
                        val active = i == activeLyric
                        val distance = if (activeLyric >= 0) kotlin.math.abs(i - activeLyric) else 0
                        val alpha = if (active) 1f else (1f - distance * 0.14f).coerceAtLeast(0.35f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSeek((line.time * 1000).toLong()) }
                                .padding(vertical = 9.dp)
                                .graphicsLayer { this.alpha = alpha },
                        ) {
                            Text(
                                line.text,
                                color = if (active) AppColors.BrandBright else AppColors.TextSecondary,
                                fontSize = if (active) 26.sp else 17.sp,
                                lineHeight = if (active) 36.sp else 25.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                            )
                            if (showTranslation && !line.translation.isNullOrEmpty()) {
                                Text(
                                    line.translation,
                                    color = AppColors.TextMuted,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 22.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(formatMs(positionMs), fontSize = 13.sp, color = AppColors.TextSecondary)
                Spacer(Modifier.width(18.dp))
                IconButton(
                    onClick = onTogglePlay,
                    modifier = Modifier.size(60.dp).clip(CircleShape).background(AppColors.BrandPrimary),
                ) {
                    Icon(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "暂停" else "播放",
                        tint = AppColors.OnAccent,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(Modifier.width(18.dp))
                Text(formatMs(durationMs), fontSize = 13.sp, color = AppColors.TextSecondary)
            }
        }
    }
}
