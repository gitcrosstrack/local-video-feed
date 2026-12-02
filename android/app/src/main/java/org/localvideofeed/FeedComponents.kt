package org.localvideofeed

import android.graphics.Bitmap
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

@Composable
internal fun ConnectionScreen(
    address: String,
    onAddress: (String) -> Unit,
    token: String,
    onToken: (String) -> Unit,
    busy: Boolean,
    error: String,
    connect: () -> Unit
) {
    var help by remember { mutableStateOf(false) }
    var showToken by remember { mutableStateOf(false) }
    var touchPointer by remember { mutableStateOf(Offset(0.38f, 0.22f)) }
    val focusManager = LocalFocusManager.current

    Box(
        Modifier
            .fillMaxSize()
            .background(CinemaVoid)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.firstOrNull()?.position?.let { pos ->
                            if (size.width > 0 && size.height > 0) {
                                touchPointer = Offset(
                                    (pos.x / size.width).coerceIn(0f, 1f),
                                    (pos.y / size.height).coerceIn(0f, 1f)
                                )
                            }
                        }
                    }
                }
            }
    ) {
        // Real-time 120fps GPU AGSL Anamorphic Liquid-Gold Shader
        AnamorphicAuroraBackdrop(
            intensity = 1.05f,
            pointerNormalized = touchPointer
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp)
        ) {
            Spacer(Modifier.height(16.dp))

            // Specular Cinema Aperture Emblem
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                Box(
                    Modifier
                        .size(44.dp)
                        .specularGlass(RoundedCornerShape(13.dp), fill = Color(0xBB161412), rimStrength = 1.25f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Play, null, tint = Champagne, modifier = Modifier.size(19.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "LOCAL VIDEO FEED",
                        color = InkPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        letterSpacing = 2.2.sp
                    )
                    Text("PRIVATE CINEMA STREAM", color = Champagne.copy(alpha = 0.78f), fontSize = 9.5.sp, letterSpacing = 1.4.sp)
                }
            }

            Spacer(Modifier.height(38.dp))
            Text("私人影院，即刻点亮", fontSize = 30.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary, letterSpacing = (-0.5).sp)
            Spacer(Modifier.height(8.dp))
            Text("连接局域网媒体服务，将本地片库化为沉浸流光银幕。", color = InkSecondary, fontSize = 13.sp, lineHeight = 20.sp)

            Spacer(Modifier.height(28.dp))

            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Champagne.copy(alpha = 0.72f),
                unfocusedBorderColor = InkPrimary.copy(alpha = 0.08f),
                focusedContainerColor = Color(0xAA0E0D0B),
                unfocusedContainerColor = Color(0x880E0D0B),
                focusedTextColor = InkPrimary,
                unfocusedTextColor = InkPrimary,
                cursorColor = Champagne
            )

            // Smoked Liquid-Glass Login Card
            Column(
                Modifier
                    .fillMaxWidth()
                    .specularGlass(RoundedCornerShape(24.dp), fill = Color(0xB8151412), rimStrength = 1.1f)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("服务地址", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = address,
                        onValueChange = onAddress,
                        placeholder = { Text("http://192.168.1.100:8090", color = InkTertiary, fontSize = 14.sp) },
                        leadingIcon = { Icon(AppIcons.Server, null, tint = Champagne.copy(alpha = 0.85f), modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (address.isNotEmpty() && address != "http://" && !busy) {
                                IconButton(onClick = { onAddress("http://") }) {
                                    Icon(AppIcons.Close, "清空", tint = InkTertiary, modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrect = false, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("访问口令", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = token,
                        onValueChange = onToken,
                        placeholder = { Text("未设置口令可留空", color = InkTertiary, fontSize = 14.sp) },
                        leadingIcon = { Icon(AppIcons.Key, null, tint = Champagne.copy(alpha = 0.85f), modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    if (showToken) AppIcons.EyeOff else AppIcons.Eye,
                                    if (showToken) "隐藏口令" else "显示口令",
                                    tint = InkSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrect = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (!busy) connect() }),
                        visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors
                    )
                }

                AnimatedVisibility(visible = error.isNotEmpty()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CrimsonSoft)
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                    ) {
                        Icon(AppIcons.Alert, null, tint = CrimsonMuted, modifier = Modifier.size(16.dp))
                        Text(error, color = InkPrimary, fontSize = 12.sp, lineHeight = 18.sp)
                    }
                }

                Spacer(Modifier.height(2.dp))

                // Specular Shimmer-Sweep Primary CTA Button
                val btnSource = remember { MutableInteractionSource() }
                val btnPressed by btnSource.collectIsPressedAsState()
                val btnScale by animateFloatAsState(if (btnPressed) 0.97f else 1f, spring(stiffness = 500f), label = "cta-scale")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .scale(btnScale)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(InkPrimary, Color(0xFFF6E7CE), InkPrimary)
                            )
                        )
                        .shimmerSweep(enabled = !busy)
                        .clickable(btnSource, indication = null, enabled = !busy, onClick = connect),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(17.dp), color = CinemaVoid, strokeWidth = 2.dp)
                            Text("正在建立连接…", color = CinemaVoid, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("进入媒体库", color = CinemaVoid, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
                            Icon(AppIcons.ChevronRight, null, tint = CinemaVoid, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))

            // Collapsible deployment guide
            Column(
                Modifier
                    .fillMaxWidth()
                    .specularGlass(RoundedCornerShape(18.dp), fill = Color(0x8A141311), rimStrength = 0.65f)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { help = !help }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(AppIcons.Info, null, tint = Champagne.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                    Text("连接与部署说明", color = InkSecondary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    Icon(if (help) AppIcons.ChevronUp else AppIcons.ChevronDown, null, tint = InkTertiary, modifier = Modifier.size(16.dp))
                }
                AnimatedVisibility(visible = help) {
                    Column(
                        Modifier.padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = DividerHair)
                        GuideStep("01", "手机与运行 lvf 服务的电脑或 NAS 连接同一局域网。")
                        GuideStep("02", "服务端 listen 填服务器局域网 IP:8090（勿仅监听 127.0.0.1）。")
                        GuideStep("03", "执行 ./lvf -generate-token，将 tokenHash 写入配置，原始口令填在上方。")
                        GuideStep("04", "服务地址填 http://服务器IP:8090，点击进入即可。")
                    }
                }
            }
        }
    }
}

