package org.localvideofeed

import android.graphics.Bitmap
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun HistorySegmentBar(
    showingResume: Boolean,
    onVisits: () -> Unit,
    onResume: () -> Unit,
    onCache: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Spring-sliding liquid glass segmented capsule
        BoxWithConstraints(
            Modifier
                .weight(1f)
                .height(40.dp)
                .specularGlass(RoundedCornerShape(50), fill = SurfaceQuiet, rimStrength = 0.8f)
                .padding(3.dp)
        ) {
            val halfWidth = maxWidth / 2
            val slideX by animateDpAsState(
                targetValue = if (showingResume) halfWidth else 0.dp,
                animationSpec = spring(dampingRatio = 0.70f, stiffness = 420f),
                label = "history-seg-slide"
            )
            Box(
                Modifier
                    .offset(x = slideX)
                    .width(halfWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.verticalGradient(
                            listOf(Champagne.copy(alpha = 0.22f), SurfaceRaised)
                        )
                    )
                    .border(0.6.dp, Champagne.copy(alpha = 0.38f), RoundedCornerShape(50))
            )
            Row(Modifier.fillMaxSize()) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(onClick = onVisits),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "浏览足迹",
                        color = if (!showingResume) InkPrimary else InkTertiary,
                        fontSize = 12.sp,
                        fontWeight = if (!showingResume) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(onClick = onResume),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "影片进度",
                        color = if (showingResume) InkPrimary else InkTertiary,
                        fontSize = 12.sp,
                        fontWeight = if (showingResume) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Box(
            Modifier
                .size(40.dp)
                .specularGlass(CircleShape, fill = SurfaceQuiet, rimStrength = 0.8f)
                .clickable(onClick = onCache),
            contentAlignment = Alignment.Center
        ) {
            Icon(AppIcons.HardDrive, "存储与缓存", tint = Champagne.copy(alpha = 0.88f), modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun FootprintScreen(
    entries: List<Footprint>,
    store: FootprintStore,
    revision: Int,
    select: (Footprint) -> Unit,
    resume: () -> Unit,
    cache: () -> Unit
) {
    val hero = entries.firstOrNull()
    val rest = if (entries.size > 1) entries.drop(1) else emptyList()

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize().background(CinemaCanvas),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 108.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(span = { GridItemSpan(2) }, key = "seg-bar") {
            HistorySegmentBar(showingResume = false, onVisits = {}, onResume = resume, onCache = cache)
        }
        if (hero == null) {
            item(span = { GridItemSpan(2) }, key = "empty") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 80.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .specularGlass(CircleShape, fill = SurfaceQuiet, rimStrength = 0.8f),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(AppIcons.History, null, tint = Champagne.copy(alpha = 0.8f), modifier = Modifier.size(25.dp))
                    }
                    Text("还没有浏览足迹", color = InkPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Text("在发现页看过的片段会自动留存画面与进度", color = InkTertiary, fontSize = 12.sp)
                }
            }
        } else {
            // Cinema Spotlight Hero Card for most recent watched moment
            item(span = { GridItemSpan(2) }, key = "hero-${hero.id}") {
                SpotlightFootprintCard(hero, store, revision) { select(hero) }
            }
        }
        items(rest, key = { it.id }) { entry ->
            val bitmap by produceState<Bitmap?>(null, entry.id, revision, entry.hasImage) {
                value = if (entry.hasImage) store.thumbnail(entry.id) else null
            }
            val progress = if (entry.durationMs > 0) (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f
            val posterShape = RoundedCornerShape(13.dp)

            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { select(entry) },
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(posterShape)
                        .background(posterBrush(entry.assetId))
                        .border(
                            0.6.dp,
                            Brush.verticalGradient(listOf(InkPrimary.copy(alpha = 0.18f), InkPrimary.copy(alpha = 0.04f))),
                            posterShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap!!.asImageBitmap(),
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, CinemaVoid.copy(alpha = 0.58f))))
                        )
                    } else {
                        Icon(AppIcons.Film, null, tint = InkTertiary.copy(alpha = 0.55f), modifier = Modifier.size(22.dp))
                    }

                    Text(
                        timeText(entry.positionMs),
                        color = InkPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularStyle,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CinemaVoid.copy(alpha = 0.76f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )

                    if (progress > 0.01f) {
                        Box(
                            Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(InkPrimary.copy(alpha = 0.16f))
                        ) {
                            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Champagne))
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        cleanTitle(entry.title),
                        color = InkPrimary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "${timeText(entry.startMs)}–${timeText(entry.endMs)}",
                            color = InkSecondary,
                            fontSize = 10.sp,
                            style = TabularStyle
                        )
                        Text(
                            relativeTimeText(entry.visitedAt),
                            color = InkTertiary,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpotlightFootprintCard(
    entry: Footprint,
    store: FootprintStore,
    revision: Int,
    onClick: () -> Unit
) {
    val bitmap by produceState<Bitmap?>(null, entry.id, revision, entry.hasImage) {
        value = if (entry.hasImage) store.thumbnail(entry.id) else null
    }
    val progress = if (entry.durationMs > 0) (entry.positionMs.toFloat() / entry.durationMs).coerceIn(0f, 1f) else 0f
    val shape = RoundedCornerShape(20.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9.4f)
            .specularGlass(shape, fill = SurfaceQuiet, rimStrength = 1.15f)
            .clickable(onClick = onClick)
    ) {
        if (bitmap != null) {
            val img = bitmap!!.asImageBitmap()
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.45f,
                modifier = Modifier.fillMaxSize().blur(28.dp, BlurredEdgeTreatment.Unbounded)
            )
            Image(
                bitmap = img,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(Modifier.fillMaxSize().background(posterBrush(entry.assetId)))
            Icon(AppIcons.Film, null, tint = Champagne.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.Center).size(38.dp))
        }

        // Rich cinema gradient overlay
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to CinemaVoid.copy(alpha = 0.28f),
                        0.45f to Color.Transparent,
                        1f to CinemaVoid.copy(alpha = 0.92f)
                    )
                )
        )

        // Top badge
        Row(
            Modifier
                .align(Alignment.TopStart)
                .padding(14.dp)
                .specularGlass(RoundedCornerShape(50), fill = Color(0xAA12110F), rimStrength = 0.9f)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(Modifier.size(5.5.dp).clip(CircleShape).background(Champagne))
            Text("最近观看 · ${relativeTimeText(entry.visitedAt)}", color = InkPrimary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        }

        // Bottom info + Continue pill
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    cleanTitle(entry.title),
                    color = InkPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "看至 ${timeText(entry.positionMs)} / ${timeText(entry.durationMs)}",
                    color = Champagne,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    style = TabularStyle
                )
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(InkPrimary)
                    .padding(horizontal = 13.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(AppIcons.Play, null, tint = CinemaVoid, modifier = Modifier.size(13.dp))
                Text("继续观看", color = CinemaVoid, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        if (progress > 0.01f) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(InkPrimary.copy(alpha = 0.18f))
            ) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(Champagne))
            }
        }
    }
}

