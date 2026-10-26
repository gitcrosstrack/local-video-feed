package org.localvideofeed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

@Composable internal fun ConnectionScreen(address: String, onAddress: (String) -> Unit, token: String,
    onToken: (String) -> Unit, busy: Boolean, error: String, connect: () -> Unit) {
    var help by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
        .verticalScroll(rememberScrollState()).padding(horizontal = 26.dp, vertical = 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.Movie, null, tint = FeedRed, modifier = Modifier.size(30.dp))
            Text("LOCAL VIDEO FEED", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 1.4.sp)
        }
        Spacer(Modifier.height(52.dp))
        Text("连接媒体库", fontSize = 28.sp, fontWeight = FontWeight.Medium, color = Color.White)
        Spacer(Modifier.height(30.dp))
        val colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = FeedRed, unfocusedBorderColor = Color(0xFF38383C),
            focusedContainerColor = Panel, unfocusedContainerColor = Panel, focusedLabelColor = Color.White,
            unfocusedLabelColor = Muted, cursorColor = FeedRed)
        OutlinedTextField(address, onAddress, label = { Text("服务地址") }, placeholder = { Text("http://192.168.1.100:8090", fontSize = 13.sp) },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrect = false),
            singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(10.dp), colors = colors)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(token, onToken, label = { Text("访问口令") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false),
            visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp), colors = colors)
        if (error.isNotEmpty()) Text(error, color = Color(0xFFFF8B9E), fontSize = 12.sp, modifier = Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(26.dp))
        Button(onClick = connect, enabled = !busy, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = FeedRed, contentColor = Color.White)) {
            Text(if (busy) "正在连接…" else "连接", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(28.dp))
        TextButton(onClick = { help = !help }) { Text(if (help) "收起部署说明" else "连接帮助", color = Color.White, fontSize = 12.sp) }
        if (help) Text("1. 手机与服务器连接同一局域网。\n2. 服务端 listen 填服务器 IP:8090。\n3. 运行 ./lvf -generate-token，将 tokenHash 写进配置，原始口令填在本页。\n4. 服务地址填 http://服务器IP:8090。\n\n127.0.0.1 只用于本机或 USB 转发调试，无线部署要填写服务器的局域网地址。", color = Muted, fontSize = 11.sp, lineHeight = 20.sp, modifier = Modifier.padding(bottom = 20.dp))

    }
}

@Composable internal fun FeedHeader(title: String, back: Boolean, onBack: () -> Unit, settings: () -> Unit, refresh: () -> Unit) {
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .65f), Color.Transparent)))
        .displayCutoutPadding().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = if (back) onBack else refresh) {
                Icon(if (back) Icons.Rounded.ArrowBack else Icons.Rounded.Refresh, if (back) "返回" else "换一轮", tint = Color.White.copy(alpha = .85f), modifier = Modifier.size(21.dp))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Spacer(Modifier.height(5.dp))
                Box(Modifier.size(12.dp, 2.dp).clip(CircleShape).background(FeedRed))
            }
            IconButton(onClick = settings) { Icon(Icons.Outlined.Settings, "连接设置", tint = Color.White.copy(alpha = .85f), modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable internal fun FeedNavigation(selected: Destination, onSelect: (Destination) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.Black).navigationBarsPadding()) {
        HorizontalDivider(thickness = .5.dp, color = Color.White.copy(alpha = .1f))
        Row(Modifier.fillMaxWidth().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(Destination.FEED, Destination.FAVORITES, Destination.HISTORY, Destination.LIBRARY).forEach { item ->
            val active = item == selected || (item == Destination.LIBRARY && selected in listOf(Destination.HIDDEN, Destination.CACHE)) || (item == Destination.HISTORY && selected == Destination.RESUME)
            val icon = when (item) { Destination.FEED -> if (active) Icons.Rounded.Home else Icons.Outlined.Home; Destination.FAVORITES -> if (active) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder; Destination.HISTORY -> Icons.Outlined.History; else -> Icons.Outlined.VideoLibrary }
            Column(Modifier.weight(1f).fillMaxHeight().clickable { onSelect(item) }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, tint = if (active) Color.White else Color(0xFF7F8188), modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(3.dp))
                Text(item.label, fontSize = 10.sp, fontWeight = if (active) FontWeight.Medium else FontWeight.Normal, color = if (active) Color.White else Color(0xFF7F8188))
            }
        }
    }
    }
}

@Composable internal fun EmptyFeed(busy: Boolean, refresh: () -> Unit, library: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Rounded.Movie, null, tint = Color.White.copy(alpha = .5f), modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(20.dp))
        Text(if (busy) "正在打开你的媒体库" else "这一轮看完了", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = refresh, shape = RoundedCornerShape(8.dp)) { Text("再刷一轮", color = Color.White) }
            Button(onClick = library, shape = RoundedCornerShape(8.dp)) { Text("媒体库") }
        }
    }
}

