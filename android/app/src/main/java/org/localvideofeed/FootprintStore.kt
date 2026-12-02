package org.localvideofeed

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.UUID

internal data class Footprint(val id: String, val assetId: String, val segmentId: String,
    val title: String, val startMs: Long, val endMs: Long, val durationMs: Long,
    val positionMs: Long, val visitedAt: Long, val hasImage: Boolean) {
    fun asItem() = FeedItem(segmentId, assetId, title, startMs, endMs, durationMs,
        "/api/v1/assets/$assetId/stream", false, false, positionMs)
}
internal data class CacheStats(val visits: Int = 0, val images: Int = 0, val imageBytes: Long = 0, val subtitleBytes: Long = 0, val videoBytes: Long = 0)

internal class FootprintStore(context: Context) : SQLiteOpenHelper(context.applicationContext, "footprints.db", null, 1) {
    private val app = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Mutex()
    val revision = MutableStateFlow(0)
    val error = MutableStateFlow("")
    @Volatile private var cacheGeneration = 0
    @Volatile private var historyGeneration = 0
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE visits(id TEXT PRIMARY KEY,server TEXT NOT NULL,asset TEXT NOT NULL,segment TEXT NOT NULL,title TEXT NOT NULL,start_ms INTEGER NOT NULL,end_ms INTEGER NOT NULL,duration_ms INTEGER NOT NULL,position_ms INTEGER NOT NULL,visited_at INTEGER NOT NULL,image BLOB)")
        db.execSQL("CREATE INDEX visits_server_time ON visits(server,visited_at DESC)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    private fun serverKey(base: String) = MessageDigest.getInstance("SHA-256").digest(base.toByteArray()).joinToString("") { "%02x".format(it) }
    fun record(base: String, item: FeedItem, position: Long, image: Bitmap?) {
        val capturedCache = cacheGeneration
        val capturedHistory = historyGeneration
        scope.launch {
            try {
                val bytes = image?.let { bitmap -> ByteArrayOutputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 72, out); out.toByteArray() } }
                lock.withLock {
                    if (capturedHistory != historyGeneration) return@withLock
                    val db = writableDatabase
                    db.beginTransaction()
                    try {
                        val v = ContentValues().apply {
                            put("id", UUID.randomUUID().toString()); put("server", serverKey(base)); put("asset", item.assetId)
                            put("segment", item.segmentId); put("title", item.title); put("start_ms", item.startMs)
                            put("end_ms", item.endMs); put("duration_ms", item.durationMs)
                            put("position_ms", position.coerceIn(0, item.durationMs)); put("visited_at", System.currentTimeMillis())
                            if (bytes != null && bytes.size <= 256 * 1024 && capturedCache == cacheGeneration) put("image", bytes)
                        }
                        db.insertOrThrow("visits", null, v)
                        db.execSQL("DELETE FROM visits WHERE id NOT IN (SELECT id FROM visits ORDER BY visited_at DESC,rowid DESC LIMIT 200)")
                        var used = 0L
                        val trim = mutableListOf<String>()
                        db.rawQuery("SELECT id,length(image) FROM visits WHERE image IS NOT NULL ORDER BY visited_at DESC,rowid DESC", null).use { c ->
                            while (c.moveToNext()) { used += c.getLong(1); if (used > 32L * 1024 * 1024) trim.add(c.getString(0)) }
                        }
                        trim.forEach { db.execSQL("UPDATE visits SET image=NULL WHERE id=?", arrayOf(it)) }
                        db.setTransactionSuccessful()
                    } finally { db.endTransaction() }
                    revision.value++
                }
            } catch (_: Exception) {
                // Cache failure must never stop playback (for example, full storage).
                error.value = "足迹暂未保存，请检查本机存储空间"
            } finally { image?.recycle() }
        }
    }
    suspend fun list(base: String): List<Footprint> = withContext(Dispatchers.IO) { lock.withLock {
        val result = mutableListOf<Footprint>()
        readableDatabase.rawQuery("SELECT id,asset,segment,title,start_ms,end_ms,duration_ms,position_ms,visited_at,image IS NOT NULL FROM visits WHERE server=? ORDER BY visited_at DESC,rowid DESC", arrayOf(serverKey(base))).use { c ->
            while (c.moveToNext()) result.add(Footprint(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getLong(4),c.getLong(5),c.getLong(6),c.getLong(7),c.getLong(8),c.getInt(9)!=0))
        }
        result
    } }
    suspend fun thumbnail(id: String): Bitmap? = withContext(Dispatchers.IO) { lock.withLock {
        readableDatabase.rawQuery("SELECT image FROM visits WHERE id=?", arrayOf(id)).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getBlob(0).let { BitmapFactory.decodeByteArray(it,0,it.size) } else null
        }
    } }
    suspend fun thumbnailForAsset(base: String, assetId: String): Bitmap? = withContext(Dispatchers.IO) { lock.withLock {
        readableDatabase.rawQuery(
            "SELECT image FROM visits WHERE server=? AND asset=? AND image IS NOT NULL ORDER BY visited_at DESC,rowid DESC LIMIT 1",
            arrayOf(serverKey(base), assetId)
        ).use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getBlob(0).let { BitmapFactory.decodeByteArray(it, 0, it.size) } else null
        }
    } }
    suspend fun stats(): CacheStats = withContext(Dispatchers.IO) { lock.withLock {
        readableDatabase.rawQuery("SELECT count(*),count(image),COALESCE(sum(length(image)),0) FROM visits", null).use { c ->
            c.moveToFirst(); CacheStats(c.getInt(0),c.getInt(1),c.getLong(2),app.cacheDir.listFiles()?.filter { it.name.startsWith("lvf-sub-") }?.sumOf { it.length() } ?: 0,
                VideoDataCache.bytes(java.io.File(app.cacheDir, "video-blocks")))
        }
    } }
    suspend fun clear(all: Boolean) = withContext(Dispatchers.IO) { lock.withLock {
        cacheGeneration++
        if (all) historyGeneration++
        writableDatabase.execSQL(if (all) "DELETE FROM visits" else "UPDATE visits SET image=NULL")
        writableDatabase.execSQL("VACUUM")
        app.cacheDir.listFiles()?.filter { it.name.startsWith("lvf-sub-") }?.forEach { it.delete() }
        VideoDataCache.clearDirectory(java.io.File(app.cacheDir, "video-blocks"))
        revision.value++
    } }
}