@Composable
private fun GuideStep(index: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
        Text(index, color = Champagne, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, style = TabularStyle, modifier = Modifier.padding(top = 1.dp))
        Text(text, color = InkSecondary, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

@Composable
internal fun FeedHeader(
    busy: Boolean,
    indexLabel: String,
    refresh: () -> Unit,
    serverInfo: () -> Unit
) {
    val spinTransition = rememberInfiniteTransition(label = "refresh-spin")
    val angle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "spin-angle"
    )

    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(CinemaVoid.copy(alpha = 0.62f), Color.Transparent)))
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().height(42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .specularGlass(CircleShape, fill = Color(0x7A12110F), rimStrength = 0.85f)
                    .clickable(enabled = !busy, onClick = refresh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    AppIcons.Refresh,
                    "换一轮",
                    tint = InkPrimary.copy(alpha = 0.92f),
                    modifier = Modifier.size(18.dp).rotate(if (busy) angle else 0f)
                )
            }

            // Center Dynamic Glass Title Pill
            Row(
                Modifier
                    .specularGlass(RoundedCornerShape(50), fill = Color(0x7A12110F), rimStrength = 0.85f)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "发现",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = InkPrimary,
                    letterSpacing = 0.5.sp
                )
                if (indexLabel.isNotEmpty()) {
                    Box(Modifier.size(3.dp).clip(CircleShape).background(Champagne.copy(alpha = 0.7f)))
                    Text(
                        indexLabel,
                        fontSize = 11.sp,
                        color = Champagne,
                        fontWeight = FontWeight.Medium,
                        style = TabularStyle
                    )
                }
            }

            Box(
                Modifier
                    .size(38.dp)
                    .specularGlass(CircleShape, fill = Color(0x7A12110F), rimStrength = 0.85f)
                    .clickable(onClick = serverInfo),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Server, "连接信息", tint = InkPrimary.copy(alpha = 0.92f), modifier = Modifier.size(17.dp))
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(SageGreen)
                )
            }
        }
    }
}

