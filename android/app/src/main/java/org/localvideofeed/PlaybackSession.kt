package org.localvideofeed

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.videolan.libvlc.LibVLC
import java.io.Closeable
import java.io.File

internal val LocalPlaybackSession = staticCompositionLocalOf<PlaybackSession?> { null }

/** One native library per connection; decoding still belongs only to the visible video. */
internal class PlaybackSession(context: Context, private val api: Api) : Closeable {
    val vlc = LibVLC(context.applicationContext, arrayListOf("--network-caching=350"))
    val cache = runCatching { VideoDataCache(File(context.cacheDir, "video-blocks"), api.token) }.getOrNull()
    suspend fun mediaUrl(item: FeedItem): String = withContext(Dispatchers.IO) {
        val original = api.base + item.streamUrl
        runCatching { cache?.url(original) }.getOrNull() ?: original
    }
    fun prefetch(item: FeedItem, keepGoing: () -> Boolean) {
        runCatching { cache?.prefetch(api.base + item.streamUrl, item.startMs, item.durationMs, keepGoing) }
    }
    override fun close() { cache?.close(); vlc.release() }
}
