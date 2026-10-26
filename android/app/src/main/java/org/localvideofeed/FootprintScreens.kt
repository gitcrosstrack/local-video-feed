package org.localvideofeed

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable internal fun FootprintScreen(entries: List<Footprint>, store: FootprintStore, revision: Int,
    select: (Footprint) -> Unit, resume: () -> Unit, cache: () -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(top = 90.dp),contentPadding = PaddingValues(horizontal = 22.dp,vertical = 16.dp),verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = resume) { Text("影片进度",color = Color.White,fontSize = 12.sp) }
                TextButton(onClick = cache) { Text("缓存管理",color = Muted,fontSize = 12.sp) }
            }
        }
        if (entries.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 60.dp),horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Outlined.History,null,tint = Muted,modifier = Modifier.size(32.dp))
                Text("开始刷视频，足迹会自动留在这里",color = Muted,fontSize = 12.sp,modifier = Modifier.padding(top = 18.dp))
            }
        }
        items(entries,key = { it.id }) { entry ->
            val bitmap by produceState<Bitmap?>(null, entry.id, revision, entry.hasImage) {
                value = if (entry.hasImage) store.thumbnail(entry.id) else null
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).clickable { select(entry) }) {
                Box(Modifier.fillMaxWidth().height(160.dp).background(Color(0xFF101114)),contentAlignment = Alignment.Center) {
                    bitmap?.let { Image(it.asImageBitmap(),entry.title,Modifier.fillMaxSize(),contentScale = ContentScale.Fit) }
                        ?: Icon(Icons.Outlined.Movie,null,tint = Muted.copy(alpha = .45f),modifier = Modifier.size(32.dp))
                    Text(timeText(entry.positionMs),color = Color.White,fontSize = 11.sp,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp).clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .7f)).padding(horizontal = 8.dp,vertical = 4.dp))
                }
                Column(Modifier.padding(14.dp),verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(entry.title.replace('_',' '),color = Color.White,fontSize = 14.sp,fontWeight = FontWeight.Medium,maxLines = 2,overflow = TextOverflow.Ellipsis)
                    Text("${timeText(entry.startMs)}–${timeText(entry.endMs)}",color = Muted,fontSize = 11.sp)
                    Text(SimpleDateFormat("MM-dd HH:mm:ss",Locale.getDefault()).format(Date(entry.visitedAt)),color = Muted.copy(alpha = .65f),fontSize = 10.sp)
                }
            }
        }
    }
}
@Composable internal fun CacheScreen(stats: CacheStats, feedback: Boolean, setFeedback: (Boolean) -> Unit,
    busy: Boolean, clear: (Boolean) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(top = 102.dp,start = 24.dp,end = 24.dp).verticalScroll(rememberScrollState()),verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(20.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${stats.visits} 条足迹 · ${stats.images} 张截图",color = Color.White,fontSize = 15.sp)
            Text("截图 ${bytesText(stats.imageBytes)}   字幕 ${bytesText(stats.subtitleBytes)}",color = Muted,fontSize = 12.sp)
            Text("视频 ${bytesText(stats.videoBytes)} / 64 MiB",color = Muted,fontSize = 12.sp)
        }
        OutlinedButton(onClick = { clear(false) },enabled = !busy,modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(12.dp)) { Text(if (busy) "清理中…" else "清理缓存",color = Color.White) }
        Text("保留足迹与进度",color = Muted,fontSize = 11.sp)
        TextButton(onClick = { confirm = true },enabled = !busy,modifier = Modifier.fillMaxWidth()) { Text("清空足迹",color = Color(0xFFFF849A),fontSize = 12.sp) }
        HorizontalDivider(color = Color.White.copy(alpha = .08f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("声音与触感",color = Color.White,fontSize = 14.sp)
            }
            Switch(feedback,setFeedback)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },containerColor = Panel,
        title = { Text("清空足迹？") },text = { Text("本机浏览记录和截图将被清除，影片进度、收藏与服务连接会保留。") },
        confirmButton = { TextButton(onClick = { confirm = false; clear(true) }) { Text("清空",color = FeedRed) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消",color = Color.White) } })
}
internal fun bytesText(bytes: Long): String = if (bytes < 1024) "$bytes B" else if (bytes < 1024*1024) "%.1f KiB".format(bytes/1024f) else "%.1f MiB".format(bytes/1024f/1024f)
