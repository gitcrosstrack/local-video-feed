package org.localvideofeed

import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.media.AudioManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.interfaces.IMedia
import org.videolan.libvlc.util.VLCVideoLayout

private class FrameMark { var image: Bitmap? = null; var position = 0L }

@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun ImmersivePlayer(api: Api, item: FeedItem, initiallyFull: Boolean,
    chrome: PlayerChrome, footprints: FootprintStore,
    onNext: () -> Unit, onHidden: (FeedItem) -> Unit, onMessage: (String) -> Unit,
    onOpenFull: (Long) -> Unit = {}, onClose: (Long) -> Unit = {}, resumePositionMs: Long? = null) {
    val activity = LocalContext.current as MainActivity
    val view = LocalView.current
    val feedback = LocalFeedbackEnabled.current
    val playbackSession = LocalPlaybackSession.current
    val scope = rememberCoroutineScope()
    val whole = initiallyFull
    val rangeStart = if (whole) 0L else item.startMs.coerceIn(0, item.durationMs)
    val rangeEnd = if (whole) item.durationMs else item.endMs.coerceIn(rangeStart, item.durationMs)
    val rangeDuration = (rangeEnd - rangeStart).coerceAtLeast(1)
    val seekEnd = if (whole) rangeEnd else (rangeEnd - 1).coerceAtLeast(rangeStart)
    val boundary = remember { PlaybackBoundary(item.endMs.coerceAtLeast(1)).apply { if (initiallyFull) continueFull() } }
    var position by remember { mutableLongStateOf((if (whole) item.positionMs else resumePositionMs ?: rangeStart).coerceIn(rangeStart, seekEnd)) }
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var liked by remember { mutableStateOf(item.liked) }
    var favorite by remember { mutableStateOf(item.favorite) }
    var reacting by remember { mutableStateOf(false) }
    var rate by remember { mutableFloatStateOf(1f) }
    var controls by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var preview by remember { mutableFloatStateOf(position.toFloat()) }
    var heart by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf("") }
    var holding by remember { mutableStateOf(false) }
    var transport by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var information by remember { mutableStateOf<JSONObject?>(null) }
    var failed by remember { mutableStateOf(false) }
    val subtitleFiles = remember { mutableListOf<java.io.File>() }
    val currentMessage by rememberUpdatedState(onMessage)
    val currentNext by rememberUpdatedState(onNext)
    val currentHidden by rememberUpdatedState(onHidden)
    val player = remember { VlcEngine(activity, onError = { activity.runOnUiThread { loading = false; failed = true; currentMessage("暂时无法播放，可切换下一条。") } }, sharedVlc = playbackSession?.vlc) }
    var playbackUrl by remember { mutableStateOf<String?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val holdSpeed = remember { HoldSpeed() }
    val mark = remember { FrameMark() }
    val started = remember { android.os.SystemClock.elapsedRealtime() }
    val originalBrightness = remember { activity.window.attributes.screenBrightness }
    val audio = remember { activity.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    var dragBrightness by remember { mutableFloatStateOf(.5f) }
    var dragVolume by remember { mutableIntStateOf(0) }
    var dragPosition by remember { mutableLongStateOf(0) }
    var wasPlaying by remember { mutableStateOf(false) }
    val metadata = information
    val width = metadata?.optInt("width", 0) ?: 0
    val height = metadata?.optInt("height", 0) ?: 0
    val rotated = (metadata?.optInt("rotation", 0) ?: 0) % 180 != 0
    val landscape = if (rotated) height > width else width > height
    val aspect = if (width > 0 && height > 0) { if (rotated) height.toFloat() / width else width.toFloat() / height } else 16f/9f
    val currentAspect by rememberUpdatedState(aspect)
    fun pulse(strong: Boolean = false) { view.playerFeedback(feedback, strong) }
    fun touch() { interactionTick++; transport = true }
    fun continueWhole() {
        boundary.continueFull()
        val current = if (player.positionReady) player.timeMs else position
        player.pause()
        onOpenFull(current.coerceIn(0, item.durationMs))
    }
    fun toggle() { player.toggle(); playing = player.playing; pulse(); touch() }
    fun seek(time: Long) {
        position = time.coerceIn(rangeStart, seekEnd); player.seek(position); touch()
    }
    fun fullscreen(enabled: Boolean) {
        chrome.locked = false; chrome.fullscreen = enabled; chrome.clean = false
        activity.requestedOrientation = if (enabled && landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (!enabled) activity.window.attributes = activity.window.attributes.apply { screenBrightness = originalBrightness }
        pulse(); touch()
    }
    fun capture() {
        player.captureFrame(currentAspect)?.let { bitmap -> mark.image?.recycle(); mark.image = bitmap; mark.position = player.timeMs }
    }
    fun change(kind: String, value: Boolean, success: () -> Unit) {
        if (reacting) return
        reacting = true
        scope.launch {
            try { api.reaction(item, kind, value); success() }
            catch (e: Exception) { if (e is CancellationException) throw e; currentMessage(e.message ?: "暂时无法保存") }
            finally { reacting = false }
        }
    }
    fun like() {
        pulse(true); heart++
        if (!liked) change("like", true) { liked = true }
    }
    fun hold(active: Boolean) {
        if (active && !holding && !chrome.locked) {
            holding = true; wasPlaying = player.playing
            player.rate(holdSpeed.begin(rate)); player.play(); pulse(true)
        } else if (!active) {
            holdSpeed.end()?.let { player.rate(it); if (!wasPlaying) player.pause() }
            holding = false
        }
    }
    val onSingle by rememberUpdatedState<(Float) -> Unit>({
        if (chrome.clean) { chrome.clean = false; pulse() }
        else if (whole || chrome.fullscreen) { transport = !transport; interactionTick++ }
        else toggle()
    })
    val onDouble by rememberUpdatedState<(Float) -> Unit>({ x ->
        if (!chrome.locked) {
            if (whole || chrome.fullscreen) { seek(position + if (x < .5f) -10_000 else 10_000); hud = if (x < .5f) "后退 10 秒" else "快进 10 秒"; pulse() }
            else like()
        }
    })
    val onHold by rememberUpdatedState<(Boolean) -> Unit>({ hold(it) })
    val onDragStart by rememberUpdatedState<(PlayerDrag) -> Unit>({ kind ->
        touch()
        when (kind) {
            PlayerDrag.BRIGHTNESS -> dragBrightness = activity.window.attributes.screenBrightness.takeIf { it >= 0 }
                ?: (Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
            PlayerDrag.VOLUME -> dragVolume = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
            PlayerDrag.SEEK -> { dragPosition = player.timeMs; preview = dragPosition.toFloat(); scrubbing = true }
        }
    })
    val onDrag by rememberUpdatedState<(PlayerDrag, Float) -> Unit>({ kind, delta ->
        when (kind) {
            PlayerDrag.BRIGHTNESS -> {
                val value = (dragBrightness + delta * 1.5f).coerceIn(.02f, 1f)
                activity.window.attributes = activity.window.attributes.apply { screenBrightness = value }
                hud = "亮度  ${(value * 100).toInt()}%"
            }
            PlayerDrag.VOLUME -> {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                val value = (dragVolume + delta * max * 1.5f).toInt().coerceIn(0, max)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                hud = "音量  ${(value * 100f / max.coerceAtLeast(1)).toInt()}%"
            }
            PlayerDrag.SEEK -> {
                preview = (dragPosition + delta * minOf(rangeDuration, 120_000)).coerceIn(rangeStart.toFloat(), seekEnd.toFloat())
                hud = "${timeText(preview.toLong() - rangeStart)} / ${timeText(rangeDuration)}"
            }
        }
    })
    LaunchedEffect(player) {
        playbackUrl = playbackSession?.mediaUrl(item) ?: (api.base + item.streamUrl)
    }
    LaunchedEffect(api, item.assetId) {
        try { information = api.request("/api/v1/assets/${item.assetId}"); liked = information!!.getBoolean("liked"); favorite = information!!.getBoolean("favorite") }
        catch (e: Exception) { if (e is CancellationException) throw e; currentMessage("暂时无法读取视频信息") }
    }
    DisposableEffect(player, lifecycle) {
        var resume = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && !activity.isInPictureInPictureMode) { resume = if (holding) wasPlaying else player.playing; hold(false); player.pause() }
            if (event == Lifecycle.Event.ON_RESUME && resume) { player.play(); resume = false }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            val last = player.timeMs
            val fresh = player.captureFrame(currentAspect)
            val image = fresh ?: mark.image
            if (fresh != null) mark.image?.recycle()
            mark.image = null
            holdSpeed.end()?.let { player.rate(it) }
            player.release()
            if (last > 0) ProgressWriter.save(api, item, last)
            if (android.os.SystemClock.elapsedRealtime() - started >= 700 && last > 0) footprints.record(api.base, item, last, image)
            else image?.recycle()
            subtitleFiles.forEach { it.delete() }
            chrome.reset()
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            activity.window.attributes = activity.window.attributes.apply { screenBrightness = originalBrightness }
        }
    }
    LaunchedEffect(player) {
        var ticks = 0
        var reportedReady = false
        while (true) {
            delay(250)
            val time = player.timeMs
            playing = player.playing
            if (playing || time > 0) {
                position = time
                if (player.positionReady) {
                    loading = false
                    if (playing && !reportedReady) {
                        reportedReady = true
                        android.util.Log.i("LVFPlayback", "readyMs=${android.os.SystemClock.elapsedRealtime() - started} cacheHits=${playbackSession?.cache?.hits?.get() ?: 0} cacheMisses=${playbackSession?.cache?.misses?.get() ?: 0}")
                    }
                }
            }
            ticks++
            if (ticks % 12 == 0 && playing) capture()
            if (ticks % 20 == 0 && time > 0) {
                ProgressWriter.save(api, item, time)
                android.util.Log.i("LVFPlayback", "positionMs=$time rangeStart=$rangeStart ready=${player.positionReady} scrubbing=$scrubbing")
            }
            if (boundary.shouldAdvance(time, player.hasEnded)) {
                player.pause()
                if (boundary.mayCommitAdvance) {
                    ProgressWriter.exposure(api, item)
                    currentNext()
                }
            }
        }
    }
    LaunchedEffect(chrome.fullscreen, interactionTick, playing, chrome.interacting, controls) {
        if ((whole || chrome.fullscreen) && playing && !chrome.interacting && !controls) { delay(3200); transport = false }
    }
    LaunchedEffect(hud) { if (hud.isNotEmpty()) { delay(1300); hud = "" } }
    BackHandler(whole || chrome.fullscreen || chrome.clean || chrome.locked) {
        when { chrome.locked -> { chrome.locked = false; touch() }; chrome.clean -> chrome.clean = false; chrome.fullscreen -> fullscreen(false); else -> onClose(position) }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        playbackUrl?.let { url -> AndroidView(factory = { context -> VLCVideoLayout(context).also { layout ->
            player.attach(layout); player.player.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
            player.open(url, if (url == api.base + item.streamUrl) api.token else "", position)
        } }, modifier = Modifier.fillMaxSize()) }
        Box(Modifier.fillMaxSize().playerGestures(player, whole || chrome.fullscreen, chrome.clean, chrome.locked, scope,
            singleTap = { onSingle(it) }, doubleTap = { onDouble(it) }, hold = { onHold(it) },
            pinch = { expand -> chrome.clean = expand; pulse(); if (expand) hud = "已清屏 · 合拢双指或轻点恢复" },
            dragStart = { onDragStart(it) }, drag = { kind, delta -> onDrag(kind, delta) },
            dragEnd = { if (it == PlayerDrag.SEEK) { seek(preview.toLong()); scrubbing = false }; touch() },
            dragCancel = { if (it == PlayerDrag.SEEK) scrubbing = false },
            feedDrag = { capture() }, interacting = { chrome.interacting = it }))
        if (!whole && !chrome.clean && !chrome.fullscreen) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(250.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .5f), Color.Black.copy(alpha = .88f)))))
            if (landscape && width > 0) {
                val y = (maxHeight - maxWidth / aspect) / 2 + maxWidth / aspect + 12.dp
                if (y < maxHeight - 170.dp) Box(Modifier.align(Alignment.TopCenter).offset(y = y)) {
                    VideoPill(Icons.Rounded.Fullscreen, "全屏观看") { fullscreen(true) }
                }
            }
            Column(Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 82.dp)) {
                ActionIcon(if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, if (liked) "已喜欢" else "喜欢", if (liked) FeedRed else Color.White, floating = true) {
                    pulse(true); if (!liked) heart++; change("like", !liked) { liked = !liked }
                }
                ActionIcon(if (favorite) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder, if (favorite) "已收藏" else "收藏", if (favorite) Color(0xFFFFD369) else Color.White, floating = true) { pulse(); change("favorite", !favorite) { favorite = !favorite } }
                ActionIcon(Icons.Rounded.MoreHoriz, "更多", floating = true) { pulse(); controls = true }
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 20.dp, end = 84.dp, bottom = 44.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                val edge = minOf(width, height)
                Text(listOfNotNull(if (edge >= 2160) "4K" else if (edge >= 1080) "1080P" else null, timeText(rangeDuration)).joinToString("  ·  "), color = Color.White.copy(alpha = .65f), fontSize = 10.sp)
                Text(item.title.replace('_', ' '), color = Color.White, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = .7f), Offset(0f, 1f), 3f)))
                VideoPill(Icons.Rounded.PlayArrow, "完整视频") { pulse(); continueWhole() }
            }
            VideoSeekBar((if (scrubbing) preview else position.toFloat()) - rangeStart, rangeDuration,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp),
                { preview = it + rangeStart; scrubbing = true }, { seek(preview.toLong()); scrubbing = false }, thin = true, cancel = { scrubbing = false }, interacting = { chrome.interacting = it })
            if (!playing && !loading && !failed && !holding) PlayerButton(Icons.Rounded.PlayArrow, "播放", Modifier.align(Alignment.Center), large = true) { toggle() }
        }
        AnimatedVisibility((whole || chrome.fullscreen) && !chrome.clean && transport && !chrome.locked,
            Modifier.fillMaxSize(), enter = fadeIn(tween(170)), exit = fadeOut(tween(230))) {
            FullscreenTransport(item.title, playing, position - rangeStart, rangeDuration, rate,
                onBack = { if (chrome.fullscreen) fullscreen(false) else onClose(position) }, onToggle = { toggle() },
                onSeek = { seek(it + rangeStart) }, onSettings = { controls = true; touch() },
                onFit = { player.player.videoScale = if (player.player.videoScale == MediaPlayer.ScaleType.SURFACE_BEST_FIT) MediaPlayer.ScaleType.SURFACE_FIT_SCREEN else MediaPlayer.ScaleType.SURFACE_BEST_FIT; pulse(); touch() },
                onLock = { chrome.locked = true; transport = false; pulse() }, onClean = { chrome.clean = true; pulse() },
                fullscreen = chrome.fullscreen, onFullscreen = { fullscreen(!chrome.fullscreen) },
                onInteracting = { chrome.interacting = it; if (!it) touch() })
        }
        if (chrome.locked && !chrome.clean) PlayerButton(Icons.Rounded.Lock, "解锁", Modifier.align(Alignment.CenterEnd).padding(end = 20.dp)) { chrome.locked = false; touch(); pulse() }
        if (loading) Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            if (!chrome.clean) LinearProgressIndicator(Modifier.width(40.dp).height(2.dp), color = Color.White, trackColor = Color.White.copy(alpha = .15f))
        }
        if (failed && !chrome.clean) TextButton(onClick = onNext, modifier = Modifier.align(Alignment.Center)) { Text("暂时无法播放 · 看下一条", color = Color.White) }
        if (!chrome.clean) HeartBurst(heart, Modifier.align(Alignment.Center))
        AnimatedVisibility(holding || hud.isNotEmpty(), Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 38.dp), enter = fadeIn() + scaleIn(initialScale = .9f), exit = fadeOut()) {
            Text(if (holding) "▶▶  2× 加速中" else hud, color = Color.White, fontSize = 13.sp,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = .7f)).padding(horizontal = 20.dp, vertical = 12.dp))
        }
    }
    if (controls) PlayerOptions(item, rate, onDismiss = { controls = false }, onRate = { rate = it; player.rate(it); pulse() },
        onHide = { controls = false; currentHidden(item) }, onTracks = { controls = false; tracks = true },
        onFull = { controls = false; fullscreen(!chrome.fullscreen) },
        onClean = { controls = false; chrome.clean = true; pulse() },
        onPip = { controls = false; runCatching { activity.enterPictureInPictureMode(PictureInPictureParams.Builder().build()) }.onFailure { currentMessage("当前设备暂时无法开启画中画") } })
    if (tracks) ModalBottomSheet(onDismissRequest = { tracks = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = Panel, contentColor = Color.White, tonalElevation = 0.dp) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("字幕与音轨", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 14.dp))
            TextButton(onClick = { player.player.setSpuTrack(-1); tracks = false }) { Text("关闭字幕", color = Color.White) }
            player.player.audioTracks?.forEach { track -> TextButton(onClick = { player.player.setAudioTrack(track.id); tracks = false }) { Text("音轨 · ${track.name}", color = Color.White) } }
            player.player.spuTracks?.filter { it.id >= 0 }?.forEach { track -> TextButton(onClick = { player.player.setSpuTrack(track.id); tracks = false }) { Text("字幕 · ${track.name}", color = Color.White) } }
            val array = information?.optJSONArray("tracks")
            if (array != null) for (index in 0 until array.length()) {
                val track = array.getJSONObject(index)
                if (track.getString("kind") == "external") TextButton(onClick = {
                    scope.launch {
                        try {
                            val file = java.io.File.createTempFile("lvf-sub-", ".${track.getString("codec")}", activity.cacheDir); subtitleFiles.add(file)
                            api.downloadSubtitle(item.assetId, track.getString("id"), file)
                            player.player.addSlave(IMedia.Slave.Type.Subtitle, android.net.Uri.fromFile(file), true); tracks = false
                        } catch (e: Exception) { if (e is CancellationException) throw e; currentMessage("字幕暂时无法加载") }
                    }
                }) { Text("外挂字幕 · ${track.optString("language").ifEmpty { "默认" }}", color = Color.White) }
            }
        }
    }
}

internal object ProgressWriter {
    private data class Write(val api: Api, val item: FeedItem, val position: Long, val failure: (() -> Unit)?)
    private val queue = kotlinx.coroutines.channels.Channel<Write>(64)
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
    init { scope.launch { for (write in queue) runCatching { write.api.progress(write.item, write.position) }.onFailure { write.failure?.invoke() } } }
    fun save(api: Api, item: FeedItem, position: Long, failure: (() -> Unit)? = null) {
        if (!queue.trySend(Write(api, item, position, failure)).isSuccess) failure?.invoke()
    }
    fun exposure(api: Api, item: FeedItem) {
        if (item.segmentId.isNotEmpty()) scope.launch { runCatching { api.exposure(item) } }
    }
}