@Composable
internal fun PageHeader(
    title: String,
    subtitle: String = "",
    back: Boolean = false,
    busy: Boolean = false,
    onBack: () -> Unit = {},
    onRefresh: (() -> Unit)? = null,
    onServer: (() -> Unit)? = null
) {
    val spinTransition = rememberInfiniteTransition(label = "page-refresh")
    val angle by spinTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "page-spin"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .background(CinemaCanvas)
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(start = if (back) 12.dp else 20.dp, end = 16.dp, top = 12.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (back) {
            Box(
                Modifier
                    .size(38.dp)
                    .specularGlass(CircleShape, fill = SurfaceQuiet, rimStrength = 0.7f)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.ArrowLeft, "返回", tint = InkPrimary, modifier = Modifier.size(19.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                fontSize = if (back) 18.sp else 26.sp,
                fontWeight = FontWeight.SemiBold,
                color = InkPrimary,
                letterSpacing = (-0.4).sp
            )
            if (subtitle.isNotEmpty()) {
                Text(subtitle, fontSize = 12.sp, color = InkTertiary, style = TabularStyle)
            }
        }
        if (onRefresh != null) {
            Box(
                Modifier
                    .size(38.dp)
                    .specularGlass(CircleShape, fill = SurfaceQuiet, rimStrength = 0.7f)
                    .clickable(enabled = !busy, onClick = onRefresh),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    AppIcons.Refresh,
                    "刷新",
                    tint = InkSecondary,
                    modifier = Modifier.size(18.dp).rotate(if (busy) angle else 0f)
                )
            }
        }
        if (onServer != null) {
            Box(
                Modifier
                    .size(38.dp)
                    .specularGlass(CircleShape, fill = SurfaceQuiet, rimStrength = 0.7f)
                    .clickable(onClick = onServer),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.Server, "服务器", tint = InkSecondary, modifier = Modifier.size(18.dp))
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(7.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(SageGreen)
                )
            }
        }
    }
}

/**
 * VisionOS Floating Spatial Liquid-Glass Capsule Dock:
 * Hovering smoked-glass capsule with directional specular rim light & a spring-sliding luminous pill indicator!
 */
