package org.localvideofeed

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import org.videolan.libvlc.Dialog
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

interface PlaybackEngine {
    val timeMs: Long
    val playing: Boolean
    fun open(url: String, token: String, startMs: Long)
    fun seek(positionMs: Long)
    fun toggle()
    fun play()
    fun pause()
    fun rate(value: Float)
    fun release()
}
class VlcEngine(context: Context, private val onError: () -> Unit, sharedVlc: LibVLC? = null) : PlaybackEngine {
    private val ownsVlc = sharedVlc == null
    private val vlc = sharedVlc ?: LibVLC(context, arrayListOf("--network-caching=350"))
    val player = MediaPlayer(vlc)
    private var attached = false
    private var authToken = ""
    private var authAttempts = 0
    private var mediaUrl = ""
    private var ended = false
    private val position = PlaybackPosition()
    private var appliedStart = false
    private var layout: VLCVideoLayout? = null
    private var selectedRate = 1f
    private val dialogs = object : Dialog.Callbacks {
        // Dialog callbacks are process-global: an old input can report here after a swipe.
        // Use this player's EncounteredError event to identify actual playback failures.
        override fun onDisplay(dialog: Dialog.ErrorMessage) = Unit
        override fun onDisplay(dialog: Dialog.LoginDialog) {
            if (authToken.isNotEmpty() && authAttempts++ < 3) dialog.postLogin("lvf", authToken, false)
            else { dialog.dismiss(); onError() }
        }
        override fun onDisplay(dialog: Dialog.QuestionDialog) { dialog.dismiss() }
        override fun onDisplay(dialog: Dialog.ProgressDialog) { dialog.dismiss() }
        override fun onCanceled(dialog: Dialog) {}
        override fun onProgressUpdate(dialog: Dialog.ProgressDialog) {}
    }
    companion object { private var dialogOwner: VlcEngine? = null }
    override val timeMs get(): Long {
        return position.read(player.time, ended, player.isPlaying, SystemClock.elapsedRealtime())
    }
    override val playing get() = player.isPlaying
    val positionReady get() = position.ready
    val hasEnded get() = ended
    init { player.setEventListener {
        when (it.type) {
            MediaPlayer.Event.EncounteredError -> onError()
            MediaPlayer.Event.EndReached -> { position.finish(player.length); ended = true }
            MediaPlayer.Event.TimeChanged -> {
                // setTime updates the getter before the decoder has actually sought.
                // Only a native playback timestamp acknowledges the requested position.
                position.onNativeTime(it.timeChanged, SystemClock.elapsedRealtime())
            }
            MediaPlayer.Event.Playing, MediaPlayer.Event.SeekableChanged -> {
                position.pendingTarget?.let { if (!appliedStart && player.isSeekable) { appliedStart = true; player.time = it } }
                if (it.type == MediaPlayer.Event.Playing) player.setRate(selectedRate)
            }
        }
    } }
    fun attach(view: VLCVideoLayout) { layout = view; player.attachViews(view, null, false, true); attached = true }
    override fun open(url: String, token: String, startMs: Long) {
        mediaUrl = url; ended = false
        position.reset(startMs, SystemClock.elapsedRealtime()); appliedStart = false
        authToken = token; authAttempts = 0
        Dialog.setCallbacks(vlc, dialogs); dialogOwner = this
        val media = Media(vlc, Uri.parse(url)).apply {
            setHWDecoderEnabled(true, false)
            addOption(":start-time=${startMs / 1000.0}")
        }
        player.media = media; media.release(); player.play()
    }
    override fun seek(positionMs: Long) {
        val target = positionMs.coerceAtLeast(0)
        if (ended) open(mediaUrl, authToken, target) else { position.request(target, SystemClock.elapsedRealtime()); appliedStart = true; player.time = target }
    }
    override fun play() { if (ended) open(mediaUrl, authToken, 0) else player.play() }
    override fun toggle() { if (playing) player.pause() else play() }
    fun captureFrame(contentAspect: Float): Bitmap? {
        if (!position.ready) return null
        fun texture(view: View): TextureView? {
            if (view is TextureView) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) texture(view.getChildAt(i))?.let { return it }
            return null
        }
        val view = layout?.let { texture(it) } ?: return null
        if (!view.isAvailable || view.width <= 0 || view.height <= 0) return null
        return runCatching {
            // TextureView includes the letterbox. Keep the actual picture large in history.
            val aspect = contentAspect.takeIf { it.isFinite() && it > 0 } ?: 16f / 9f
            val crop = player.videoScale == MediaPlayer.ScaleType.SURFACE_BEST_FIT
            val pictureWidth = if (crop) minOf(view.width.toFloat(), view.height * aspect) else view.width.toFloat()
            val pictureHeight = if (crop) minOf(view.height.toFloat(), view.width / aspect) else view.height.toFloat()
            val scale = minOf(480f / maxOf(pictureWidth, pictureHeight), 2048f / maxOf(view.width, view.height))
            val bitmap = view.getBitmap((view.width * scale).toInt().coerceAtLeast(1), (view.height * scale).toInt().coerceAtLeast(1)) ?: return@runCatching null
            val w = (pictureWidth * scale).toInt().coerceIn(1, bitmap.width)
            val h = (pictureHeight * scale).toInt().coerceIn(1, bitmap.height)
            val result = Bitmap.createBitmap(bitmap, (bitmap.width - w) / 2, (bitmap.height - h) / 2, w, h)
            if (result !== bitmap) bitmap.recycle()
            result
        }.getOrNull()
    }
    /** Lightweight 96px sample for 60fps-friendly real-time Ambilight halo bleeding. */
    fun captureAmbientFrame(contentAspect: Float): Bitmap? {
        if (!position.ready) return null
        fun texture(view: View): TextureView? {
            if (view is TextureView) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) texture(view.getChildAt(i))?.let { return it }
            return null
        }
        val view = layout?.let { texture(it) } ?: return null
        if (!view.isAvailable || view.width <= 0 || view.height <= 0) return null
        return runCatching {
            val aspect = contentAspect.takeIf { it.isFinite() && it > 0 } ?: 16f / 9f
            val crop = player.videoScale == MediaPlayer.ScaleType.SURFACE_BEST_FIT
            val pictureWidth = if (crop) minOf(view.width.toFloat(), view.height * aspect) else view.width.toFloat()
            val pictureHeight = if (crop) minOf(view.height.toFloat(), view.width / aspect) else view.height.toFloat()
            val scale = minOf(96f / maxOf(pictureWidth, pictureHeight), 256f / maxOf(view.width, view.height))
            val bitmap = view.getBitmap((view.width * scale).toInt().coerceAtLeast(1), (view.height * scale).toInt().coerceAtLeast(1)) ?: return@runCatching null
            val w = (pictureWidth * scale).toInt().coerceIn(1, bitmap.width)
            val h = (pictureHeight * scale).toInt().coerceIn(1, bitmap.height)
            val result = Bitmap.createBitmap(bitmap, (bitmap.width - w) / 2, (bitmap.height - h) / 2, w, h)
            if (result !== bitmap) bitmap.recycle()
            result
        }.getOrNull()
    }
    override fun pause() = player.pause()
    override fun rate(value: Float) { selectedRate = value; player.setRate(value) }
    override fun release() { if (dialogOwner === this) { Dialog.setCallbacks(vlc, null); dialogOwner = null }; authToken = ""; player.setEventListener(null); player.stop(); if (attached) player.detachViews(); player.release(); if (ownsVlc) vlc.release() }
}
