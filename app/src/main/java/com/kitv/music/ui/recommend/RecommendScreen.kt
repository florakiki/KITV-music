package com.kitv.music.ui.recommend

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.kitv.music.ui.NavSection
import com.kitv.music.ui.appContainer
import com.kitv.music.ui.playList
import com.kitv.music.ui.components.Artwork
import com.kitv.music.ui.components.rememberOverlayFocusRestore
import com.kitv.music.ui.components.TvFocusable
import com.kitv.music.ui.components.TvPill
import com.kitv.music.ui.theme.AppColors

// 歌手榜更新周期标签：酷狗 mobilecdn singer/list 与网易 /api/artist/list 都只有一份
// 热榜，不分日榜/周榜，也没有固定更新周期（App 每次进推荐页先显示缓存、后台再拉新）。
// 所以“每周更新”/“每月更新”都不能直接写——待 Yang 定，定好后把下面改成对应文案即可。
// （不要写“热门榜”——Yang 要的是周期，不是榜名。）
private val SINGER_CYCLE_LABEL: String? = null

@Composable
fun RecommendScreen(
  onNavigate: (NavSection) -> Unit,
  onOpenPlayer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  // 2026-11-27（Yang 定）：左边正在播的大面板撤掉——顶栏右上角发光胶囊已经有正在播
  // 的歌了，左边重复。首页只剩推荐网格，全宽 7 列；焦点表和网格滚动状态还提在这一层，
  // 网格初始焦点和浮层关掉后的恢复走同一张表。
  val restore = rememberOverlayFocusRestore()
  val gridState = rememberLazyGridState()
  RecommendGrid(
    onNavigate = onNavigate,
    onOpenPlayer = onOpenPlayer,
    restore = restore,
    gridState = gridState,
    modifier = modifier.fillMaxSize(),
  )
}


// ============== 右侧推荐网格（保持完全一致） =====================================================