@Composable
internal fun FeedNavigation(selected: Destination, onSelect: (Destination) -> Unit) {
    val view = LocalView.current
    val feedback = LocalFeedbackEnabled.current
    val tabs = remember { listOf(Destination.FEED, Destination.FAVORITES, Destination.HISTORY, Destination.LIBRARY) }
    val activeIndex = tabs.indexOfFirst { item ->
        item == selected ||
            (item == Destination.LIBRARY && selected in listOf(Destination.HIDDEN, Destination.CACHE)) ||
            (item == Destination.HISTORY && selected == Destination.RESUME)
    }.coerceAtLeast(0)

    Box(
        Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, CinemaVoid.copy(alpha = 0.78f))
                )
            )
            .navigationBarsPadding()
            .padding(horizontal = 26.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(60.dp)
                .shadow(26.dp, RoundedCornerShape(32.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .specularGlass(RoundedCornerShape(32.dp), fill = Color(0xD8141311), rimStrength = 1.2f)
                .padding(horizontal = 5.dp, vertical = 5.dp)
        ) {
            val tabWidth = maxWidth / tabs.size
            val pillOffset by animateDpAsState(
                targetValue = tabWidth * activeIndex,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 390f),
                label = "dock-pill-slide"
            )

            // Sliding luminous glass indicator pill + warm champagne base glow
            Box(
                Modifier
                    .offset(x = pillOffset)
                    .width(tabWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Champagne.copy(alpha = 0.16f),
                                InkPrimary.copy(alpha = 0.06f)
                            )
                        )
                    )
                    .border(
                        0.6.dp,
                        Brush.verticalGradient(
                            listOf(Champagne.copy(alpha = 0.42f), Color.Transparent)
                        ),
                        RoundedCornerShape(26.dp)
                    )
            ) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 3.dp)
                        .size(width = 16.dp, height = 2.dp)
                        .clip(CircleShape)
                        .background(Champagne)
                )
            }

            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { idx, item ->
                    val active = idx == activeIndex
                    val icon = when (item) {
                        Destination.FEED -> if (active) AppIcons.DiscoverActive else AppIcons.Discover
                        Destination.FAVORITES -> if (active) AppIcons.BookmarkActive else AppIcons.Bookmark
                        Destination.HISTORY -> if (active) AppIcons.HistoryActive else AppIcons.History
                        else -> if (active) AppIcons.LibraryActive else AppIcons.Library
                    }
                    val source = remember { MutableInteractionSource() }
                    val pressed by source.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        if (pressed) 0.88f else if (active) 1.04f else 1f,
                        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                        label = "nav-scale"
                    )
                    val iconTint by animateColorAsState(
                        if (active) Champagne else InkTertiary,
                        tween(180),
                        label = "nav-icon-tint"
                    )
                    val textTint by animateColorAsState(
                        if (active) InkPrimary else InkTertiary,
                        tween(180),
                        label = "nav-text-tint"
                    )

                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .scale(scale)
                            .clickable(source, indication = null) {
                                if (!active) view.playerFeedback(feedback, false)
                                onSelect(item)
                            },
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(icon, item.label, tint = iconTint, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.height(2.dp))
                        Text(
                            item.label,
                            fontSize = 9.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            color = textTint,
                            letterSpacing = 0.2.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun FeedPreviewCard(
    item: FeedItem,
    serverBase: String,
    footprints: FootprintStore,
    revision: Int
) {
    val thumb by produceState<Bitmap?>(null, item.assetId, serverBase, revision) {
        value = footprints.thumbnailForAsset(serverBase, item.assetId)
    }
    Box(Modifier.fillMaxSize().background(CinemaVoid)) {
        if (thumb != null) {
            AmbilightBackdrop(frame = thumb, enabled = true)
            Image(
                bitmap = thumb!!.asImageBitmap(),
                contentDescription = item.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
                alpha = 0.82f
            )
        } else {
            Box(Modifier.fillMaxSize().background(posterBrush(item.assetId)))
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(300.dp)
                .background(Brush.verticalGradient(listOf(Color.Transparent, CinemaVoid.copy(alpha = 0.90f))))
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 84.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                timeText((item.endMs - item.startMs).coerceAtLeast(1)),
                color = Champagne,
                fontSize = 11.sp,
                style = TabularStyle
            )
            Text(
                cleanTitle(item.title),
                color = InkPrimary.copy(alpha = 0.94f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun EmptyFeed(busy: Boolean, refresh: () -> Unit, library: () -> Unit) {
    Box(Modifier.fillMaxSize().background(CinemaVoid)) {
        AnamorphicAuroraBackdrop(intensity = 0.72f)
        Column(
            Modifier.fillMaxSize().padding(36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                Modifier
                    .size(68.dp)
                    .specularGlass(CircleShape, fill = Color(0xAA161513), rimStrength = 1.15f),
                contentAlignment = Alignment.Center
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(26.dp), color = Champagne, trackColor = InkPrimary.copy(alpha = 0.1f), strokeWidth = 2.dp)
                } else {
                    Icon(AppIcons.Film, null, tint = Champagne, modifier = Modifier.size(30.dp))
                }
            }
            Spacer(Modifier.height(22.dp))
            Text(
                if (busy) "正在点亮银幕" else "这一轮放映结束",
                color = InkPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (busy) "正在从服务器获取精选视频片段…" else "点击再刷一轮，或前往片库扫描新影片",
                color = InkSecondary,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier
                        .specularGlass(RoundedCornerShape(50), fill = Color(0xBB181714))
                        .clickable(enabled = !busy, onClick = refresh)
                        .padding(horizontal = 22.dp, vertical = 11.dp)
                ) { Text("再刷一轮", color = InkPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(InkPrimary)
                        .shimmerSweep()
                        .clickable(onClick = library)
                        .padding(horizontal = 22.dp, vertical = 11.dp)
                ) { Text("前往片库", color = CinemaVoid, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
internal fun CollectionScreen(
    destination: Destination,
    items: List<FeedItem>,
    serverBase: String,
    footprints: FootprintStore,
    revision: Int,
    busy: Boolean,
    more: Boolean,
    loadMore: () -> Unit,
    select: (FeedItem) -> Unit,
    restoringId: String,
    restore: (FeedItem) -> Unit,
    topContent: (@Composable () -> Unit)? = null
) {
    val hidden = destination == Destination.HIDDEN
    LazyColumn(
        Modifier.fillMaxSize().background(CinemaCanvas),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (topContent != null) {
            item(key = "top-header") { topContent() }
        }
        if (items.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 84.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .specularGlass(CircleShape, fill = SurfaceQuiet, rimStrength = 0.8f),
                        contentAlignment = Alignment.Center
                    ) {
                        if (busy) {
                            CircularProgressIndicator(Modifier.size(22.dp), color = Champagne, strokeWidth = 2.dp)
                        } else {
                            Icon(
                                when {
                                    hidden -> AppIcons.EyeOff
                                    destination == Destination.FAVORITES -> AppIcons.Bookmark
                                    else -> AppIcons.Discover
                                },
                                null,
                                tint = Champagne.copy(alpha = 0.8f),
                                modifier = Modifier.size(25.dp)
                            )
                        }
                    }
                    Text(
                        when {
                            busy -> "正在加载…"
                            hidden -> "暂无不喜欢的视频"
                            destination == Destination.FAVORITES -> "暂无收藏影片"
                            else -> "暂无播放进度"
                        },
                        color = InkPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (!busy) {
                        Text(
                            when {
                                hidden -> "标记为「不喜欢」的影片会收拢在这里"
                                destination == Destination.FAVORITES -> "在发现页轻点书签即可收藏整部影片"
                                else -> "观看完整影片后，进度会自动同步在此"
                            },
                            color = InkTertiary,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
        itemsIndexed(items, key = { _, it -> it.assetId }) { _, item ->
            val bitmap by produceState<Bitmap?>(null, item.assetId, serverBase, revision) {
                value = footprints.thumbnailForAsset(serverBase, item.assetId)
            }
            val progress = if (item.durationMs > 0) (item.positionMs.toFloat() / item.durationMs).coerceIn(0f, 1f) else 0f

            Row(
                Modifier
                    .fillMaxWidth()
                    .specularGlass(RoundedCornerShape(16.dp), fill = SurfaceQuiet, rimStrength = 0.55f)
                    .clickable(enabled = !hidden) { select(item) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val thumbShape = RoundedCornerShape(11.dp)
                Box(
                    Modifier
                        .size(if (hidden) 86.dp else 124.dp, if (hidden) 54.dp else 70.dp)
                        .clip(thumbShape)
                        .background(posterBrush(item.assetId))
                        .border(0.5.dp, InkPrimary.copy(alpha = 0.12f), thumbShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap!!.asImageBitmap(),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(listOf(Color.Transparent, CinemaVoid.copy(alpha = 0.52f))))
                        )
                    } else {
                        Icon(
                            if (hidden) AppIcons.EyeOff else AppIcons.Film,
                            null,
                            tint = InkTertiary.copy(alpha = 0.65f),
                            modifier = Modifier.size(if (hidden) 18.dp else 22.dp)
                        )
                    }

                    Text(
                        timeText(item.durationMs),
                        color = InkPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        style = TabularStyle,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(CinemaVoid.copy(alpha = 0.76f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    )

                    if (!hidden && progress > 0.01f) {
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

                Column(
                    Modifier.weight(1f).padding(start = 14.dp, end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        cleanTitle(item.title),
                        color = InkPrimary,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (hidden) {
                        Text("已停止推荐", color = InkTertiary, fontSize = 11.sp)
                    } else {
                        val percent = (progress * 100).toInt()
                        val meta = when {
                            item.positionMs <= 0 -> "尚未观看 · ${timeText(item.durationMs)}"
                            percent >= 98 -> "已看完 · ${timeText(item.durationMs)}"
                            else -> "已看 ${percent}% · ${timeText(item.positionMs)} / ${timeText(item.durationMs)}"
                        }
                        Text(meta, color = InkSecondary, fontSize = 11.sp, style = TabularStyle)
                    }
                }

                if (hidden) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(50))
                            .background(SurfaceRaised)
                            .clickable(enabled = restoringId.isEmpty()) { restore(item) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(if (restoringId == item.assetId) "恢复中" else "恢复", color = InkPrimary, fontSize = 12.sp)
                    }
                } else {
                    Icon(AppIcons.ChevronRight, null, tint = InkTertiary, modifier = Modifier.size(16.dp))
                }
            }
        }
        if (more) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .specularGlass(RoundedCornerShape(50), fill = SurfaceQuiet, rimStrength = 0.6f)
                            .clickable(enabled = !busy, onClick = loadMore)
                            .padding(horizontal = 22.dp, vertical = 10.dp)
                    ) {
                        Text(if (busy) "加载中…" else "加载更多", color = InkSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SourceLibrary(
    serverBase: String,
    sources: List<JSONObject>,
    cacheStats: CacheStats,
    onSwitchServer: () -> Unit,
    hidden: () -> Unit,
    cache: () -> Unit,
    scan: (String) -> Unit
) {
    val totalCacheBytes = cacheStats.imageBytes + cacheStats.subtitleBytes + cacheStats.videoBytes
    Column(
        Modifier
            .fillMaxSize()
            .background(CinemaCanvas)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Hero Server Telemetry Bento Card with live AGSL aurora shimmer & pulsing radar orb
        Box(
            Modifier
                .fillMaxWidth()
                .specularGlass(RoundedCornerShape(20.dp), fill = SurfaceQuiet, rimStrength = 1.15f)
        ) {
            Box(Modifier.matchParentSize().alpha(0.65f)) {
                AnamorphicAuroraBackdrop(intensity = 0.8f)
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    Modifier
                        .size(44.dp)
                        .specularGlass(RoundedCornerShape(13.dp), fill = Color(0x9912110F), rimStrength = 1f),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(AppIcons.Server, null, tint = Champagne, modifier = Modifier.size(21.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PulsingStatusOrb(SageGreen)
                        Text("实时媒体服务在线", color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        serverBase.removePrefix("http://").removePrefix("https://"),
                        color = Champagne.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TabularStyle
                    )
                }
                Box(
                    Modifier
                        .specularGlass(RoundedCornerShape(50), fill = Color(0xAA1F1D1A), rimStrength = 0.85f)
                        .clickable(onClick = onSwitchServer)
                        .padding(horizontal = 15.dp, vertical = 7.5.dp)
                ) {
                    Text("切换", color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Media sources section
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("媒体目录", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Text("${sources.size} 项", color = InkTertiary, fontSize = 11.sp, style = TabularStyle)
            }
            if (sources.isEmpty()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .specularGlass(RoundedCornerShape(18.dp), fill = SurfaceQuiet, rimStrength = 0.6f)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("尚未配置媒体目录", color = InkTertiary, fontSize = 13.sp)
                }
            } else {
                Column(Modifier.specularGlass(RoundedCornerShape(18.dp), fill = SurfaceQuiet, rimStrength = 0.65f)) {
                    sources.forEachIndexed { idx, source ->
                        val status = source.optString("status")
                        val (statusText, statusColor) = when (status) {
                            "ready" -> "已就绪" to SageGreen
                            "scanning", "pending" -> "正在扫描" to AmberMuted
                            "degraded" -> "部分影片不可用" to AmberMuted
                            else -> "暂时离线" to CrimsonMuted
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Icon(AppIcons.Folder, null, tint = Champagne.copy(alpha = 0.85f), modifier = Modifier.size(21.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    source.optString("name"),
                                    color = InkPrimary,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(5.5.dp).clip(CircleShape).background(statusColor))
                                    Text(statusText, color = InkSecondary, fontSize = 11.sp)
                                }
                            }
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(SurfaceRaised)
                                    .clickable(enabled = status != "scanning") { scan(source.getString("id")) }
                                    .padding(horizontal = 15.dp, vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (status == "scanning") {
                                    CircularProgressIndicator(Modifier.size(13.dp), color = AmberMuted, strokeWidth = 1.6.dp)
                                } else {
                                    Text("扫描", color = InkPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        if (idx < sources.lastIndex) HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 18.dp))
                    }
                }
            }
        }

        // Management section
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("偏好与存储", color = InkSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 2.dp))
            Column(Modifier.specularGlass(RoundedCornerShape(18.dp), fill = SurfaceQuiet, rimStrength = 0.65f)) {
                PreferenceRow(AppIcons.EyeOff, "不喜欢的视频", "管理已屏蔽推荐的影片", hidden)
                HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 18.dp))
                PreferenceRow(AppIcons.HardDrive, "存储与缓存", "${cacheStats.visits} 条足迹 · ${bytesText(totalCacheBytes)}", cache)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ServerInfoSheet(
    serverBase: String,
    onDismiss: () -> Unit,
    onRefreshFeed: () -> Unit,
    onOpenCache: () -> Unit,
    onDisconnect: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceQuiet,
        contentColor = InkPrimary,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = 12.dp)
                    .size(width = 36.dp, height = 3.5.dp)
                    .clip(CircleShape)
                    .background(Champagne.copy(alpha = 0.35f))
            )
        }
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(bottom = 30.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PulsingStatusOrb(SageGreen)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("当前媒体服务器", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = InkPrimary)
                    Text(serverBase, fontSize = 12.sp, color = Champagne.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = TabularStyle)
                }
            }

            Column(Modifier.specularGlass(RoundedCornerShape(16.dp), fill = SurfaceRaised, rimStrength = 0.65f)) {
                PreferenceRow(AppIcons.Refresh, "重新拉取推荐流", "换一批新的视频片段") {
                    onDismiss(); onRefreshFeed()
                }
                HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 18.dp))
                PreferenceRow(AppIcons.HardDrive, "存储与缓存", "管理本机缓存、封面与触感反馈") {
                    onDismiss(); onOpenCache()
                }
                HorizontalDivider(color = DividerHair, modifier = Modifier.padding(horizontal = 18.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onDismiss(); onDisconnect() }
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(AppIcons.Swap, null, tint = CrimsonMuted, modifier = Modifier.size(20.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("切换服务器", color = CrimsonMuted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("返回连接配置页更换地址或口令", color = InkTertiary, fontSize = 11.sp)
                    }
                    Icon(AppIcons.ChevronRight, null, tint = InkTertiary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
internal fun ActionIcon(
    icon: ImageVector,
    label: String,
    color: Color = InkPrimary,
    active: Boolean = false,
    floating: Boolean = false,
    action: () -> Unit
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) 0.82f else 1f,
        spring(dampingRatio = 0.5f, stiffness = 500f),
        label = "rail-press"
    )
    val popScale = remember { Animatable(1f) }
    LaunchedEffect(active) {
        if (active) {
            popScale.snapTo(0.76f)
            popScale.animateTo(1.26f, spring(dampingRatio = 0.40f, stiffness = 550f))
            popScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 400f))
        }
    }
    Column(
        Modifier
            .width(56.dp)
            .clickable(source, indication = null, onClick = action)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(44.dp)
                .scale(pressScale)
                .let { m ->
                    if (floating) {
                        m.specularGlass(
                            CircleShape,
                            fill = if (active) Color(0xBB1E1A16) else Color(0x8012110F),
                            rimStrength = if (active) 1.25f else 0.75f
                        )
                    } else m
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = color, modifier = Modifier.size(22.dp).scale(popScale.value))
        }
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            color = InkPrimary.copy(alpha = 0.90f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            style = LocalTextStyle.current.copy(
                shadow = if (floating) Shadow(Color.Black.copy(alpha = 0.85f), Offset(0f, 1f), 4f) else null
            )
        )
    }
}

@Composable
internal fun PreferenceRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    action: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = action)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = Champagne.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = InkPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotEmpty()) Text(subtitle, color = InkTertiary, fontSize = 11.sp, lineHeight = 16.sp, style = TabularStyle)
        }
        Icon(AppIcons.ChevronRight, null, tint = InkTertiary, modifier = Modifier.size(16.dp))
    }
}
