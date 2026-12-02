package org.localvideofeed

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.absoluteValue

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        cacheDir.listFiles()?.filter { it.name.startsWith("lvf-sub-") }?.forEach { it.delete() }
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Champagne,
                    onPrimary = CinemaVoid,
                    background = CinemaVoid,
                    surface = SurfaceQuiet,
                    onSurface = InkPrimary,
                    secondary = InkPrimary,
                    onSecondary = CinemaVoid
                )
            ) { FeedApp() }
        }
    }
}

internal enum class Destination(val label: String) {
    FEED("发现"),
    FAVORITES("收藏"),
    HISTORY("足迹"),
    LIBRARY("片库"),
    HIDDEN("不喜欢的视频"),
    CACHE("存储与缓存"),
    RESUME("足迹")
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FeedApp() {
    val activity = LocalContext.current as MainActivity
    val store = remember { ConnectionStore(activity) }
    val saved = remember { store.load() }
    val autoConnect = remember { store.shouldAutoConnect() }
    val footprints = remember { FootprintStore(activity.applicationContext) }
    val chrome = remember { PlayerChrome() }
    val preferences = remember { activity.getSharedPreferences("experience", android.content.Context.MODE_PRIVATE) }
    var feedback by remember { mutableStateOf(preferences.getBoolean("feedback", true)) }
    val footprintRevision by footprints.revision.collectAsState()
    val footprintError by footprints.error.collectAsState()
    var manualHistoryRevision by remember { mutableIntStateOf(0) }
    var cacheStats by remember { mutableStateOf(CacheStats()) }
    var clearing by remember { mutableStateOf(false) }
    var showServerSheet by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var address by remember { mutableStateOf(saved.first) }
    var token by remember { mutableStateOf(saved.second) }
    var api by remember { mutableStateOf<Api?>(null) }
    val playbackSession = remember(api) { api?.let { PlaybackSession(activity, it) } }
    DisposableEffect(playbackSession) { onDispose { playbackSession?.close() } }
    var destination by remember { mutableStateOf(Destination.FEED) }
    var items by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var cursor by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var connectionError by remember { mutableStateOf("") }
    var collectionItems by remember { mutableStateOf<List<FeedItem>>(emptyList()) }
    var collectionOffset by remember { mutableIntStateOf(0) }
    var selected by remember { mutableStateOf<FeedItem?>(null) }
    var feedResume by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var sourceItems by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var hiddenIds by remember { mutableStateOf(emptySet<String>()) }
    var feedNeedsRefresh by remember { mutableStateOf(false) }
    var restoringId by remember { mutableStateOf("") }
    var resetDeck by remember { mutableStateOf(false) }
    var pendingHides by remember { mutableStateOf(emptySet<String>()) }
    val pager = rememberPagerState(pageCount = { items.size })
    val activeVisits by produceState(emptyList<Footprint>(), api?.base, footprintRevision, manualHistoryRevision) {
        value = api?.base?.let { footprints.list(it) } ?: emptyList()
    }
    LaunchedEffect(footprintRevision, destination) {
        if (destination == Destination.CACHE || destination == Destination.LIBRARY) cacheStats = footprints.stats()
    }

    fun clearCache(all: Boolean) {
        if (clearing) return
        clearing = true
        scope.launch {
            try {
                withContext(Dispatchers.IO) { playbackSession?.cache?.clear() }
                footprints.clear(all)
                snackbar.showSnackbar(if (all) "足迹已清空" else "缓存已清理，足迹仍保留")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                snackbar.showSnackbar("清理未完成，请重试")
            } finally {
                clearing = false
                cacheStats = footprints.stats()
            }
        }
    }

    fun message(text: String) { scope.launch { snackbar.showSnackbar(text, duration = SnackbarDuration.Short) } }
    LaunchedEffect(footprintError) { if (footprintError.isNotEmpty()) message(footprintError) }

    fun saveConnectionDraft() {
        try { store.save(address, token); connectionError = "" }
        catch (_: Exception) { connectionError = "连接信息保存失败，请重试" }
    }

    suspend fun fetchFeed(reset: Boolean): Boolean {
        if (busy) return false
        busy = true; connectionError = ""
        return try {
            val client = api ?: Api(address, token)
            val page = client.feed(if (reset) "" else cursor)
            val incoming = page.items.filterNot { it.assetId in hiddenIds }
            items = if (reset) incoming else (items + incoming).distinctBy { it.segmentId }
            if (reset) resetDeck = true
            feedNeedsRefresh = false
            store.save(client.base, client.token, connected = true)
            address = client.base
            cursor = page.cursor; api = client
            keyboard?.hide(); focus.clearFocus()
            true
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (api == null) connectionError = e.message ?: "连接失败，请检查服务地址。" else message(e.message ?: "暂时无法连接媒体库")
            false
        } finally { busy = false }
    }

    fun loadFeed(reset: Boolean) { scope.launch { fetchFeed(reset) } }

    fun disconnectToSetup() {
        selected = null
        items = emptyList()
        api = null
        destination = Destination.FEED
        hiddenIds = emptySet()
    }

    fun advanceFrom(segmentId: String) {
        scope.launch {
            while (busy || pager.isScrollInProgress) delay(50)
            if (destination != Destination.FEED || selected != null) return@launch
            if (items.getOrNull(pager.settledPage)?.segmentId != segmentId) return@launch
            var index = items.indexOfFirst { it.segmentId == segmentId }
            if (index + 1 >= items.size && cursor.isNotEmpty()) {
                if (!fetchFeed(false)) return@launch
                if (destination != Destination.FEED || selected != null) return@launch
                if (items.getOrNull(pager.settledPage)?.segmentId != segmentId) return@launch
                index = items.indexOfFirst { it.segmentId == segmentId }
            }
            if (index >= 0 && index + 1 < items.size) pager.animateScrollToPage(index + 1)
            else fetchFeed(true)
        }
    }

    fun loadCollection(kind: Destination, append: Boolean = false) {
        val client = api ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                val endpoint = when (kind) { Destination.FAVORITES -> "favorites"; Destination.HIDDEN -> "hidden"; else -> "history" }
                val json = client.request("/api/v1/$endpoint?limit=25&offset=${if (append) collectionOffset else 0}")
                val array = json.getJSONArray("items")
                val result = (0 until array.length()).map { array.getJSONObject(it).asFullItem() }
                collectionItems = if (append) collectionItems + result else result
                collectionOffset = json.getInt("nextOffset"); destination = kind; selected = null
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message(e.message ?: "加载失败")
            } finally { busy = false }
        }
    }

    fun loadSources() {
        val client = api ?: return
        destination = Destination.LIBRARY; selected = null
        scope.launch {
            try {
                val array = client.request("/api/v1/sources").getJSONArray("items")
                sourceItems = (0 until array.length()).map { array.getJSONObject(it) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message(e.message ?: "加载失败")
            }
        }
    }

    fun restore(item: FeedItem) {
        val client = api ?: return
        if (restoringId.isNotEmpty()) return
        restoringId = item.assetId
        scope.launch {
            try {
                client.reaction(item, "hidden", false)
                hiddenIds = hiddenIds - item.assetId
                feedNeedsRefresh = true
                if (destination == Destination.HIDDEN) {
                    collectionItems = collectionItems.filterNot { it.assetId == item.assetId }
                    if (collectionOffset > 0) collectionOffset--
                }
                message("已恢复推荐")
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message(e.message ?: "恢复失败，请重试")
            } finally { restoringId = "" }
        }
    }

    fun exclude(item: FeedItem) {
        val client = api ?: return
        if (item.assetId in pendingHides) return
        pendingHides = pendingHides + item.assetId
        scope.launch {
            try {
                client.reaction(item, "hidden", true)
                val index = pager.settledPage
                val current = items.getOrNull(index)?.segmentId
                hiddenIds = hiddenIds + item.assetId
                items = items.filterNot { it.assetId == item.assetId }
                if (selected?.assetId == item.assetId) selected = null
                if (destination == Destination.FEED && selected == null && items.isNotEmpty()) {
                    val target = items.indexOfFirst { it.segmentId == current }.takeIf { it >= 0 } ?: index.coerceAtMost(items.lastIndex)
                    pager.scrollToPage(target)
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                message("暂时无法保存不喜欢，请重试"); return@launch
            } finally { pendingHides = pendingHides - item.assetId }
            val result = snackbar.showSnackbar("已不再推荐整部视频", actionLabel = "撤销", duration = SnackbarDuration.Long)
            if (result == SnackbarResult.ActionPerformed) restore(item)
        }
    }

    LaunchedEffect(Unit) { if (autoConnect && saved.first != "http://") loadFeed(true) }
    LaunchedEffect(resetDeck, destination, selected, items.size) {
        if (resetDeck && destination == Destination.FEED && selected == null && items.isNotEmpty()) {
            pager.scrollToPage(0); resetDeck = false
        }
    }
    LaunchedEffect(pager.settledPage, items.size, destination, resetDeck) {
        if (!resetDeck && destination == Destination.FEED && selected == null && (items.isEmpty() || pager.settledPage >= items.size - 5) && cursor.isNotEmpty()) {
            loadFeed(false)
        }
    }
    LaunchedEffect(playbackSession, pager.settledPage, items.size, destination, selected, resetDeck) {
        if (playbackSession != null && destination == Destination.FEED && selected == null && !resetDeck) {
            delay(350)
            val job = kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]
            val adjacent = listOfNotNull(items.getOrNull(pager.settledPage + 1), items.getOrNull(pager.settledPage - 1))
            withContext(Dispatchers.IO) { adjacent.forEach { playbackSession.prefetch(it) { job?.isActive == true } } }
        }
    }

    val immersiveMode = api != null && (selected != null || destination == Destination.FEED)
    DisposableEffect(api, immersiveMode, chrome.fullscreen, chrome.clean) {
        val bars = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        if (api != null) {
            when {
                chrome.fullscreen || chrome.clean -> bars.hide(WindowInsetsCompat.Type.systemBars())
                immersiveMode -> {
                    bars.show(WindowInsetsCompat.Type.navigationBars())
                    bars.hide(WindowInsetsCompat.Type.statusBars())
                }
                else -> bars.show(WindowInsetsCompat.Type.systemBars())
            }
            bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            bars.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }

    BackHandler(enabled = selected != null || (api != null && destination != Destination.FEED)) {
        if (selected != null) selected = null
        else destination = when (destination) {
            Destination.HIDDEN, Destination.CACHE -> Destination.LIBRARY
            Destination.RESUME -> Destination.HISTORY
            else -> Destination.FEED
        }
    }

    CompositionLocalProvider(LocalFeedbackEnabled provides feedback, LocalPlaybackSession provides playbackSession) {
        Box(Modifier.fillMaxSize().background(if (immersiveMode) CinemaVoid else CinemaCanvas)) {
            if (api == null) {
                ConnectionScreen(
                    address = address,
                    onAddress = { address = it; saveConnectionDraft() },
                    token = token,
                    onToken = { token = it; saveConnectionDraft() },
                    busy = busy,
                    error = connectionError,
                    connect = { loadFeed(true) }
                )
            } else {
                val activeApi = api!!
                // Full-bleed stage — content flows edge-to-edge behind the floating spatial glass dock
                Column(Modifier.fillMaxSize()) {
                    if (selected == null && destination != Destination.FEED && !chrome.fullscreen && !chrome.clean) {
                        val isSubPage = destination in listOf(Destination.HIDDEN, Destination.CACHE)
                        val subtitle = when (destination) {
                            Destination.FAVORITES -> if (collectionItems.isNotEmpty()) "${collectionItems.size} 部已收藏影片" else ""
                            Destination.HISTORY -> if (activeVisits.isNotEmpty()) "最近浏览 ${activeVisits.size} 条" else ""
                            Destination.RESUME -> if (collectionItems.isNotEmpty()) "${collectionItems.size} 部进度已同步" else ""
                            Destination.LIBRARY -> "${sourceItems.size} 个媒体目录"
                            else -> ""
                        }
                        PageHeader(
                            title = destination.label,
                            subtitle = subtitle,
                            back = isSubPage,
                            busy = busy,
                            onBack = { destination = Destination.LIBRARY },
                            onRefresh = when (destination) {
                                Destination.CACHE -> null
                                Destination.LIBRARY -> { { loadSources() } }
                                Destination.HISTORY -> { { manualHistoryRevision += 1 } }
                                else -> { { loadCollection(destination) } }
                            },
                            onServer = if (!isSubPage) { { showServerSheet = true } } else null
                        )
                    }

                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        if (selected != null) {
                            key("${selected!!.assetId}:${selected!!.segmentId}:${selected!!.positionMs}") {
                                ImmersivePlayer(
                                    api = activeApi,
                                    item = selected!!,
                                    initiallyFull = true,
                                    chrome = chrome,
                                    footprints = footprints,
                                    onNext = { selected = null },
                                    onHidden = ::exclude,
                                    onMessage = ::message,
                                    onClose = { position ->
                                        if (destination == Destination.FEED) feedResume = selected!!.segmentId to position
                                        selected = null
                                    }
                                )
                            }
                        } else {
                            Crossfade(
                                targetState = destination,
                                animationSpec = tween(200),
                                label = "destination-fade"
                            ) { target ->
                                when (target) {
                                    Destination.FEED -> {
                                        if (items.isNotEmpty()) {
                                            VerticalPager(
                                                state = pager,
                                                modifier = Modifier.fillMaxSize(),
                                                key = { items[it].segmentId },
                                                userScrollEnabled = !chrome.fullscreen && !chrome.clean && !chrome.interacting
                                            ) { page ->
                                                val signedOffset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                                val absOffset = signedOffset.absoluteValue.coerceIn(0f, 1f)
                                                val cardShape = RoundedCornerShape((28f * absOffset).dp)

                                                // 3D Spatial Perspective Deck Physics
                                                Box(
                                                    Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer {
                                                            cameraDistance = 18f * density
                                                            val s = lerp(1f, 0.90f, absOffset)
                                                            scaleX = s
                                                            scaleY = s
                                                            rotationX = (signedOffset * 7.5f).coerceIn(-9f, 9f)
                                                            alpha = lerp(1f, 0.55f, absOffset)
                                                            shape = cardShape
                                                            clip = absOffset > 0.01f
                                                        }
                                                        .then(
                                                            if (absOffset > 0.02f) {
                                                                Modifier.border(
                                                                    0.8.dp,
                                                                    Champagne.copy(alpha = 0.28f * absOffset),
                                                                    cardShape
                                                                )
                                                            } else Modifier
                                                        )
                                                ) {
                                                    if (page == pager.settledPage && !resetDeck) {
                                                        key(items[page].segmentId) {
                                                            ImmersivePlayer(
                                                                api = activeApi,
                                                                item = items[page],
                                                                initiallyFull = false,
                                                                chrome = chrome,
                                                                footprints = footprints,
                                                                onNext = { advanceFrom(items[page].segmentId) },
                                                                onHidden = ::exclude,
                                                                onMessage = ::message,
                                                                onOpenFull = { position ->
                                                                    feedResume = items[page].segmentId to position
                                                                    selected = items[page].copy(positionMs = position)
                                                                },
                                                                resumePositionMs = feedResume?.takeIf { it.first == items[page].segmentId }?.second
                                                            )
                                                        }
                                                    } else {
                                                        FeedPreviewCard(items[page], activeApi.base, footprints, footprintRevision)
                                                    }
                                                }
                                            }
                                        } else {
                                            EmptyFeed(busy, { loadFeed(true) }, { loadSources() })
                                        }
                                    }
                                    Destination.HISTORY -> FootprintScreen(
                                        entries = activeVisits,
                                        store = footprints,
                                        revision = footprintRevision,
                                        select = { selected = it.asItem() },
                                        resume = { loadCollection(Destination.RESUME) },
                                        cache = { destination = Destination.CACHE }
                                    )
                                    Destination.CACHE -> CacheScreen(
                                        stats = cacheStats,
                                        feedback = feedback,
                                        setFeedback = { feedback = it; preferences.edit().putBoolean("feedback", it).apply() },
                                        busy = clearing,
                                        clear = ::clearCache
                                    )
                                    Destination.LIBRARY -> SourceLibrary(
                                        serverBase = activeApi.base,
                                        sources = sourceItems,
                                        cacheStats = cacheStats,
                                        onSwitchServer = { showServerSheet = true },
                                        hidden = { loadCollection(Destination.HIDDEN) },
                                        cache = { destination = Destination.CACHE }
                                    ) { id ->
                                        scope.launch {
                                            try {
                                                activeApi.request("/api/v1/sources/$id/scan", "POST")
                                                message("已开始扫描更新媒体库")
                                                loadSources()
                                            } catch (e: Exception) {
                                                if (e is CancellationException) throw e
                                                message(e.message ?: "更新失败")
                                            }
                                        }
                                    }
                                    else -> CollectionScreen(
                                        destination = target,
                                        items = collectionItems,
                                        serverBase = activeApi.base,
                                        footprints = footprints,
                                        revision = footprintRevision,
                                        busy = busy,
                                        more = collectionOffset > 0,
                                        loadMore = { loadCollection(target, true) },
                                        select = { selected = it },
                                        restoringId = restoringId,
                                        restore = ::restore,
                                        topContent = if (target == Destination.RESUME) {
                                            {
                                                HistorySegmentBar(
                                                    showingResume = true,
                                                    onVisits = { destination = Destination.HISTORY },
                                                    onResume = {},
                                                    onCache = { destination = Destination.CACHE }
                                                )
                                            }
                                        } else null
                                    )
                                }
                            }
                        }

                        if (selected == null && destination == Destination.FEED && !chrome.fullscreen && !chrome.clean) {
                            val idxLabel = if (items.isNotEmpty()) "${(pager.currentPage + 1).coerceAtMost(items.size)} / ${items.size}" else ""
                            FeedHeader(
                                busy = busy,
                                indexLabel = idxLabel,
                                refresh = { loadFeed(true) },
                                serverInfo = { showServerSheet = true }
                            )
                        }

                        if (busy) {
                            LinearProgressIndicator(
                                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(1.5.dp),
                                color = Champagne,
                                trackColor = Color.Transparent
                            )
                        }
                    }
                }

                // Floating Spatial Liquid-Glass Dock overlaying bottom of screen
                AnimatedVisibility(
                    visible = selected == null && !chrome.fullscreen && !chrome.clean,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 }
                ) {
                    FeedNavigation(destination) { target ->
                        selected = null
                        when (target) {
                            Destination.FEED -> { destination = target; if (feedNeedsRefresh) loadFeed(true) }
                            Destination.LIBRARY -> loadSources()
                            Destination.HISTORY -> destination = target
                            else -> loadCollection(target)
                        }
                    }
                }

                if (showServerSheet) {
                    ServerInfoSheet(
                        serverBase = activeApi.base,
                        onDismiss = { showServerSheet = false },
                        onRefreshFeed = { destination = Destination.FEED; loadFeed(true) },
                        onOpenCache = { destination = Destination.CACHE },
                        onDisconnect = ::disconnectToSetup
                    )
                }
            }

            SnackbarHost(
                snackbar,
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 90.dp, start = 20.dp, end = 20.dp)
            ) {
                Snackbar(
                    snackbarData = it,
                    containerColor = SurfaceRaised,
                    contentColor = InkPrimary,
                    actionColor = Champagne,
                    shape = RoundedCornerShape(16.dp)
                )
            }
        }
    }
}

private fun JSONObject.asFullItem(): FeedItem {
    val id = getString("assetId")
    return FeedItem(
        "", id, getString("title"), 0, getLong("durationMs"), getLong("durationMs"),
        "/api/v1/assets/$id/stream", getBoolean("liked"), getBoolean("favorite"), getLong("positionMs"), optBoolean("hidden")
    )
}

internal fun timeText(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    else "%02d:%02d".format(seconds / 60, seconds % 60)
}
