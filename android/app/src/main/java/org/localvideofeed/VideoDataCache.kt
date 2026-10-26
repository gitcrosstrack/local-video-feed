package org.localvideofeed

import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.atomic.AtomicLong

/** A bounded, private Range cache. Only the active decoder plays; prefetch never opens a player. */
internal class VideoDataCache(private val directory: File, private val token: String,
    private val maxBytes: Long = 64L * 1024 * 1024) : Closeable {
    private data class Entry(val source: String, val id: String, val length: Long, val type: String,
        val etag: String, val modified: String, val created: Long = System.currentTimeMillis())
    private val entries = ConcurrentHashMap<String, Entry>()
    private val sources = ConcurrentHashMap<String, Entry>()
    private val stripes = Array(32) { Any() }
    private val disk = Any()
    private val generation = AtomicLong()
    private val transfers = Semaphore(2, true)
    private val workers = Executors.newFixedThreadPool(3) { r -> Thread(r, "lvf-video-cache").apply { isDaemon = true } }
    private val server = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
    private val sockets = ConcurrentHashMap.newKeySet<Socket>()
    @Volatile private var closed = false
    val hits = AtomicLong()
    val misses = AtomicLong()

    init {
        directory.mkdirs()
        Thread({
            while (!closed) {
                try {
                    val socket = server.accept()
                    sockets.add(socket)
                    workers.execute { socket.use { runCatching { serve(it) } }; sockets.remove(socket) }
                } catch (_: Exception) { if (closed) break }
            }
        }, "lvf-video-accept").apply { isDaemon = true; start() }
    }

    private fun connection(source: String, method: String) = (URL(source).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 4_000; readTimeout = 8_000
        instanceFollowRedirects = false
        setRequestProperty("Accept-Encoding", "identity")
        if (token.isNotEmpty()) setRequestProperty("Authorization", "Bearer $token")
    }

    private fun entry(source: String): Entry {
        check(!closed)
        sources[source]?.takeIf { System.currentTimeMillis() - it.created < 120_000 }?.let { return it }
        val c = connection(source, "HEAD")
        try {
            check(c.responseCode == 200) { "Video headers unavailable" }
            val length = c.getHeaderField("Content-Length")?.toLongOrNull() ?: 0
            check(length > 0) { "Video length unavailable" }
            val etag = c.getHeaderField("ETag").orEmpty()
            val modified = c.getHeaderField("Last-Modified").orEmpty()
            val id = MessageDigest.getInstance("SHA-256").digest("$source\n$token\n$etag\n$modified\n$length".toByteArray())
                .joinToString("") { "%02x".format(it) }
            return Entry(source, id, length, c.contentType ?: "application/octet-stream", etag, modified).also {
                entries[id] = it; sources[source] = it
            }
        } finally { c.disconnect() }
    }

    fun url(source: String): String = entry(source).let { "http://127.0.0.1:${server.localPort}/video/${it.id}" }

    /** Warm container headers/tail and an estimated seek region, never download an entire large file. */
    fun prefetch(source: String, positionMs: Long, durationMs: Long, keepGoing: () -> Boolean = { true }) {
        val e = entry(source)
        val last = (e.length - 1) / BLOCK
        val estimated = if (durationMs > 0) ((positionMs.toDouble() / durationMs) * e.length).toLong() / BLOCK else 0
        for (index in linkedSetOf(0L, 1L.coerceAtMost(last), last, estimated.coerceIn(0, last))) {
            if (!keepGoing() || closed) break
            block(e, index)
        }
    }

    private fun block(e: Entry, index: Long): ByteArray = synchronized(stripes[(e.id.hashCode() xor index.hashCode()).ushr(1) % stripes.size]) outer@ {
        check(!closed)
        val start = index * BLOCK
        val count = minOf(BLOCK, e.length - start).toInt()
        require(count > 0)
        val file = File(directory, "${e.id}-$index.block")
        val cached = synchronized(disk) {
            if (file.length() == count.toLong()) {
                val data = runCatching { file.readBytes() }.getOrNull()
                if (data?.size == count) {
                    file.setLastModified(System.currentTimeMillis()); hits.incrementAndGet()
                    return@synchronized data
                }
            }
            null
        }
        if (cached != null) return@outer cached
        val currentGeneration = generation.get()
        transfers.acquire()
        val data: ByteArray
        try {
            val c = connection(e.source, "GET")
            try {
                c.setRequestProperty("Range", "bytes=$start-${start + count - 1}")
                if (e.etag.isNotEmpty()) c.setRequestProperty("If-Range", e.etag)
                check(c.responseCode == 206 && c.getHeaderField("Content-Range") == "bytes $start-${start + count - 1}/${e.length}") { "Video range changed" }
                data = ByteArray(count)
                c.inputStream.use { input ->
                    var offset = 0
                    while (offset < count) {
                        val n = input.read(data, offset, count - offset)
                        if (n < 0) throw IOException("Incomplete video range")
                        offset += n
                    }
                }
                misses.incrementAndGet()
            } finally { c.disconnect() }
        } finally { transfers.release() }
        synchronized(disk) {
            // Disk pressure must not prevent playback; streamed bytes still work without caching.
            if (!closed && generation.get() == currentGeneration) runCatching {
                directory.mkdirs()
                file.writeBytes(data)
                file.setLastModified(System.currentTimeMillis())
                var used = bytes(directory)
                directory.listFiles()?.filter { it.name.endsWith(".block") }?.sortedBy { it.lastModified() }?.forEach {
                    if (used > maxBytes && it != file) { val length = it.length(); if (it.delete()) used -= length }
                }
            }
        }
        data
    }

    private fun serve(socket: Socket) {
        socket.soTimeout = 8_000
        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
        val first = reader.readLine()?.split(' ') ?: return
        val headers = mutableMapOf<String, String>()
        var used = 0
        while (true) {
            val line = reader.readLine() ?: return
            used += line.length
            if (used > 8192) return
            if (line.isEmpty()) break
            val separator = line.indexOf(':')
            if (separator > 0) headers[line.substring(0, separator).lowercase()] = line.substring(separator + 1).trim()
        }
        val output = socket.getOutputStream()
        fun reply(code: String, extra: String = "Content-Length: 0\r\n") {
            output.write("HTTP/1.1 $code\r\nConnection: close\r\n$extra\r\n".toByteArray(Charsets.US_ASCII)); output.flush()
        }
        val e = first.getOrNull(1)?.removePrefix("/video/")?.let { entries[it] }
        if (e == null) { reply("404 Not Found"); return }
        if (first[0] !in listOf("GET", "HEAD")) { reply("405 Method Not Allowed"); return }
        val requested = headers["range"]
        val range = parseRange(requested, e.length)
        if (range == null) { reply("416 Range Not Satisfiable", "Content-Length: 0\r\nContent-Range: bytes */${e.length}\r\n"); return }
        val (start, end) = range
        fun safe(value: String) = value.replace("\r", "").replace("\n", "")
        val response = buildString {
            append("Content-Length: ${end - start + 1}\r\nContent-Type: ${safe(e.type)}\r\nAccept-Ranges: bytes\r\n")
            if (e.etag.isNotEmpty()) append("ETag: ${safe(e.etag)}\r\n")
            if (requested != null) append("Content-Range: bytes $start-$end/${e.length}\r\n")
        }
        reply(if (requested != null) "206 Partial Content" else "200 OK", response)
        if (first[0] == "HEAD") return
        var position = start
        while (!closed && position <= end) {
            val data = block(e, position / BLOCK)
            val offset = (position % BLOCK).toInt()
            val count = minOf(data.size - offset.toLong(), end - position + 1).toInt()
            output.write(data, offset, count); output.flush()
            position += count
        }
    }

    fun clear() = synchronized(disk) { generation.incrementAndGet(); clearDirectory(directory) }

    override fun close() {
        closed = true; generation.incrementAndGet()
        server.close(); sockets.forEach { runCatching { it.close() } }; workers.shutdownNow()
        entries.clear(); sources.clear()
    }

    companion object {
        const val BLOCK = 512L * 1024
        fun bytes(directory: File): Long = directory.listFiles()?.filter { it.name.endsWith(".block") }?.sumOf { it.length() } ?: 0
        fun clearDirectory(directory: File) { directory.listFiles()?.filter { it.name.endsWith(".block") }?.forEach { it.delete() } }
        fun parseRange(value: String?, length: Long): Pair<Long, Long>? {
            if (length <= 0) return null
            if (value == null) return 0L to length - 1
            val match = Regex("bytes=(\\d*)-(\\d*)").matchEntire(value) ?: return null
            val (left, right) = match.destructured
            if (left.isEmpty()) {
                val suffix = right.toLongOrNull()?.takeIf { it > 0 } ?: return null
                return (length - suffix).coerceAtLeast(0) to length - 1
            }
            val start = left.toLongOrNull()?.takeIf { it in 0 until length } ?: return null
            val end = if (right.isEmpty()) length - 1 else right.toLongOrNull()?.coerceAtMost(length - 1) ?: return null
            return if (end >= start) start to end else null
        }
    }
}
