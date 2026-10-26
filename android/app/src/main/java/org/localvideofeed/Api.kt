package org.localvideofeed

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class FeedItem(
    val segmentId: String, val assetId: String, val title: String,
    val startMs: Long, val endMs: Long, val durationMs: Long,
    val streamUrl: String, val liked: Boolean, val favorite: Boolean, val positionMs: Long, val hidden: Boolean = false
)
data class FeedPage(val items: List<FeedItem>, val cursor: String)
class Api(base: String, val token: String) {
    val base: String = base.trim().trimEnd('/').also {
        val uri = URI(it)
        require(uri.scheme in listOf("http", "https") && !uri.host.isNullOrBlank() && uri.rawUserInfo == null && uri.query == null && uri.fragment == null && uri.path.isNullOrEmpty()) { "请输入 http://局域网IP:8090" }
    }
    private fun connection(path: String, method: String): HttpURLConnection = (URL(base + path).openConnection() as HttpURLConnection).apply {
        requestMethod = method; connectTimeout = 8_000; readTimeout = 15_000
        instanceFollowRedirects = false
        if (token.isNotEmpty()) setRequestProperty("Authorization", "Bearer $token")
    }
    suspend fun request(path: String, method: String = "GET", body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val c = connection(path, method)
        try {
            if (body != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(body.toString().toByteArray()) } }
            val code = c.responseCode
            if (code !in 200..299) throw IllegalStateException(when (code) { 401 -> "访问令牌不正确"; 410 -> "Feed 已过期，请刷新"; 404 -> "媒体已离线或文件不存在"; else -> "服务请求失败 ($code)" })
            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }
    suspend fun feed(cursor: String = ""): FeedPage {
        val json = request("/api/v1/feed?limit=25" + if (cursor.isEmpty()) "" else "&cursor=$cursor")
        val items = json.getJSONArray("items")
        return FeedPage((0 until items.length()).map { i -> val j = items.getJSONObject(i)
            FeedItem(j.getString("segmentId"), j.getString("assetId"), j.getString("title"), j.getLong("startMs"), j.getLong("endMs"), j.getLong("durationMs"), j.getString("streamUrl"), j.getBoolean("liked"), j.getBoolean("favorite"), j.optLong("positionMs"))
        }, json.getString("nextCursor"))
    }
    suspend fun progress(item: FeedItem, position: Long) = request("/api/v1/assets/${item.assetId}/progress", "PUT", JSONObject().put("positionMs", position.coerceIn(0, item.durationMs)).put("completed", position >= item.durationMs - 1000))
    suspend fun reaction(item: FeedItem, kind: String, value: Boolean) = request("/api/v1/assets/${item.assetId}/$kind", "PUT", JSONObject().put("value", value))
    suspend fun exposure(item: FeedItem) = request("/api/v1/segments/${item.segmentId}/exposure", "PUT", JSONObject().put("completed", true))
    suspend fun downloadSubtitle(assetId: String, trackId: String, file: java.io.File) = withContext(Dispatchers.IO) {
        val c = connection("/api/v1/assets/$assetId/subtitles/$trackId", "GET")
        try { check(c.responseCode == 200) { "字幕下载失败" }; c.inputStream.use { input -> file.outputStream().use { output -> input.copyTo(output) } } } finally { c.disconnect() }
    }
}