@Composable
internal fun CacheScreen(
    stats: CacheStats,
    feedback: Boolean,
    setFeedback: (Boolean) -> Unit,
    busy: Boolean,
    clear: (Boolean) -> Unit
) {
    var confirm by remember { mutableStateOf(false) }
    val totalBytes = stats.videoBytes + stats.imageBytes + stats.subtitleBytes
    val videoBudget = 64f * 1024f * 1024f
    val barBudget = maxOf(videoBudget, totalBytes.toFloat()).coerceAtLeast(1f)
    val videoFrac = (stats.videoBytes / barBudget).coerceIn(0f, 1f)
    val imgFrac = (stats.imageBytes / barBudget).coerceIn(0f, 1f - videoFrac)
    val subFrac = (stats.subtitleBytes / barBudget).coerceIn(0f, 1f - videoFrac - imgFrac)

    val sweepAnim = remember { Animatable(0f) }
    LaunchedEffect(totalBytes) {
        sweepAnim.snapTo(0f)
        sweepAnim.animateTo(1f, spring(dampingRatio = 0.76f, stiffness = 140f))
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(CinemaCanvas)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Optical Radial Ring Gauge + Telemetry Breakdown Card
        Column(
            Modifier
                .fillMaxWidth()
                .specularGlass(RoundedCornerShape(22.dp), fill = SurfaceQuiet, rimStrength = 1.05f)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // Animated 260-degree Optical Ring Gauge
                Box(Modifier.size(96.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                        val stroke = 7.dp.toPx()
                        val startAngle = 140f
                        val totalSweep = 260f
                        val arcSize = Size(size.width, size.height)
                        drawArc(
                            color = SurfaceHover,
                            startAngle = startAngle,
                            sweepAngle = totalSweep,
                            useCenter = false,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                        val k = sweepAnim.value
                        val vSweep = totalSweep * videoFrac * k
                        val iSweep = totalSweep * imgFrac * k
                        val sSweep = totalSweep * subFrac * k
                        if (vSweep > 0.5f) {
                            // Subtle champagne outer glow
                            drawArc(
                                color = Champagne.copy(alpha = 0.24f),
                                startAngle = startAngle,
                                sweepAngle = vSweep,
                                useCenter = false,
                                size = arcSize,
                                style = Stroke(width = stroke * 2.1f, cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = Champagne,
                                startAngle = startAngle,
                                sweepAngle = vSweep,
                                useCenter = false,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        if (iSweep > 0.5f) {
                            drawArc(
                                color = InkSecondary,
                                startAngle = startAngle + vSweep,
                                sweepAngle = iSweep,
                                useCenter = false,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                        if (sSweep > 0.5f) {
                            drawArc(
                                color = SageGreen,
                                startAngle = startAngle + vSweep + iSweep,
                                sweepAngle = sSweep,
                                useCenter = false,
                                size = arcSize,
                                style = Stroke(width = stroke, cap = StrokeCap.Round)
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val pct = (((totalBytes / barBudget) * 100f) * sweepAnim.value).toInt().coerceIn(0, 100)
                        Text("$pct%", color = Champagne, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, style = TabularStyle)
                        Text("配额", color = InkTertiary, fontSize = 9.5.sp)
                    }
                }

                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("本机缓存占用", color = InkSecondary, fontSize = 12.sp)
                    Text(
                        bytesText((totalBytes * sweepAnim.value).toLong()),
                        color = InkPrimary,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = TabularStyle
                    )
                    Text(
                        "${stats.visits} 条足迹 · ${stats.images} 张封面",
                        color = InkTertiary,
                        fontSize = 11.sp,
                        style = TabularStyle
                    )
                }
            }

            HorizontalDivider(color = DividerHair)

            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                StorageLegendRow(Champagne, "视频分块缓存", "${bytesText(stats.videoBytes)} / 64 MiB")
                StorageLegendRow(InkSecondary, "足迹画面截图", bytesText(stats.imageBytes))
                StorageLegendRow(SageGreen, "临时外挂字幕", bytesText(stats.subtitleBytes))
            }
        }

        // Cleanup actions
        Column(Modifier.specularGlass(RoundedCornerShape(18.dp), fill = SurfaceQuiet, rimStrength = 0.65f)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !busy) { clear(false) }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Champagne, strokeWidth = 1.8.dp)
                } else {
                    Icon(AppIcons.CleanSweep, null, tint = Champagne.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(if (busy) "正在清理…" else "清理媒体缓存", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("释放视频块、截图与字幕，保留足迹与进度", color = InkTertiary, fontSize = 11.sp)
                }
                Icon(AppIcons.ChevronRight, null, tint = InkTertiary, modifier = Modifier.size(16.dp))
            }
            HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 18.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !busy) { confirm = true }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Icon(AppIcons.Trash, null, tint = CrimsonMuted, modifier = Modifier.size(20.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("清空全部足迹", color = CrimsonMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("清除本机浏览记录与封面，服务端收藏与进度保留", color = InkTertiary, fontSize = 11.sp)
                }
            }
        }

        // Haptic & Sound feedback
        Row(
            Modifier
                .fillMaxWidth()
                .specularGlass(RoundedCornerShape(18.dp), fill = SurfaceQuiet, rimStrength = 0.65f)
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(AppIcons.Haptics, null, tint = Champagne.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("声音与触感反馈", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Text("操作按钮与手势提供轻触反馈", color = InkTertiary, fontSize = 11.sp)
            }
            Switch(
                checked = feedback,
                onCheckedChange = setFeedback,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = CinemaVoid,
                    checkedTrackColor = Champagne,
                    uncheckedThumbColor = InkSecondary,
                    uncheckedTrackColor = SurfaceRaised,
                    uncheckedBorderColor = Color.Transparent
                )
            )
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = SurfaceRaised,
            titleContentColor = InkPrimary,
            textContentColor = InkSecondary,
            shape = RoundedCornerShape(20.dp),
            title = { Text("清空全部足迹？", fontWeight = FontWeight.SemiBold) },
            text = { Text("本机浏览记录和缓存封面将被清除，服务端影片进度、收藏与连接配置仍会保留。", fontSize = 13.sp, lineHeight = 20.sp) },
            confirmButton = {
                TextButton(onClick = { confirm = false; clear(true) }) {
                    Text("确认清空", color = CrimsonMuted, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text("取消", color = InkPrimary) }
            }
        )
    }
}

@Composable
private fun StorageLegendRow(dot: Color, label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            Text(label, color = InkSecondary, fontSize = 12.sp)
        }
        Text(value, color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, style = TabularStyle)
    }
}

internal fun bytesText(bytes: Long): String =
    if (bytes < 1024) "$bytes B"
    else if (bytes < 1024 * 1024) "%.1f KiB".format(bytes / 1024f)
    else "%.1f MiB".format(bytes / 1024f / 1024f)