private data class DetailView(val title: String, val subtitle: String?, val tracks: List<com.kitv.music.data.model.Track>)

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun RecommendGrid(
  onNavigate: (NavSection) -> Unit,
  onOpenPlayer: () -> Unit,
  restore: com.kitv.music.ui.components.OverlayFocusRestore,
  gridState: LazyGridState,
  modifier: Modifier = Modifier,
) {
  val settings by appContainer.settingsStore.settings.collectAsState()
  val home by appContainer.homeStore.state.collectAsState()
  val scope = androidx.compose.runtime.rememberCoroutineScope()
  var detail by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<DetailView?>(null) }
  var loadingDetail by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
  // 歌手浏览页（地区 tab + 圆形头像网格）与歌手页浮层的状态。
  var browseSingers by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
  var openArtist by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<com.kitv.music.source.catalog.ArtistInfo?>(null) }
  var hotSingers by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<com.kitv.music.source.catalog.ArtistInfo>>(emptyList()) }
  // 混排海报行实时数据：refreshTick 每次打开推荐页 +1，触发猜你喜欢 / 榜单封面 /
  // 专辑卡重拉；boardCovers / albumCard 拉不到时保留上次的，不空白。
  var refreshTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(0) }
  var boardCovers by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Map<String, String>>(emptyMap()) }
  var albumCard by androidx.compose.runtime.remember {
    androidx.compose.runtime.mutableStateOf<Pair<com.kitv.music.source.catalog.AlbumInfo, List<com.kitv.music.data.model.Track>>?>(null)
  }
  // 首页“歌手”区只放前 12 个热门歌手预览，点“查看全部”进浏览页再按地区拉。
  androidx.compose.runtime.LaunchedEffect(refreshTick) {
    val got = runCatching {
      appContainer.artists.hotSingers(com.kitv.music.source.catalog.SingerRegion.ALL, 12)
    }.getOrDefault(emptyList())
    if (got.isNotEmpty()) hotSingers = got
  }
  // 榜单海报封面：进页面实时拉各源榜单当前封面，拉空保留上次的。
  androidx.compose.runtime.LaunchedEffect(refreshTick, settings.homeSources) {
    val got = runCatching {
      fetchMixedBoardCovers(appContainer.boards, settings.homeSources)
    }.getOrDefault(emptyMap())
    if (got.isNotEmpty()) boardCovers = got
  }
  // 专辑推荐卡：热门歌手（优先酷狗）第一张专辑，曲目预拉好点进去直接是专辑歌单。
  androidx.compose.runtime.LaunchedEffect(hotSingers, refreshTick) {
    val singer = hotSingers.firstOrNull { it.source == com.kitv.music.data.model.SourceID.KG }
      ?: hotSingers.firstOrNull() ?: return@LaunchedEffect
    val album = runCatching {
      appContainer.artists.fetchArtistAlbumsPage(singer, 0).items
        .firstOrNull { !it.picURL.isNullOrBlank() }
    }.getOrNull() ?: return@LaunchedEffect
    val tracks = runCatching { appContainer.artists.fetchAlbumDetail(album) }
      .getOrDefault(emptyList())
      .ifEmpty { album.fallbackTracks }
    if (tracks.isNotEmpty()) albumCard = album to tracks
  }
  // 猜你喜欢：本机播放历史 + 收藏推（见 GuessYouLike.kt），没历史时热门榜兜底。
  // 只读 libraryStore 的 StateFlow，不改它；历史 / 收藏 / 启用的音源一变就重算。
  val history by appContainer.libraryStore.history.collectAsState()
  val loved by appContainer.libraryStore.love.collectAsState()
  var guessTracks by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<List<com.kitv.music.data.model.Track>>(emptyList()) }
  androidx.compose.runtime.LaunchedEffect(history, loved, settings.homeSources, refreshTick) {
    val got = runCatching {
      buildGuessYouLike(appContainer.catalogs, appContainer.boards, settings.homeSources, history.tracks, loved.tracks)
    }.getOrDefault(emptyList())
    if (got.isNotEmpty()) guessTracks = got
  }
  // 进浮层之前记住点的那张卡片，出来时焦点回到那张卡片上（不是回首页）：浮层关掉时
  // 焦点是被整个清空的，不记就回不到点下去的位置。
  // restore 是 RecommendScreen 传下来的、左右两块共用的那张表（面板按右回网格也走它）。
  var detailEntryKey by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
  var artistEntryKey by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
  var browseEntryKey by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
  androidx.compose.runtime.LaunchedEffect(detail) { if (detail == null) restore.restoreTo(detailEntryKey) }
  // 从歌手浏览页点歌手进的歌手页，关掉时由浏览页自己把焦点送回浏览页里的那张卡片，
  // 推荐页这层不抢（不然两边同时抢，焦点可能落在被盖住的推荐页卡片上）。
  var artistFromBrowse by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
  androidx.compose.runtime.LaunchedEffect(openArtist) {
    if (openArtist == null && !artistFromBrowse) restore.restoreTo(artistEntryKey)
  }
  androidx.compose.runtime.LaunchedEffect(browseSingers) { if (!browseSingers) restore.restoreTo(browseEntryKey) }
  // 首页打开时焦点落在最上面那张卡片上（现在是歌手区第一张，没有时是每日30首第一首，
  // 再没有是猜你喜欢第一首，最后是推荐歌单第一张）。歌手和每日30首都异步拉，等最上面
  // 那个到了再落，最多等约 3 秒；加载完了还没到（接口挂了）就按顺序落，不干等。
  // 有缓存冷启动时歌单 / 排行榜先画出来，焦点可能先落每日30首那张，等歌手到了按上能进，
  // 不强行抢焦点。
  // 数据是异步拉的，首张卡片可能还没排好版，重试到焦点真正落进网格里为止；焦点已经在
  // 网格里时就停，不把用户已移走的焦点拽回来。
  // 首张卡片的 FocusRequester 和“记住入口卡片”共用同一张表（restore.focuserFor），
  // 初始焦点和浮层关掉后的恢复落的是同一批卡片。首张卡片的 key 同时记到 restore.topCardKey
  // 上（Yang 定：落最顶上，不是落上次那张）。
  var gridFocused by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
  androidx.compose.runtime.LaunchedEffect(hotSingers, home, guessTracks) {
    if (gridFocused) return@LaunchedEffect
    var firstKey: String? = null
    // 歌手在最上面：先看它，到了直接落；没到就等每日30首（和原来一样最多约 3 秒）。
    // 两个都是异步到的，LaunchedEffect 的 key 里有 hotSingers / home，哪个先到都会重跑、
    // 重新算一次 firstKey，焦点落的是当时最上面那张。
    for (i in 0 until 50) {
      // 精选推荐第一排（Yang 2026-12-23）：初始焦点落精选第一张卡
      // （混排顺序猜你喜欢在每日30首前面），数据慢就多等一会，不落顶栏。
      if (guessTracks.isNotEmpty()) { firstKey = "mixed_GUESS"; break }
      val d = appContainer.homeStore.state.value.daily30
      if (d.isNotEmpty()) { firstKey = "mixed_DAILY30"; break }
      if (hotSingers.isNotEmpty()) {
        firstKey = "singer_${hotSingers[0].source.key}_${hotSingers[0].id}"
        break
      }
      if (!appContainer.homeStore.state.value.isLoading) break
      delay(100)
    }
    if (firstKey == null) {
      firstKey = when {
        guessTracks.isNotEmpty() -> "mixed_GUESS"
        home.heroes.isNotEmpty() -> "songlist_${home.heroes[0].songlist.source.key}_${home.heroes[0].songlist.id}"
        home.recommendations.isNotEmpty() -> "songlist_${home.recommendations[0].source.key}_${home.recommendations[0].id}"
        else -> null
      }
    }
    restore.topCardKey = firstKey
    // 猜你喜欢/每日30首没数据时精选第一张是新歌推荐等榜单卡，逐个试已挂上的
    // 第一张卡，冷启动焦点框必须落在精选第一排（Yang 2026-12-23）。
    val candidates = listOfNotNull(firstKey) + listOf(
      "mixed_GUESS", "mixed_DAILY30", "mixed_NEW", "mixed_PLAYLIST",
      "mixed_RISING", "mixed_SINGERS", "mixed_HOT",
    )
    for (attempt in 0 until 50) {
      if (gridFocused) break
      for (k in candidates) {
        if (restore.tryFocusSync(k)) { restore.topCardKey = k; break }
      }
      if (gridFocused) break
      delay(100)
    }
  }

  // 每次打开推荐页实时拉一遍（每日30首按天换、推荐歌单跟着源走）；
  // 拉不到时 HomeStore 保留上次数据 / 磁盘缓存垫底，不空白。
  androidx.compose.runtime.LaunchedEffect(Unit) {
    appContainer.homeStore.loadIfNeeded(settings.homeSources, force = true)
    refreshTick++
  }
  androidx.compose.runtime.LaunchedEffect(settings.homeSources) {
    appContainer.homeStore.loadIfNeeded(settings.homeSources)
  }

  fun openSonglist(info: com.kitv.music.data.model.SonglistInfo) {
    if (loadingDetail) return
    scope.launch {
      loadingDetail = true
      val svc = appContainer.songlists.serviceFor(info.source)
      val d = runCatching { svc?.fetchDetail(info) }.getOrNull()
      detail = DetailView(
        title = info.name,
        subtitle = info.author.takeIf { it.isNotBlank() },
        tracks = d?.tracks ?: emptyList(),
      )
      loadingDetail = false
    }
  }

  // 混排榜单卡点进去：现拉这个榜当前曲目，进详情浮层（和歌单卡同款）。
  fun openBoard(board: com.kitv.music.data.model.BoardInfo) {
    if (loadingDetail) return
    scope.launch {
      loadingDetail = true
      val tracks = runCatching {
        appContainer.boards.serviceFor(board.source)?.fetchTracks(board.bangid, 1)
      }.getOrNull().orEmpty()
      detail = DetailView(title = board.name, subtitle = null, tracks = tracks)
      loadingDetail = false
    }
  }

  // 海报一排 7 个（Yang 2026-11-29 定，原来约 9 个、太挤）：海报宽按 7 列算，
  // 不再被纵向预算封顶——海报变大后两排不一定一屏全露，往下滚就行。
  androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier) {
    val posterW = ((maxWidth - 8.dp - 14.dp * 6) / 7).coerceAtLeast(96.dp)
    LazyVerticalGrid(
      columns = GridCells.Fixed(7),
      state = gridState,
      modifier = Modifier.fillMaxSize().focusGroup()
        .onFocusChanged { if (it.hasFocus) gridFocused = true },
      // 底部留白 = 一张海报高 + 标题区（两行标题 + 副标题 + 间距）再加一点余量（Yang 2026-11-29 发现：
      // 拉到底时最后一排（推荐歌单第二排）的海报露出来了、标题被屏幕底边切掉；32.dp 不够，
      // 焦点滚到最后一排时只把海报滚进视野、标题还在外面。留白够一整卡高，最后一排才能完整拉上来。
      contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 16.dp, bottom = posterW + 100.dp, start = 4.dp, end = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      // 1.0.1 焦点闪退修法：下面每个区段 item 都有稳定 key（之前没有，按索引复用）。
      // 首页数据（每日30首 / 猜你喜欢 / 推荐歌单）陆续到达、区段增减时，没 key 的 item
      // 会被 Lazy 布局按索引换掉，焦点落的那张卡片节点就被 dispose，再按方向键移焦点
      // Compose 1.6.8 的 activeNode() 就抛 "inactive hierarchy" 闪退。歌单网格那段
      // 本来就有 key，这里补齐；歌手行里每张卡片也用 key(singerKey) 包一层。
      when {
        settings.homeSources.isEmpty() -> item(key = "no_sources", span = { GridItemSpan(maxLineSpan) }) { NoSourcesHint(onNavigate) }
        home.isLoading && home.heroes.isEmpty() -> item(key = "loading", span = { GridItemSpan(maxLineSpan) }) { LoadingPlaceholder() }
        else -> {
          // 推荐页顺序（Yang 定，2026-11-27 改；排行榜专区 2026-11-27 撤掉，顶栏已有排行榜 tab）：
          // 精选推荐 → 歌手 → 已播/收藏 → 推荐歌单（Yang 2026-12-23 定：精选放第一排）。
          val songlists = home.heroes.map { it.songlist } + home.recommendations
          // 混排海报行（Yang 2026-12-20 定版，照 QQ音乐）：原来每日30首 / 猜你喜欢
          // 各占一整行歌曲卡，合并成一排横滑海报，每张类型不同，点海报进对应页面。
          // 数据每次打开实时拉，拉不到用上次的；没数据的种类不出卡，不重复填数。
          val mixedCards = buildMixedCardsTv(
            guessTracks = guessTracks,
            daily30 = home.daily30,
            recommendations = home.recommendations,
            hotSingerPic = hotSingers.firstOrNull()?.picURL,
            hasSingers = hotSingers.isNotEmpty(),
            albumCard = albumCard,
            homeSources = settings.homeSources,
            boardCovers = boardCovers,
            onOpenDetail = { title, subtitle, tracks ->
              detail = DetailView(title, subtitle, tracks)
            },
            onOpenBoard = { board -> openBoard(board) },
            onOpenSonglist = { info -> openSonglist(info) },
            onOpenSingers = { browseSingers = true },
          )
          if (mixedCards.isNotEmpty()) {
            // 标题与海报行同一 item（Yang 2026-12-23：向下再向上标题被切）：
            // 焦点回到海报行时标题跟着完整显示。
            item(key = "mixed_row", span = { GridItemSpan(maxLineSpan) }) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              SectionHeader("精选推荐", null)
              androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 2.dp),
              ) {
                itemsIndexed(mixedCards, key = { _, it -> "mixed_${it.kind.name}" }) { _, card ->
                  val cardKey = "mixed_${card.kind.name}"
                  MixedPosterCardTv(
                    card = card.copy(onClick = {
                      // 浮层关掉后焦点回这张卡：入口 key 按种类记。
                      when (card.kind) {
                        MixedKind.SINGERS -> browseEntryKey = cardKey
                        else -> detailEntryKey = cardKey
                      }
                      card.onClick()
                    }),
                    cardWidth = posterW,
                    modifier = restore.modifierFor(cardKey),
                  )
                }
              }
              }
            }
          }
          // 歌手入口：圆形头像横排预览，点“查看全部”进歌手浏览页（地区 tab + 头像网格）。
          if (hotSingers.isNotEmpty()) {
            // 歌手标题并入歌手行 item，理由同精选推荐。
            // 歌手行：一排 8 个圆头像 + 末尾一张“查看全部”卡片，共 9 张（Yang 2026-11-29 定，
            // 原来“查看全部”在右上角，按上过去麻烦；放行末尾往右按就到了）。头像 72.dp，
            // 卡片宽按行宽算（9 张 + 8 个间距 + 两边 padding），不滚动；统计行不显示，
            // 行高压到 114.dp 左右，别把下面挤下去。列表里不到 8 个时有几个放几个。
            item(key = "singer_row", span = { GridItemSpan(maxLineSpan) }) {
              val singerCardWidth = (maxWidth - 8.dp - 14.dp * 8) / 9
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              SectionHeader("歌手", SINGER_CYCLE_LABEL)
              Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
              ) {
                hotSingers.take(8).forEach { artist ->
                  val singerKey = "singer_${artist.source.key}_${artist.id}"
                  androidx.compose.runtime.key(singerKey) {
                    com.kitv.music.ui.search.ArtistCard(
                      artist = artist,
                      onClick = { artistFromBrowse = false; artistEntryKey = singerKey; openArtist = artist },
                      modifier = restore.modifierFor(singerKey),
                      cardWidth = singerCardWidth,
                      avatarSize = 72.dp,
                      showStats = false,
                    )
                  }
                }
                // 行末尾的“查看全部”卡片：和歌手卡片同宽同高，圆头像换成绿底箭头。
                SingerViewAllCard(
                  onClick = { browseEntryKey = "browse_all"; browseSingers = true },
                  modifier = restore.modifierFor("browse_all"),
                  cardWidth = singerCardWidth,
                  avatarSize = 72.dp,
                )
              }
              }
            }
          }
          item(key = "stats_row", span = { GridItemSpan(maxLineSpan) }) { StatsRow(onNavigate) }
          // 推荐歌单放最后：每平台的第一张（heroes）+ 其余推荐，全部摊平成卡片网格，能往下滚。
          if (songlists.isNotEmpty()) {
            item(key = "songlist_header", span = { GridItemSpan(maxLineSpan) }) {
              SectionHeader("推荐歌单", null)
            }
            gridItemsIndexed(
              songlists.distinctBy { "${it.source.key}_${it.id}" },
              key = { _, info -> "${info.source.key}_${info.id}" },
            ) { index, info ->
              val songlistKey = "songlist_${info.source.key}_${info.id}"
              GridAlbumCard(
                picURL = info.picURL,
                title = info.name,
                subtitle = info.playCount?.let { "▶ $it" },
                fallbackTint = info.source.tintColor(),
                modifier = restore.modifierFor(songlistKey),
                onClick = { detailEntryKey = songlistKey; openSonglist(info) },
              )
            }
            // 网格末尾的“查看全部”格子：点它进歌单 tab（Yang 2026-11-29 定）。
            item(key = "songlist_viewall") {
              ViewAllTrackCard(
                modifier = restore.modifierFor("songlist_viewall"),
                onClick = { onNavigate(NavSection.Songlist) },
              )
            }
          }
        }
      }
    }

    detail?.let { d ->
      com.kitv.music.ui.components.TracksDetailOverlay(
        title = d.title,
        subtitle = d.subtitle,
        tracks = d.tracks,
        onBack = { detail = null },
        onOpenPlayer = onOpenPlayer,
      )
    }
    if (browseSingers) {
      SingerBrowseOverlay(
        onBack = { browseSingers = false },
        onOpenArtist = { artistFromBrowse = true; openArtist = it },
        artistOpen = openArtist != null,
      )
    }
    openArtist?.let { artist ->
      com.kitv.music.ui.search.ArtistDetailOverlay(
        artist = artist,
        onBack = { openArtist = null },
        onOpenPlayer = onOpenPlayer,
      )
    }
  }
}