@Composable internal fun CollectionScreen(destination: Destination, items: List<FeedItem>, busy: Boolean, more: Boolean,
    loadMore: () -> Unit, select: (FeedItem) -> Unit, restoringId: String, restore: (FeedItem) -> Unit) {
    val hidden = destination == Destination.HIDDEN
    LazyColumn(Modifier.fillMaxSize().padding(top = 82.dp), contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (items.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(vertical = 60.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(if (hidden) Icons.Outlined.VisibilityOff else Icons.Outlined.Movie, null, tint = Muted.copy(alpha = .6f), modifier = Modifier.size(32.dp))
                Text(if (busy) "正在加载…" else if (hidden) "还没有不喜欢的视频" else "这里还没有视频", color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp))
            }
        }
        items(items, key = { it.assetId }) { item ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !hidden) { select(item) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(if (hidden) 48.dp else 82.dp, 60.dp).clip(RoundedCornerShape(10.dp)).background(Panel), contentAlignment = Alignment.Center) {
                    Icon(if (hidden) Icons.Outlined.VisibilityOff else Icons.Rounded.PlayArrow, null, tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(if (hidden) 22.dp else 26.dp))
                }
                Column(Modifier.weight(1f).padding(start = 16.dp, end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.title.replace('_', ' '), color = Color.White.copy(alpha = .95f), fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (hidden) "已停止推荐 · ${timeText(item.durationMs)}" else "${timeText(item.positionMs)} / ${timeText(item.durationMs)}", color = Muted, fontSize = 10.sp)
                    if (!hidden && item.positionMs > 0 && item.durationMs > 0) LinearProgressIndicator(progress = { (item.positionMs.toFloat() / item.durationMs).coerceIn(0f, 1f) },
                        modifier = Modifier.width(100.dp).height(2.dp), color = FeedRed, trackColor = Color.White.copy(alpha = .15f))
                }
                if (hidden) OutlinedButton(onClick = { restore(item) }, enabled = restoringId.isEmpty(), shape = RoundedCornerShape(50), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)) {
                    Text(if (restoringId == item.assetId) "恢复中" else "恢复", color = Color.White, fontSize = 12.sp)
                } else Icon(Icons.Rounded.ChevronRight, null, tint = Muted.copy(alpha = .6f), modifier = Modifier.size(18.dp))
            }
            HorizontalDivider(color = Color.White.copy(alpha = .06f), thickness = .5.dp)
        }
        if (more) item { TextButton(onClick = loadMore, modifier = Modifier.fillMaxWidth(), enabled = !busy) { Text("加载更多", color = Color.White) } }
    }
}

@Composable internal fun SourceLibrary(sources: List<JSONObject>, refresh: () -> Unit, hidden: () -> Unit, cache: () -> Unit, scan: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(top = 102.dp, start = 24.dp, end = 24.dp).verticalScroll(rememberScrollState())) {
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Panel)) {
            Column {
                PreferenceRow(Icons.Outlined.VisibilityOff, "不喜欢的视频", "", hidden)
                HorizontalDivider(color = Color.White.copy(alpha = .06f),modifier = Modifier.padding(horizontal = 18.dp))
                PreferenceRow(Icons.Outlined.Storage, "存储与缓存", "", cache)
            }
        }
        Text("媒体来源", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 32.dp, bottom = 8.dp))
        if (sources.isEmpty()) Text("还没有添加媒体来源", color = Muted)
        sources.forEach { source ->
            val status = source.getString("status")
            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.FolderOpen, null, tint = Color.White, modifier = Modifier.size(30.dp))
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(source.getString("name"), color = Color.White, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    Text(when (status) { "ready" -> "已就绪"; "scanning", "pending" -> "正在更新"; "degraded" -> "部分影片暂时不可用"; else -> "暂时离线" }, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
                OutlinedButton(onClick = { scan(source.getString("id")) }, enabled = status != "scanning", shape = RoundedCornerShape(8.dp), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp)) { Text("更新", color = Color.White, fontSize = 12.sp) }
            }
            HorizontalDivider(color = Color.White.copy(alpha = .1f))
        }
        TextButton(onClick = refresh, modifier = Modifier.padding(top = 12.dp)) { Text("刷新状态", color = Muted) }
    }
}

@Composable internal fun ActionIcon(icon: ImageVector, label: String, color: Color = Color.White, floating: Boolean = false, action: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .82f else 1f, spring(dampingRatio = .5f, stiffness = 500f), label = "rail-press")
    Column(Modifier.width(62.dp).clip(RoundedCornerShape(30.dp)).clickable(source, indication = null, onClick = action).padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(if (floating) Color.Black.copy(alpha = .25f) else Color.White.copy(alpha = .05f)), contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = color, modifier = Modifier.size(25.dp).scale(scale))
        }
        if (!floating) {
        Spacer(Modifier.height(5.dp))
        Text(label, color = Color.White.copy(alpha = .9f), fontSize = 10.sp,
            style = LocalTextStyle.current.copy(shadow = if (floating) Shadow(Color.Black.copy(alpha = .7f), Offset(0f, 1f), 2f) else null))
        }
    }
}

@Composable internal fun PreferenceRow(icon: ImageVector, title: String, subtitle: String = "", action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = action).padding(horizontal = 18.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Color.White.copy(alpha = .8f), modifier = Modifier.size(21.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotEmpty()) Text(subtitle, color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Muted.copy(alpha = .6f), modifier = Modifier.size(18.dp))
    }
}
