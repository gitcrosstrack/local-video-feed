package org.localvideofeed

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalConfiguration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect

@Composable internal fun PlayerButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, large: Boolean = false, action: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .86f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "control-press")
    Box(modifier.size(if (large) 60.dp else 44.dp).scale(scale).clip(CircleShape)
        .background(Color.Black.copy(alpha = if (large) .26f else .12f))
        .clickable(source, indication = null, onClick = action), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(if (large) 37.dp else 25.dp))
    }
}
@Composable internal fun VideoPill(icon: ImageVector, text: String, action: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(50)).border(.5.dp, Color.White.copy(alpha = .2f), RoundedCornerShape(50))
        .background(Color.Black.copy(alpha = .25f)).clickable(onClick = action).padding(horizontal = 13.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(icon, null, tint = Color.White.copy(alpha = .9f), modifier = Modifier.size(16.dp))
        Text(text, color = Color.White.copy(alpha = .9f), fontSize = 11.sp)
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun VideoSeekBar(value: Float, duration: Long, modifier: Modifier = Modifier,
    change: (Float) -> Unit, finish: () -> Unit, thin: Boolean = false, cancel: () -> Unit = {}, interacting: (Boolean) -> Unit = {}) {
    val interactions = remember { MutableInteractionSource() }
    val currentCancel by rememberUpdatedState(cancel)
    val currentInteraction by rememberUpdatedState(interacting)
    LaunchedEffect(interactions) {
        interactions.interactions.collect {
            when (it) {
                is DragInteraction.Start -> currentInteraction(true)
                is DragInteraction.Stop -> currentInteraction(false)
                is DragInteraction.Cancel -> { currentInteraction(false); currentCancel() }
            }
        }
    }
    DisposableEffect(interactions) { onDispose { currentInteraction(false); currentCancel() } }
    Slider(value.coerceIn(0f, duration.toFloat().coerceAtLeast(1f)), change, modifier,
        valueRange = 0f..duration.toFloat().coerceAtLeast(1f), onValueChangeFinished = finish,
        colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = .3f)),
        interactionSource = interactions,
        thumb = { Spacer(Modifier.size(0.dp)) }, track = { _ ->
            Canvas(Modifier.fillMaxWidth().height(if (thin) 24.dp else 32.dp)) {
                val fraction = (value / duration.coerceAtLeast(1)).coerceIn(0f, 1f)
                val y = size.height/2
                drawLine(Color.White.copy(alpha = .28f), Offset(0f,y), Offset(size.width,y), (if (thin) 2.dp else 3.dp).toPx(), StrokeCap.Round)
                drawLine(Color.White, Offset(0f,y), Offset(size.width*fraction,y), (if (thin) 2.dp else 3.dp).toPx(), StrokeCap.Round)
                if (!thin) drawCircle(Color.White,5.dp.toPx(),Offset(size.width*fraction,y))
            }
        })
}
@Composable internal fun HeartBurst(trigger: Int, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    val scale = remember { Animatable(.3f) }
    LaunchedEffect(trigger) {
        if (trigger > 0) { visible = true; scale.snapTo(.3f); scale.animateTo(1f, spring(dampingRatio = .5f, stiffness = 500f)); delay(380); visible = false }
    }
    AnimatedVisibility(visible,modifier,enter = fadeIn(tween(70)),exit = fadeOut(tween(180)) + scaleOut(targetScale = 1.25f)) {
        Icon(Icons.Rounded.Favorite,null,tint = FeedRed,modifier = Modifier.size(100.dp).scale(scale.value))
    }
}
@Composable internal fun FullscreenTransport(title: String, playing: Boolean, position: Long, duration: Long, rate: Float,
    onBack: () -> Unit, onToggle: () -> Unit, onSeek: (Long) -> Unit, onSettings: () -> Unit,
    onFit: () -> Unit, onLock: () -> Unit, onClean: () -> Unit,
    fullscreen: Boolean, onFullscreen: () -> Unit, onInteracting: (Boolean) -> Unit = {}) {
    var preview by remember { mutableFloatStateOf(position.toFloat()) }
    var scrubbing by remember { mutableStateOf(false) }
    val compact = LocalConfiguration.current.screenWidthDp < 440
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(110.dp).background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .65f),Color.Transparent))))
        Row(Modifier.fillMaxWidth().displayCutoutPadding().statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            PlayerButton(Icons.Rounded.ArrowBack, if (fullscreen) "退出全屏" else "返回", action = onBack)
            Text(title.replace('_',' '),color = Color.White,fontSize = 14.sp,fontWeight = FontWeight.Medium,maxLines = 1,overflow = TextOverflow.Ellipsis,modifier = Modifier.weight(1f).padding(start = 12.dp))
            PlayerButton(Icons.Rounded.MoreHoriz,"播放设置",action = onSettings)
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha = .8f))))
            .displayCutoutPadding().navigationBarsPadding().padding(horizontal = 22.dp,vertical = 10.dp)) {
            Text("${timeText(if (scrubbing) preview.toLong() else position)} / ${timeText(duration)}",color = Color.White,fontSize = 12.sp,modifier = Modifier.padding(start = 6.dp))
            VideoSeekBar(if (scrubbing) preview else position.toFloat(), duration, Modifier.fillMaxWidth(), { preview = it; scrubbing = true }, { onSeek(preview.toLong()); scrubbing = false }, cancel = { scrubbing = false }, interacting = onInteracting)
            Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                PlayerButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,if (playing) "暂停" else "播放",action = onToggle)
                if (!compact) {
                    PlayerButton(Icons.Rounded.Replay10,"后退10秒") { onSeek(position - 10_000) }
                    PlayerButton(Icons.Rounded.Forward10,"快进10秒") { onSeek(position + 10_000) }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onSettings) { Text("${rate}×",color = Color.White,fontSize = 13.sp) }
                PlayerButton(Icons.Rounded.AspectRatio,"适应或铺满",action = onFit)
                PlayerButton(Icons.Rounded.VisibilityOff,"清屏",action = onClean)
                PlayerButton(Icons.Rounded.LockOpen,"锁定控制",action = onLock)
                PlayerButton(if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (fullscreen) "退出全屏" else "全屏", action = onFullscreen)
            }
        }
    }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable internal fun PlayerOptions(item: FeedItem, rate: Float, onDismiss: () -> Unit,
    onRate: (Float) -> Unit, onHide: () -> Unit, onTracks: () -> Unit,
    onFull: () -> Unit, onClean: () -> Unit, onPip: () -> Unit) {
    var help by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Panel, contentColor = Color.White, tonalElevation = 0.dp) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 24.dp),verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("播放与偏好", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            Text(item.title.replace('_',' '),color = Muted,fontSize = 11.sp,maxLines = 1,overflow = TextOverflow.Ellipsis)
            Text("播放速度",color = Muted,fontSize = 12.sp)
            Column {
                listOf(.25f,.5f,1f,1.25f,1.5f,2f,3f,4f).chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { speed -> FilterChip(rate == speed,{ onRate(speed) },label = { Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.Center) { Text("${speed}×",fontSize = 11.sp) } },modifier = Modifier.weight(1f),shape = RoundedCornerShape(10.dp),colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color.White,selectedLabelColor = Color.Black)) }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceEvenly) {
                ActionIcon(Icons.Rounded.Fullscreen,"全屏",action = onFull)
                ActionIcon(Icons.Outlined.Subtitles,"字幕音轨",action = onTracks)
                ActionIcon(Icons.Outlined.VisibilityOff,"清屏",action = onClean)
                ActionIcon(Icons.Outlined.PictureInPictureAlt,"画中画",action = onPip)
            }
            PreferenceRow(Icons.Outlined.VisibilityOff,"不喜欢",action = onHide)
            TextButton(onClick = { help = !help }) { Text(if (help) "收起帮助" else "手势帮助",color = Muted,fontSize = 11.sp) }
            if (help) Text("长按临时 2×；双指张开清屏、合拢恢复。\n全屏左侧调亮度，右侧调音量，横向滑动调进度。\n双击左/右快退/快进 10 秒。",fontSize = 11.sp,color = Muted,lineHeight = 19.sp)
        }
    }
}
