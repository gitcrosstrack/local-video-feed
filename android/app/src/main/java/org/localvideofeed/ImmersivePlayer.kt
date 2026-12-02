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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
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
import kotlin.random.Random

private class FrameMark { var image: Bitmap? = null; var position = 0L }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImmersivePlayer(
    api: Api,
    item: FeedItem,
    initiallyFull: Boolean,
    chrome: PlayerChrome,
    footprints: FootprintStore,
    onNext: () -> Unit,
    onHidden: (FeedItem) -> Unit,
    onMessage: (String) -> Unit,
    onOpenFull: (Long) -> Unit = {},
    onClose: (Long) -> Unit = {},
    resumePositionMs: Long? = null
) {
    val activity = LocalContext.current as MainActivity
    val view = LocalView.current
    val feedback = LocalFeedbackEnabled.current
    val playbackSession = LocalPlaybackSession.current
    val scope = rememberCoroutineScope()
    val prefs = remember { activity.getSharedPreferences("experience", Context.MODE_PRIVATE) }
    var ambilight by remember { mutableStateOf(prefs.getBoolean("ambilight", true)) }
    var ambientFrame by remember { mutableStateOf<Bitmap?>(null) }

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
    var filled by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(false) }
    var tracks by remember { mutableStateOf(false) }
    var downloadingSubId by remember { mutableStateOf("") }
    var scrubbing by remember { mutableStateOf(false) }
    var preview by remember { mutableFloatStateOf(position.toFloat()) }
    var heartEvent by remember { mutableStateOf<HeartBurstEvent?>(null) }
    var heartCounter by remember { mutableIntStateOf(0) }
    var seekRipple by remember { mutableStateOf<DoubleTapSeekFeedback?>(null) }
    var lastDoubleSeekAt by remember { mutableLongStateOf(0L) }
    var lastDoubleSeekForward by remember { mutableStateOf(true) }
    var doubleSeekAccum by remember { mutableIntStateOf(0) }
    var hud by remember { mutableStateOf<PlayerHudState?>(null) }
    var hudTick by remember { mutableIntStateOf(0) }
    var holding by remember { mutableStateOf(false) }
    var transport by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var information by remember { mutableStateOf<JSONObject?>(null) }
    var failed by remember { mutableStateOf(false) }
    val subtitleFiles = remember { mutableListOf<java.io.File>() }
    val currentMessage by rememberUpdatedState(onMessage)
    val currentNext by rememberUpdatedState(onNext)
    val currentHidden by rememberUpdatedState(onHidden)
    val player = remember {
        VlcEngine(
            activity,
            onError = { activity.runOnUiThread { loading = false; failed = true } },
            sharedVlc = playbackSession?.vlc
        )
    }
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
    val aspect = if (width > 0 && height > 0) { if (rotated) height.toFloat() / width else width.toFloat() / height } else 16f / 9f
    val currentAspect by rememberUpdatedState(aspect)
    val edge = minOf(width, height)
    val resolutionTag = when {
        edge >= 2160 -> "4K"
        edge >= 1440 -> "2K"
        edge >= 1080 -> "1080P"
        edge >= 720 -> "720P"
        else -> null
    }
    val isClipSegment = !whole && (rangeStart > 0L || rangeEnd < item.durationMs - 2000L)

    fun pulse(strong: Boolean = false) { view.playerFeedback(feedback, strong) }
    fun touch() { interactionTick++; transport = true }
    fun showHud(state: PlayerHudState) { hud = state; hudTick++ }
    fun spawnHeart(offset: Offset?) {
        heartCounter++
        val angle = Random.nextInt(-16, 17).toFloat()
        heartEvent = HeartBurstEvent(heartCounter, offset, angle)
    }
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
    fun retryPlayback() {
        val url = playbackUrl ?: return
        failed = false; loading = true
        player.open(url, if (url == api.base + item.streamUrl) api.token else "", position)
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
    fun likeAt(offset: Offset?) {
        pulse(true); spawnHeart(offset)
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
    val onDouble by rememberUpdatedState<(Float, Offset) -> Unit>({ x, offset ->
        if (!chrome.locked) {
            if (whole || chrome.fullscreen) {
                val forward = x >= 0.5f
                val now = android.os.SystemClock.elapsedRealtime()
                val sameChain = (now - lastDoubleSeekAt) < 750L && lastDoubleSeekForward == forward
                doubleSeekAccum = if (sameChain) doubleSeekAccum + 10 else 10
                lastDoubleSeekAt = now
                lastDoubleSeekForward = forward
                seek(position + if (forward) 10_000 else -10_000)
                seekRipple = DoubleTapSeekFeedback((seekRipple?.id ?: 0) + 1, forward, doubleSeekAccum)
                pulse()
            } else {
                likeAt(offset)
            }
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
                showHud(PlayerHudState.Brightness(value))
            }
            PlayerDrag.VOLUME -> {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val value = (dragVolume + delta * max * 1.5f).toInt().coerceIn(0, max)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0)
                showHud(PlayerHudState.Volume(value.toFloat() / max, value == 0))
            }
            PlayerDrag.SEEK -> {
                preview = (dragPosition + delta * minOf(rangeDuration, 120_000)).coerceIn(rangeStart.toFloat(), seekEnd.toFloat())
                showHud(PlayerHudState.Seek(preview.toLong() - rangeStart, rangeDuration, preview.toLong() - dragPosition))
            }
        }
    })

    // Seed initial Ambilight with cached frame immediately while decoder spins up
    LaunchedEffect(api.base, item.assetId) {
        if (ambientFrame == null) {
            footprints.thumbnailForAsset(api.base, item.assetId)?.let { cached ->
                if (ambientFrame == null) ambientFrame = cached
            }
        }
    }
    LaunchedEffect(player) {
        playbackUrl = playbackSession?.mediaUrl(item) ?: (api.base + item.streamUrl)
    }
    LaunchedEffect(api, item.assetId) {
        try {
            information = api.request("/api/v1/assets/${item.assetId}")
            liked = information!!.getBoolean("liked")
            favorite = information!!.getBoolean("favorite")
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            currentMessage("暂时无法读取视频信息")
        }
    }
    DisposableEffect(player, lifecycle) {
        var resume = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && !activity.isInPictureInPictureMode) {
                resume = if (holding) wasPlaying else player.playing; hold(false); player.pause()
            }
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
            if (playing && player.positionReady && (mark.image == null || ticks % 12 == 0)) capture()
            if (playing && player.positionReady && ambilight && (ambientFrame == null || ticks % 3 == 0)) {
                player.captureAmbientFrame(currentAspect)?.let { ambientFrame = it }
            }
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
        if ((whole || chrome.fullscreen) && playing && !chrome.interacting && !controls) {
            delay(3200); transport = false
        }
    }
    LaunchedEffect(hudTick) {
        if (hud != null) {
            val holdMs = if (hud is PlayerHudState.Toast) 1800L else 1100L
            delay(holdMs)
            hud = null
        }
    }
    BackHandler(whole || chrome.fullscreen || chrome.clean || chrome.locked) {
        when {
            chrome.locked -> { chrome.locked = false; touch() }
            chrome.clean -> chrome.clean = false
            chrome.fullscreen -> fullscreen(false)
            else -> onClose(position)
        }
    }

    val feedChromeAlpha by animateFloatAsState(
        targetValue = if (scrubbing || holding) 0.10f else 1f,
        animationSpec = tween(180),
        label = "feed-chrome-alpha"
    )

    // Floating cinema projection frame when viewing landscape video in portrait with Ambilight enabled
    val useFloatingCinemaScreen = landscape && width > 0 && !filled && !chrome.fullscreen && ambilight

    BoxWithConstraints(Modifier.fillMaxSize().background(CinemaVoid)) {
        // Real-time GPU blurred Ambilight stage behind floating landscape cinema screen
        if (useFloatingCinemaScreen) {
            AmbilightBackdrop(frame = ambientFrame, enabled = true)
        }

        // Single stable AndroidView container (resizes smoothly in-place without reloading stream)
        val stageModifier = if (useFloatingCinemaScreen) {
            val frameShape = RoundedCornerShape(14.dp)
            Modifier
                .align(Alignment.Center)
                .padding(horizontal = 6.dp)
                .fillMaxWidth()
                .aspectRatio(aspect.coerceIn(0.5f, 3.2f))
                .shadow(28.dp, frameShape, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(frameShape)
                .border(
                    width = 0.75.dp,
                    brush = Brush.verticalGradient(
                        listOf(InkPrimary.copy(alpha = 0.22f), InkPrimary.copy(alpha = 0.05f))
                    ),
                    shape = frameShape
                )
        } else {
            Modifier.fillMaxSize()
        }

        Box(stageModifier) {
            playbackUrl?.let { url ->
                AndroidView(
                    factory = { context ->
                        VLCVideoLayout(context).also { layout ->
                            player.attach(layout)
                            player.player.videoScale = MediaPlayer.ScaleType.SURFACE_BEST_FIT
                            player.open(url, if (url == api.base + item.streamUrl) api.token else "", position)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Loading veil stays behind foreground chrome so title & actions never flash
        AnimatedVisibility(
            visible = loading && !failed,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(90)),
            exit = fadeOut(tween(240))
        ) {
            Box(Modifier.fillMaxSize().background(CinemaVoid.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
                if (!chrome.clean) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        color = Champagne.copy(alpha = 0.9f),
                        trackColor = InkPrimary.copy(alpha = 0.10f),
                        strokeWidth = 2.dp
                    )
                }
            }
        }

        // Gesture capture layer
        Box(
            Modifier.fillMaxSize().playerGestures(
                player, whole || chrome.fullscreen, chrome.clean, chrome.locked, scope,
                singleTap = { onSingle(it) },
                doubleTap = { x, offset -> onDouble(x, offset) },
                hold = { onHold(it) },
                pinch = { expand ->
                    chrome.clean = expand; pulse()
                    if (expand) showHud(PlayerHudState.Toast(AppIcons.EyeOff, "已清屏 · 轻点或合拢双指恢复"))
                },
                dragStart = { onDragStart(it) },
                drag = { kind, delta -> onDrag(kind, delta) },
                dragEnd = { if (it == PlayerDrag.SEEK) { seek(preview.toLong()); scrubbing = false }; touch() },
                dragCancel = { if (it == PlayerDrag.SEEK) scrubbing = false },
                feedDrag = { capture() },
                interacting = { chrome.interacting = it }
            )
        )

        // Feed overlay chrome (clears floating spatial glass dock at bottom)
        if (!whole && !chrome.clean && !chrome.fullscreen) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(330.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.45f to CinemaVoid.copy(alpha = 0.42f),
                            1f to CinemaVoid.copy(alpha = 0.88f)
                        )
                    )
            )

            // Landscape fullscreen button positioned cleanly under 16:9 frame
            if (landscape && width > 0) {
                val idealY = (maxHeight - maxWidth / aspect) / 2 + maxWidth / aspect + 14.dp
                val maxSafeY = (maxHeight - 296.dp).coerceAtLeast(110.dp)
                if (idealY <= maxSafeY) {
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = idealY)
                            .alpha(feedChromeAlpha)
                    ) {
                        VideoPill(AppIcons.Fullscreen, "横屏全屏") { fullscreen(true) }
                    }
                }
            }

            // Right floating action rail
            Column(
                Modifier
                    .align(Alignment.BottomEnd)
                    .navigationBarsPadding()
                    .padding(end = 12.dp, bottom = 104.dp)
                    .alpha(feedChromeAlpha),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ActionIcon(
                    icon = if (liked) AppIcons.HeartFilled else AppIcons.Heart,
                    label = if (liked) "已喜欢" else "喜欢",
                    color = if (liked) CrimsonMuted else InkPrimary,
                    active = liked,
                    floating = true
                ) {
                    pulse(true)
                    if (!liked) spawnHeart(null)
                    change("like", !liked) { liked = !liked }
                }
                ActionIcon(
                    icon = if (favorite) AppIcons.BookmarkActive else AppIcons.Bookmark,
                    label = if (favorite) "已收藏" else "收藏",
                    color = if (favorite) Champagne else InkPrimary,
                    active = favorite,
                    floating = true
                ) {
                    pulse()
                    change("favorite", !favorite) { favorite = !favorite }
                }
                ActionIcon(
                    icon = AppIcons.More,
                    label = if (rate != 1f) formatRate(rate) else "更多",
                    color = if (rate != 1f) Champagne else InkPrimary,
                    active = rate != 1f,
                    floating = true
                ) {
                    pulse(); controls = true
                }
            }

            // Bottom-left editorial video info block
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 84.dp, bottom = 108.dp)
                    .alpha(feedChromeAlpha),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (resolutionTag != null) {
                        Text(
                            resolutionTag,
                            color = if (resolutionTag == "4K") Champagne else InkPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.4.sp,
                            style = TabularStyle,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (resolutionTag == "4K") ChampagneSoft else InkPrimary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    val timeBadge = if (isClipSegment) {
                        "片段 ${timeText(rangeStart)}–${timeText(rangeEnd)}"
                    } else {
                        timeText(rangeDuration)
                    }
                    Text(
                        timeBadge,
                        color = InkSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Normal,
                        style = TabularStyle.copy(shadow = Shadow(Color.Black.copy(alpha = 0.7f), Offset(0f, 1f), 3f))
                    )
                    if (rate != 1f) {
                        Text(
                            formatRate(rate),
                            color = Champagne,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            style = TabularStyle
                        )
                    }
                }

                Text(
                    cleanTitle(item.title),
                    color = InkPrimary,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    style = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = 0.78f), Offset(0f, 1.5f), 5f))
                )

                VideoPill(
                    icon = AppIcons.Play,
                    text = "观看完整版",
                    trailing = AppIcons.ChevronRight
                ) {
                    pulse(); continueWhole()
                }
            }

            AnimatedVisibility(
                visible = scrubbing,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 116.dp),
                enter = fadeIn(tween(110)) + scaleIn(tween(130), initialScale = 0.92f),
                exit = fadeOut(tween(160))
            ) {
                SeekHudCard(preview.toLong() - rangeStart, rangeDuration)
            }

            // Molten laser seekbar hovering cleanly right above the floating glass dock
            VideoSeekBar(
                value = (if (scrubbing) preview else position.toFloat()) - rangeStart,
                duration = rangeDuration,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 22.dp, bottom = 74.dp),
                change = { preview = it + rangeStart; scrubbing = true },
                finish = { seek(preview.toLong()); scrubbing = false },
                thin = true,
                cancel = { scrubbing = false },
                interacting = { chrome.interacting = it }
            )

            AnimatedVisibility(
                visible = !playing && !loading && !failed && !holding && !scrubbing,
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(tween(140)) + scaleIn(tween(160), initialScale = 0.84f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 1.08f)
            ) {
                PlayerButton(AppIcons.Play, "播放", large = true) { toggle() }
            }
        }

        // Fullscreen / Whole-video transport chrome
        AnimatedVisibility(
            visible = (whole || chrome.fullscreen) && !chrome.clean && transport && !chrome.locked,
            modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(170)),
            exit = fadeOut(tween(230))
        ) {
            FullscreenTransport(
                title = item.title,
                resolutionTag = listOfNotNull(resolutionTag, timeText(rangeDuration)).joinToString(" · ").ifEmpty { null },
                playing = playing,
                position = position - rangeStart,
                duration = rangeDuration,
                rate = rate,
                filled = filled,
                onBack = { if (chrome.fullscreen) fullscreen(false) else onClose(position) },
                onToggle = { toggle() },
                onSeek = { seek(it + rangeStart) },
                onSettings = { controls = true; touch() },
                onFit = {
                    val nextFilled = !filled
                    filled = nextFilled
                    player.player.videoScale = if (nextFilled) MediaPlayer.ScaleType.SURFACE_FIT_SCREEN else MediaPlayer.ScaleType.SURFACE_BEST_FIT
                    showHud(PlayerHudState.Toast(AppIcons.AspectFit, if (nextFilled) "铺满画面" else "适应画面"))
                    pulse(); touch()
                },
                onLock = {
                    chrome.locked = true; transport = false; pulse()
                    showHud(PlayerHudState.Toast(AppIcons.Lock, "屏幕已锁定"))
                },
                onClean = { chrome.clean = true; pulse() },
                fullscreen = chrome.fullscreen,
                onFullscreen = { fullscreen(!chrome.fullscreen) },
                onInteracting = { chrome.interacting = it; if (!it) touch() }
            )
        }

        AnimatedVisibility(
            visible = chrome.locked && !chrome.clean,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(160))
        ) {
            PlayerButton(AppIcons.Lock, "解锁", subtleBackdrop = true) {
                chrome.locked = false; touch(); pulse()
                showHud(PlayerHudState.Toast(AppIcons.Unlock, "已解锁"))
            }
        }

        if (failed && !chrome.clean) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 36.dp)
                    .specularGlass(RoundedCornerShape(20.dp), fill = Color(0xDD151412))
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(AppIcons.Alert, null, tint = Champagne, modifier = Modifier.size(26.dp))
                Text("暂时无法播放此视频", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(SurfaceRaised)
                            .clickable { retryPlayback() }
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                    ) { Text("重试", color = InkPrimary, fontSize = 12.sp) }
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(InkPrimary)
                            .clickable(onClick = onNext)
                            .padding(horizontal = 18.dp, vertical = 9.dp)
                    ) { Text("下一条", color = CinemaVoid, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                }
            }
        }

        if (!chrome.clean) {
            HeartBurstOverlay(heartEvent)
            DoubleTapSeekOverlay(seekRipple)
        }

        PlayerHudOverlay(
            holding = holding,
            hud = hud,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .displayCutoutPadding()
                .statusBarsPadding()
                .padding(top = 52.dp)
        )
    }

    if (controls) {
        PlayerOptions(
            item = item,
            rate = rate,
            resolutionTag = resolutionTag,
            ambilight = ambilight,
            onAmbilight = { enabled ->
                ambilight = enabled
                prefs.edit().putBoolean("ambilight", enabled).apply()
                pulse()
            },
            onDismiss = { controls = false },
            onRate = { rate = it; player.rate(it); pulse() },
            onHide = { controls = false; currentHidden(item) },
            onTracks = { controls = false; tracks = true },
            onFull = { controls = false; fullscreen(!chrome.fullscreen) },
            onClean = { controls = false; chrome.clean = true; pulse() },
            onPip = {
                controls = false
                runCatching { activity.enterPictureInPictureMode(PictureInPictureParams.Builder().build()) }
                    .onFailure { currentMessage("当前设备暂时无法开启画中画") }
            }
        )
    }

    if (tracks) {
        val currentAudio = player.player.audioTrack
        val currentSpu = player.player.spuTrack
        val audioTracks = player.player.audioTracks?.filter { it.id >= 0 }.orEmpty()
        val spuTracks = player.player.spuTracks?.filter { it.id >= 0 }.orEmpty()
        val externalTracks = buildList {
            val array = information?.optJSONArray("tracks")
            if (array != null) {
                for (index in 0 until array.length()) {
                    val track = array.getJSONObject(index)
                    if (track.optString("kind") == "external") add(track)
                }
            }
        }

        ModalBottomSheet(
            onDismissRequest = { tracks = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceQuiet,
            contentColor = InkPrimary,
            tonalElevation = 0.dp,
            dragHandle = {
                Box(
                    Modifier
                        .padding(vertical = 12.dp)
                        .size(width = 36.dp, height = 3.5.dp)
                        .clip(CircleShape)
                        .background(Champagne.copy(alpha = 0.35f))
                )
            }
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 30.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Text("字幕与音轨", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)

                if (audioTracks.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("音轨", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Column(Modifier.tonalSurface(RoundedCornerShape(14.dp), fill = SurfaceRaised)) {
                            audioTracks.forEachIndexed { idx, track ->
                                TrackOptionRow(
                                    label = track.name.ifBlank { "音轨 ${idx + 1}" },
                                    selected = track.id == currentAudio,
                                    onClick = { player.player.setAudioTrack(track.id); pulse(); tracks = false }
                                )
                                if (idx < audioTracks.lastIndex) HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 16.dp))
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("字幕", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Column(Modifier.tonalSurface(RoundedCornerShape(14.dp), fill = SurfaceRaised)) {
                        TrackOptionRow(
                            label = "关闭字幕",
                            selected = currentSpu < 0,
                            onClick = { player.player.setSpuTrack(-1); pulse(); tracks = false }
                        )
                        spuTracks.forEach { track ->
                            HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 16.dp))
                            TrackOptionRow(
                                label = "内嵌 · ${track.name.ifBlank { "默认" }}",
                                selected = track.id == currentSpu,
                                onClick = { player.player.setSpuTrack(track.id); pulse(); tracks = false }
                            )
                        }
                        externalTracks.forEach { track ->
                            val trackId = track.getString("id")
                            val lang = track.optString("language").ifEmpty { "默认" }
                            val codec = track.optString("codec").uppercase()
                            val loadingThis = downloadingSubId == trackId
                            HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 16.dp))
                            TrackOptionRow(
                                label = "外挂 · $lang" + if (codec.isNotEmpty()) " ($codec)" else "",
                                selected = false,
                                loading = loadingThis,
                                onClick = {
                                    if (downloadingSubId.isNotEmpty()) return@TrackOptionRow
                                    downloadingSubId = trackId
                                    scope.launch {
                                        try {
                                            val file = java.io.File.createTempFile("lvf-sub-", ".${track.getString("codec")}", activity.cacheDir)
                                            subtitleFiles.add(file)
                                            api.downloadSubtitle(item.assetId, trackId, file)
                                            player.player.addSlave(IMedia.Slave.Type.Subtitle, android.net.Uri.fromFile(file), true)
                                            pulse(); tracks = false
                                        } catch (e: Exception) {
                                            if (e is CancellationException) throw e
                                            currentMessage("字幕暂时无法加载")
                                        } finally {
                                            downloadingSubId = ""
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackOptionRow(
    label: String,
    selected: Boolean,
    loading: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !loading, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            color = if (selected) InkPrimary else InkSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        when {
            loading -> CircularProgressIndicator(Modifier.size(16.dp), color = Champagne, strokeWidth = 1.8.dp)
            selected -> Icon(AppIcons.Check, null, tint = Champagne, modifier = Modifier.size(17.dp))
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