@Composable
private fun StatsRow(onNavigate: (NavSection) -> Unit) {
  val playedCount by appContainer.libraryStore.playedCount.collectAsState()
  val loved by appContainer.libraryStore.love.collectAsState()
  Row(
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    modifier = Modifier.fillMaxWidth().height(48.dp),
  ) {
    StatTile(
      label = "已播",
      count = playedCount.toInt(),
      picURL = StatThumbs.PLAYED,
      modifier = Modifier.weight(1f),
    ) { onNavigate(NavSection.Library) }
    StatTile(
      label = "收藏",
      count = loved.tracks.size,
      picURL = StatThumbs.LOVE,
      modifier = Modifier.weight(1f),
    ) { onNavigate(NavSection.Library) }
  }
}

private object StatThumbs {
  const val PLAYED = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?w=200&q=60"
  const val LOVE   = "https://images.unsplash.com/photo-1459749411175-04bf5292ceea?w=200&q=60"
}

@Composable
private fun StatTile(label: String, count: Int, picURL: String, modifier: Modifier, onClick: () -> Unit) {
  TvFocusable(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(36.dp)) {
    Row(
      modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 20.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(modifier = Modifier.size(36.dp).clip(RoundedCornerShape(50))) {
        AsyncImage(
          model = picURL,
          contentDescription = null,
          modifier = Modifier.fillMaxSize(),
          contentScale = ContentScale.Crop,
        )
      }
      Spacer(Modifier.width(12.dp))
      Text(
        label,
        color = AppColors.TextSecondary,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.weight(1f),
      )
      Text(
        "$count",
        color = AppColors.TextPrimary,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
private fun SectionHeader(
  title: String,
  subtitle: String?,
  trailing: String? = null,
  // 放在 onTrailingClick 前面：Kotlin 的尾随 lambda 只能绑最后一个参数，
  // onTrailingClick 必须留在最后，不然外面那几处尾随 lambda 全绑错。
  trailingModifier: Modifier = Modifier,
  onTrailingClick: () -> Unit = {},
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
    verticalAlignment = Alignment.Bottom,
  ) {
    Text(title, color = AppColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    if (!subtitle.isNullOrBlank()) {
      Spacer(Modifier.width(10.dp))
      Text(
        subtitle,
        color = AppColors.TextMuted,
        fontSize = 13.sp,
        modifier = Modifier.padding(bottom = 4.dp),
      )
    }
    Spacer(Modifier.weight(1f))
    if (!trailing.isNullOrBlank()) {
      TvPill(
        onClick = onTrailingClick,
        modifier = trailingModifier,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp),
      ) {
        Text(trailing, fontSize = 12.sp)
      }
    }
  }
}

@Composable
private fun LoadingPlaceholder() {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth().height(260.dp)
        .clip(RoundedCornerShape(20.dp))
        .background(AppColors.Card),
    )
    repeat(2) {
      Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(7) {
          Box(
            modifier = Modifier
              .size(170.dp)
              .clip(RoundedCornerShape(12.dp))
              .background(AppColors.Card),
          )
        }
      }
    }
  }
}

