package org.localvideofeed

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger

class VideoDataCacheTest {
    @get:Rule val folder = TemporaryFolder()
    private fun value(offset: Long) = (offset % 251).toByte()

    private fun exercise(size: Long = 4 * VideoDataCache.BLOCK, budget: Long = 64L * 1024 * 1024,
        test: (VideoDataCache, String, AtomicInteger) -> Unit) {
        val reads = AtomicInteger()
        val origin = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        Thread({
            while (!origin.isClosed) {
                try {
                    origin.accept().use { socket ->
                        val reader = socket.getInputStream().bufferedReader(Charsets.US_ASCII)
                        val method = reader.readLine().substringBefore(' ')
                        val headers = mutableMapOf<String, String>()
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (line.isEmpty()) break
                            headers[line.substringBefore(':').lowercase()] = line.substringAfter(':').trim()
                        }
                        val out = socket.getOutputStream()
                        fun header(code: String, length: Long, range: String = "") {
                            out.write(("HTTP/1.1 $code\r\nConnection: close\r\nContent-Type: video/mp4\r\nETag: \"content-v1\"\r\nContent-Length: $length\r\n$range\r\n").toByteArray(Charsets.US_ASCII))
                        }
                        if (headers["authorization"] != "Bearer private-token") header("401 Unauthorized", 0)
                        else if (method == "HEAD") header("200 OK", size)
                        else {
                            reads.incrementAndGet()
                            val (start, end) = VideoDataCache.parseRange(headers["range"], size)!!
                            header("206 Partial Content", end - start + 1, "Content-Range: bytes $start-$end/$size\r\n")
                            out.write(ByteArray((end - start + 1).toInt()) { index -> value(start + index) })
                        }
                        out.flush()
                    }
                } catch (_: Exception) { if (origin.isClosed) break }
            }
        }, "fake-video-origin").apply { isDaemon = true; start() }
        val cache = VideoDataCache(folder.newFolder(), "private-token", budget)
        try { test(cache, "http://127.0.0.1:${origin.localPort}/stream", reads) }
        finally { cache.close(); origin.close() }
    }

    private fun request(url: String, range: String): Pair<Int, ByteArray> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 2_000; c.readTimeout = 4_000
        c.setRequestProperty("Range", range)
        return try { c.responseCode to if (c.responseCode == 206) c.inputStream.use { it.readBytes() } else ByteArray(0) }
        finally { c.disconnect() }
    }

    @Test fun revisitingVideoUsesCachedBytes() = exercise { cache, source, reads ->
        val url = cache.url(source)
        val first = request(url, "bytes=1000-1999")
        assertEquals(206, first.first)
        assertArrayEquals(ByteArray(1000) { value(1000L + it) }, first.second)
        assertEquals(1, reads.get())
        assertArrayEquals(first.second, request(url, "bytes=1000-1999").second)
        assertEquals(1, reads.get())
        assertTrue(cache.hits.get() > 0)
    }

    @Test fun largeFileOffsetsKeepAll64Bits() = exercise(size = 5L * 1024 * 1024 * 1024) { cache, source, _ ->
        val offset = 4L * 1024 * 1024 * 1024 + 731
        val result = request(cache.url(source), "bytes=$offset-${offset + 999}")
        assertEquals(206, result.first)
        assertArrayEquals(ByteArray(1000) { value(offset + it) }, result.second)
    }

    @Test fun suffixAndCrossBlockRangesAreExact() = exercise { cache, source, _ ->
        val url = cache.url(source)
        val offset = VideoDataCache.BLOCK - 13
        assertArrayEquals(ByteArray(40) { value(offset + it) }, request(url, "bytes=$offset-${offset + 39}").second)
        val suffix = request(url, "bytes=-23")
        assertArrayEquals(ByteArray(23) { value(4 * VideoDataCache.BLOCK - 23 + it) }, suffix.second)
        assertEquals(416, request(url, "bytes=${4 * VideoDataCache.BLOCK}-").first)
    }

    @Test fun preloadIsBoundedAndClearRemovesVideoCache() = exercise(budget = VideoDataCache.BLOCK * 2) { cache, source, reads ->
        cache.prefetch(source, 80_000, 120_000)
        assertTrue(reads.get() in 2..4)
        val dir = folder.root.listFiles()!!.single()
        assertTrue(VideoDataCache.bytes(dir) <= VideoDataCache.BLOCK * 2)
        cache.clear()
        assertEquals(0L, VideoDataCache.bytes(dir))
    }

    @Test fun closedCacheCanBeReadByANewSession() = exercise { cache, source, reads ->
        request(cache.url(source), "bytes=80-90")
        val before = reads.get()
        cache.close()
        VideoDataCache(folder.root.listFiles()!!.single(), "private-token").use { next ->
            assertArrayEquals(ByteArray(11) { value(80L + it) }, request(next.url(source), "bytes=80-90").second)
            assertEquals(before, reads.get())
        }
    }

    @Test fun rangeParserRejectsMalformedOrOverflowingRanges() {
        assertNull(VideoDataCache.parseRange("bytes=0-1,4-5", 10))
        assertNull(VideoDataCache.parseRange("bytes=-0", 10))
        assertNull(VideoDataCache.parseRange("bytes=9223372036854775808-", 10))
        assertNull(VideoDataCache.parseRange("bytes=8-2", 10))
        assertEquals(8L to 9L, VideoDataCache.parseRange("bytes=8-999", 10))
    }
}