@Composable
private fun NoSourcesHint(onNavigate: (NavSection) -> Unit) {
  Column(
    modifier = Modifier.fillMaxWidth().padding(top = 80.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text("没有勾选任何音源", color = AppColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text("去设置里勾选一个音源后再来发现", color = AppColors.TextMuted, fontSize = 13.sp)
    Spacer(Modifier.height(16.dp))
    TvPill(onClick = { onNavigate(NavSection.Settings) }, selected = true) {
      Text("打开设置", fontSize = 13.sp)
    }
  }
}

private fun com.kitv.music.data.model.SourceID.tintColor(): Color = when (this) {
  com.kitv.music.data.model.SourceID.KW -> AppColors.SourceKw
  com.kitv.music.data.model.SourceID.KG -> AppColors.SourceKg
  com.kitv.music.data.model.SourceID.TX -> AppColors.SourceTx
  com.kitv.music.data.model.SourceID.WY -> AppColors.SourceWy
  com.kitv.music.data.model.SourceID.MG -> AppColors.SourceMg
  com.kitv.music.data.model.SourceID.LOCAL -> AppColors.SourceLocal
}

/** 新区（每日30首 / 猜你喜欢）的横排歌曲卡片行：前 12 首，点卡片直接播整段队列。
 *  key 带前缀（daily30_ / guess_），和歌单卡片的 key 不撞；焦点登记进 restore 那张表，
 *  浮层关掉恢复 / 初始焦点都走它。
 *  卡片宽由调用方按首屏纵向预算算好传进来（不是写死的 168.dp，也不再是 5 列列宽）：
 *  两排海报（含歌名/歌手名）要在一屏内完整露出来，海报边长按视口高自适应；歌名只
 *  放一行，行高省出来给海报。 */
// 横排歌曲行 / 歌单网格末尾的“查看全部”卡片：和歌曲卡片同宽，正方形绿底 + “查看全部”，
// 下面标题也是“查看全部”。副标题留一个空格占一行，和歌曲卡片对齐。
@Composable
private fun ViewAllTrackCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    TvFocusable(
      onClick = onClick,
      modifier = Modifier.fillMaxWidth().aspectRatio(1f).then(modifier),
      shape = RoundedCornerShape(12.dp),
    ) {
      Box(
        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(AppColors.BrandPrimary),
        contentAlignment = Alignment.Center,
      ) {
        Text("查看全部", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
      }
    }
    Spacer(Modifier.height(8.dp))
    Text(
      "查看全部",
      color = AppColors.TextPrimary,
      fontSize = 16.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    // 占一行副标题的高度，和歌曲卡片对齐（空格也会按 13.sp 行高占一行）。
    Text(" ", color = AppColors.TextMuted, fontSize = 13.sp, maxLines = 1)
  }
}

/** 歌手行末尾的“查看全部”卡片：和歌手卡片同宽同高，圆头像换成绿底箭头，下面写“查看全部”。 */
@Composable
private fun SingerViewAllCard(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  cardWidth: androidx.compose.ui.unit.Dp,
  avatarSize: androidx.compose.ui.unit.Dp = 72.dp,
) {
  TvFocusable(
    onClick = onClick,
    modifier = Modifier.width(cardWidth).then(modifier),
  ) {
    Column(
      modifier = Modifier.padding(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
        modifier = Modifier.size(avatarSize).clip(CircleShape).background(AppColors.BrandPrimary),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          Icons.Filled.ArrowForward,
          contentDescription = null,
          tint = Color.White,
          modifier = Modifier.size(28.dp),
        )
      }
      Spacer(Modifier.height(8.dp))
      Text(
        "查看全部",
        color = AppColors.TextPrimary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** 混排海报卡（电视）：种类 + 标题 + 副标题 + 当前封面，点卡进对应页面。 */
private data class MixedCardTv(
  val kind: MixedKind,
  val title: String,
  val subtitle: String,
  val picURL: String?,
  val onClick: () -> Unit,
)

/**
 * 组混排海报行（与手机端同顺序同种类）：猜你喜欢 / 每日30首 / 新歌 / 热门歌单 /
 * 飙升 / 歌手 / 热歌 / 专辑 / 各类榜单交错排，每张类型不同。没数据的种类不出卡。
 */
private fun buildMixedCardsTv(
  guessTracks: List<com.kitv.music.data.model.Track>,
  daily30: List<com.kitv.music.data.model.Track>,
  recommendations: List<com.kitv.music.data.model.SonglistInfo>,
  hotSingerPic: String?,
  hasSingers: Boolean,
  albumCard: Pair<com.kitv.music.source.catalog.AlbumInfo, List<com.kitv.music.data.model.Track>>?,
  homeSources: Set<com.kitv.music.data.model.SourceID>,
  boardCovers: Map<String, String>,
  onOpenDetail: (String, String?, List<com.kitv.music.data.model.Track>) -> Unit,
  onOpenBoard: (com.kitv.music.data.model.BoardInfo) -> Unit,
  onOpenSonglist: (com.kitv.music.data.model.SonglistInfo) -> Unit,
  onOpenSingers: () -> Unit,
): List<MixedCardTv> {
  fun boardCard(kind: MixedKind): MixedCardTv? {
    val def = mixedBoards.firstOrNull { it.kind == kind } ?: return null
    val board = pickMixedBoard(def, homeSources) ?: return null
    return MixedCardTv(
      kind, def.title, def.subtitle,
      boardCovers["${board.source.key}_${board.bangid}"],
    ) { onOpenBoard(board) }
  }
  val cards = mutableListOf<MixedCardTv>()
  if (guessTracks.isNotEmpty()) cards += MixedCardTv(
    MixedKind.GUESS, "猜你喜欢", "为你推荐",
    guessTracks.firstOrNull { !it.picURL.isNullOrBlank() }?.picURL,
  ) { onOpenDetail("猜你喜欢", null, guessTracks) }
  if (daily30.isNotEmpty()) cards += MixedCardTv(
    MixedKind.DAILY30, "每日30首", "每天更新",
    daily30.firstOrNull { !it.picURL.isNullOrBlank() }?.picURL,
  ) { onOpenDetail("每日30首", "每天更新", daily30) }
  boardCard(MixedKind.NEW)?.let { cards += it }
  recommendations.firstOrNull()?.let { first ->
    cards += MixedCardTv(
      MixedKind.PLAYLIST, "热门歌单", first.name, first.picURL,
    ) { onOpenSonglist(first) }
  }
  boardCard(MixedKind.RISING)?.let { cards += it }
  if (hasSingers) cards += MixedCardTv(
    MixedKind.SINGERS, "歌手推荐", "热门歌手", hotSingerPic,
  ) { onOpenSingers() }
  boardCard(MixedKind.HOT)?.let { cards += it }
  albumCard?.let { (album, tracks) ->
    cards += MixedCardTv(
      MixedKind.ALBUM, "专辑推荐", album.name, album.picURL,
    ) { onOpenDetail(album.name, album.singer, tracks) }
  }
  for (kind in listOf(
    MixedKind.NETWORK, MixedKind.CHINESE, MixedKind.WESTERN, MixedKind.GUOFENG,
    MixedKind.FILM, MixedKind.RAP, MixedKind.DJ, MixedKind.KOREAN,
    MixedKind.JAPANESE, MixedKind.CLASSIC,
  )) {
    boardCard(kind)?.let { cards += it }
  }
  return cards
}

/** 混排海报卡画法（电视）：正方形海报 + 标题 + 副标题，焦点框走 TvFocusable。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MixedPosterCardTv(
  card: MixedCardTv,
  cardWidth: androidx.compose.ui.unit.Dp,
  modifier: Modifier = Modifier,
) {
  val (colorStart, colorEnd) = mixedKindColors(card.kind)
  val cardBringIntoView = remember { BringIntoViewRequester() }
  var focused by remember { mutableStateOf(false) }
  LaunchedEffect(focused) {
    if (focused) {
      delay(80)
      if (focused) runCatching { cardBringIntoView.bringIntoView() }
    }
  }
  Column(
    modifier = Modifier
      .width(cardWidth)
      .bringIntoViewRequester(cardBringIntoView),
  ) {
    TvFocusable(
      onClick = card.onClick,
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .then(modifier)
        .onFocusChanged { focused = it.hasFocus },
      shape = RoundedCornerShape(12.dp),
    ) {
      Box(
        modifier = Modifier
          .fillMaxSize()
          .clip(RoundedCornerShape(12.dp))
          .background(
            Brush.linearGradient(listOf(Color(colorStart), Color(colorEnd))),
          ),
      ) {
        if (!card.picURL.isNullOrBlank()) {
          AsyncImage(
            model = card.picURL,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
          Box(
            modifier = Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color.Transparent, Color.Black.copy(alpha = 0.45f)),
                ),
              ),
          )
        }
        Text(
          card.title,
          color = Color.White,
          fontSize = 18.sp,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(10.dp),
        )
      }
    }
    Spacer(Modifier.height(8.dp))
    Text(
      card.title,
      color = AppColors.TextPrimary,
      fontSize = 16.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      card.subtitle,
      color = AppColors.TextMuted,
      fontSize = 13.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** 首页卡片网格里的卡片：封面按格子宽度自适应（正方形），下面是标题 + 副标题。
 *  titleMaxLines 默认 2 行（排行榜 / 推荐歌单网格）；首页两排海报行传 1，行高压一压。
 *
 *  整张卡带进视野（Yang 2026-11-29：1.0.6 只在底部加留白没修好，拉到底最后一排
 *  标题还是被切）。根因：可聚焦的只有海报，焦点系统自动滚进视野的只是海报，
 *  标题/副标题在可聚焦元素外面、还在屏幕外面，留白再大焦点滚动也不会多滚。
 *  做法：外层 Column 挂 BringIntoViewRequester，海报获焦后晚 80ms 再请求把整张卡
 *  （海报 + 标题 + 副标题）带进视野——晚这一下是等 Surface 自身的 bringIntoView
 *  先落定，不然两边抢、最后停哪不一定。焦点框还是只画在海报上（TvFocusable 没动）。
 *  LaunchedEffect(focused)：焦点 80ms 内移走就取消，不会把已经移走的焦点再滚回来。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GridAlbumCard(
  picURL: String?,
  title: String,
  subtitle: String?,
  fallbackTint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  titleMaxLines: Int = 2,
) {
  val cardBringIntoView = remember { BringIntoViewRequester() }
  var focused by remember { mutableStateOf(false) }
  LaunchedEffect(focused) {
    if (focused) {
      delay(80)
      if (focused) runCatching { cardBringIntoView.bringIntoView() }
    }
  }
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .bringIntoViewRequester(cardBringIntoView),
  ) {
    TvFocusable(
      onClick = onClick,
      modifier = Modifier
        .fillMaxWidth()
        .aspectRatio(1f)
        .then(modifier)
        .onFocusChanged { focused = it.hasFocus },
      shape = RoundedCornerShape(12.dp),
    ) {
      Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))) {
        if (!picURL.isNullOrBlank()) {
          AsyncImage(
            model = picURL,
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
          )
        } else {
          Box(
            modifier = Modifier.fillMaxSize().background(
              Brush.linearGradient(listOf(fallbackTint, fallbackTint.copy(alpha = 0.5f))),
            ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              Icons.Filled.PlayArrow,
              contentDescription = null,
              tint = Color.White.copy(alpha = 0.7f),
              modifier = Modifier.size(40.dp),
            )
          }
        }
      }
    }
    Spacer(Modifier.height(8.dp))
    Text(
      title,
      color = AppColors.TextPrimary,
      fontSize = 16.sp,
      fontWeight = FontWeight.SemiBold,
      maxLines = titleMaxLines,
      overflow = TextOverflow.Ellipsis,
    )
    if (!subtitle.isNullOrBlank()) {
      Text(
        subtitle,
        color = AppColors.TextMuted,
        fontSize = 13.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
