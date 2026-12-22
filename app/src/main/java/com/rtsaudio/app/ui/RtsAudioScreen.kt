package com.rtsaudio.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.rtsaudio.app.AppUpdateChecker
import com.rtsaudio.app.BuildConfig
import com.rtsaudio.app.RtsPlayer
import com.rtsaudio.app.RtsTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun RtsAudioScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val track by RtsPlayer.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by RtsPlayer.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by RtsPlayer.isBuffering.collectAsStateWithLifecycle()
    val durationMs by RtsPlayer.durationMs.collectAsStateWithLifecycle()
    val positionMs by RtsPlayer.positionMs.collectAsStateWithLifecycle()
    val error by RtsPlayer.error.collectAsStateWithLifecycle()

    val spatialX by AppSettings.spatialX.collectAsStateWithLifecycle()
    val spatialY by AppSettings.spatialY.collectAsStateWithLifecycle()
    val autoRotate by AppSettings.barrxAutoMotion.collectAsStateWithLifecycle()
    val orbitRadius by AppSettings.barrxOrbitRadius.collectAsStateWithLifecycle()
    val distance by AppSettings.barrxDistance.collectAsStateWithLifecycle()
    // "Closeness" reads left-to-right: far on the left, close on the right.
    // The DSP's spatialDistance is the opposite (0 = close, 1 = far), so the
    // slider is inverted here; dragging right audibly pulls the sound closer.
    val closeness = (1f - distance).coerceIn(0f, 1f)
    val playGlow by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "playGlow",
    )

    val update by AppUpdateChecker.available.collectAsStateWithLifecycle()
    val download by AppUpdateChecker.download.collectAsStateWithLifecycle()
    val checking by AppUpdateChecker.checking.collectAsStateWithLifecycle()
    val checked by AppUpdateChecker.checked.collectAsStateWithLifecycle()
    var manualCheck by remember { mutableStateOf(false) }
    var showUpdate by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            RtsPlayer.openTrack(uri, takePersistable = true, playWhenReady = true)
        }
    }
    val pickTrack = { picker.launch(arrayOf("audio/*")) }

    LaunchedEffect(Unit) {
        runCatching { AppUpdateChecker.clearCache(context) }
        AppUpdateChecker.check()
    }
    LaunchedEffect(update) {
        if (update != null) showUpdate = true
    }

    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(60)
        entered = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF1D1D1D), RtsBackground, Color(0xFF161616)),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "RTS: AUDIO",
                fontSize = 12.sp,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.Medium,
                color = RtsMuted,
                modifier = Modifier.softEntrance(entered, 0),
            )

            Spacer(Modifier.height(18.dp))
            TrackPill(
                track = track,
                onPickTrack = pickTrack,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 340.dp)
                    .softEntrance(entered, 1),
            )

            Spacer(Modifier.height(26.dp))
            SectionLabel("Auto Rotate", Modifier.softEntrance(entered, 2))
            Spacer(Modifier.height(12.dp))
            MinimalSwitch(
                checked = autoRotate,
                onCheckedChange = { AppSettings.setBarrxAutoMotion(it) },
                modifier = Modifier.softEntrance(entered, 3),
            )

            Spacer(Modifier.height(28.dp))
            val screenWidth = LocalConfiguration.current.screenWidthDp.dp
            val padSize = minOf(screenWidth - 92.dp, 310.dp).coerceAtLeast(200.dp)
            Box(Modifier.softEntrance(entered, 4), contentAlignment = Alignment.Center) {
                // Soft ambient halo that breathes in on play and fades away on
                // pause, matching the audible fade-out/fade-in.
                Box(
                    modifier = Modifier
                        .size(padSize)
                        .graphicsLayer { alpha = playGlow }
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    RtsBlue.copy(alpha = 0.24f),
                                    RtsBlue.copy(alpha = 0.08f),
                                    Color.Transparent,
                                ),
                                radius = Float.POSITIVE_INFINITY,
                            ),
                            CircleShape,
                        ),
                )
                DirectionPad(
                    x = spatialX,
                    y = spatialY,
                    autoMotion = autoRotate,
                    orbitRadius = orbitRadius,
                    isPlaying = isPlaying,
                    glow = playGlow,
                    accent = RtsBlue,
                    onChange = { nx, ny ->
                        AppSettings.setSpatialX(nx)
                        AppSettings.setSpatialY(ny)
                    },
                    onOrbitRadiusChange = AppSettings::setBarrxOrbitRadius,
                    modifier = Modifier.size(padSize),
                )
            }
            Spacer(Modifier.height(2.dp))
            SectionLabel("Direction", Modifier.softEntrance(entered, 5))

            Spacer(Modifier.height(26.dp))
            MinimalSlider(
                value = closeness,
                onChange = { closenessValue ->
                    AppSettings.setBarrxDistance((1f - closenessValue).coerceIn(0f, 1f))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 340.dp)
                    .softEntrance(entered, 6),
            )
            Spacer(Modifier.height(12.dp))
            SectionLabel("Closeness", Modifier.softEntrance(entered, 7))

            Spacer(Modifier.height(26.dp))
            PlayerControls(
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                durationMs = durationMs,
                positionMs = positionMs,
                modifier = Modifier.softEntrance(entered, 8),
            )

            if (error != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = error.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFB0B0B5),
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(Modifier.height(26.dp))
            Row(
                modifier = Modifier.softEntrance(entered, 9),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    fontSize = 10.sp,
                    color = Color(0xFF5A5A5F),
                )
                Text(
                    text = "  ·  ",
                    fontSize = 10.sp,
                    color = Color(0xFF5A5A5F),
                )
                val label = when {
                    checking -> "Checking…"
                    update != null -> "Update available"
                    manualCheck && checked -> "Up to date"
                    else -> "Check for updates"
                }
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = if (update != null) RtsBlueSoft else Color(0xFF7A7A80),
                    modifier = Modifier.clickable {
                        manualCheck = true
                        if (update != null) {
                            showUpdate = true
                        } else {
                            AppUpdateChecker.resetDownload()
                            scope.launch { AppUpdateChecker.check() }
                        }
                    },
                )
            }
            Spacer(Modifier.height(22.dp))
        }

        val info = update
        if (showUpdate && info != null) {
            UpdateDialog(
                version = info.version,
                releaseUrl = info.releaseUrl,
                notes = info.notes,
                hasApk = info.apkUrl != null,
                download = download,
                onDownload = { AppUpdateChecker.startDownload(context) },
                onInstall = { file -> AppUpdateChecker.installApk(context, file) },
                onOpenRelease = {
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(info.releaseUrl)))
                    }
                },
                onDismiss = {
                    showUpdate = false
                    if (download !is AppUpdateChecker.DownloadState.Downloading) {
                        AppUpdateChecker.dismiss()
                    }
                },
            )
        }
    }
}

@Composable
private fun Modifier.softEntrance(entered: Boolean, index: Int): Modifier {
    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(
            durationMillis = 620,
            delayMillis = index * 55,
            easing = FastOutSlowInEasing,
        ),
        label = "entrance$index",
    )
    return this.graphicsLayer {
        alpha = progress
        translationY = (1f - progress) * 26.dp.toPx()
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = 0.3.sp,
        color = RtsMuted,
        textAlign = TextAlign.Center,
        modifier = modifier,
    )
}

@Composable
private fun TrackPill(
    track: RtsTrack?,
    onPickTrack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "pillScale",
    )
    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(56.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(RtsBlue)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onPickTrack,
            )
            .padding(start = 24.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Crossfade(
            targetState = track?.title?.uppercase() ?: "IMPORT TRACK",
            animationSpec = tween(320),
            label = "trackTitle",
            modifier = Modifier.weight(1f),
        ) { title ->
            Text(
                text = title,
                color = Color.White,
                fontSize = 14.sp,
                letterSpacing = 0.6.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(RtsKnob),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (track == null) Icons.Rounded.FolderOpen else Icons.Rounded.MusicNote,
                contentDescription = if (track == null) "Import track" else "Change track",
                tint = Color(0xFF242428),
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun MinimalSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 620f),
        label = "switchThumb",
    )
    val stretch by animateFloatAsState(
        targetValue = if (pressed) 1.1f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 800f),
        label = "switchStretch",
    )
    val trackColor by animateColorAsState(
        targetValue = if (checked) RtsBlue else Color(0xFF3A3A3F),
        animationSpec = tween(260),
        label = "switchTrack",
    )
    Box(
        modifier = modifier
            .toggleable(
                value = checked,
                interactionSource = interaction,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .size(width = 88.dp, height = 44.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(trackColor)
            .padding(5.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer {
                    val travel = (88.dp - 34.dp - 10.dp).toPx()
                    translationX = travel * position
                    transformOrigin = TransformOrigin(if (checked) 1f else 0f, 0.5f)
                    scaleX = stretch
                }
                .size(34.dp)
                .shadow(2.dp, CircleShape)
                .background(RtsKnob, CircleShape),
        )
    }
}

/**
 * RTS: 3D direction dome: the same drag mapping and auto-orbit maths as the
 * processor and BarrMusic's BarrxDirectionPad, redrawn in the minimal style.
 */
@Composable
private fun DirectionPad(
    x: Float,
    y: Float,
    autoMotion: Boolean,
    orbitRadius: Float,
    isPlaying: Boolean,
    glow: Float,
    accent: Color,
    onChange: (Float, Float) -> Unit,
    onOrbitRadiusChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var autoT by remember { mutableStateOf(0f) }
    LaunchedEffect(autoMotion) {
        if (!autoMotion) {
            autoT = 0f
        } else {
            var last = 0L
            while (true) {
                androidx.compose.runtime.withFrameNanos { now ->
                    if (last != 0L) autoT += (now - last) / 1_000_000_000f
                    last = now
                }
            }
        }
    }
    val autoMotionNow by rememberUpdatedState(autoMotion)
    val onChangeNow by rememberUpdatedState(onChange)
    val onOrbitNow by rememberUpdatedState(onOrbitRadiusChange)

    val baseX: Float
    val baseY: Float
    if (autoMotion) {
        val t = autoT
        val angle = t * 0.3927f + 0.10f * sin(t * 0.37f + 0.8f) +
            x.coerceIn(-1f, 1f) * 0.70f + y.coerceIn(-1f, 1f) * 0.35f
        val base = orbitRadius.coerceIn(0.20f, 1f)
        val radius = (base * (1f + 0.04f * sin(t * 0.61f + 0.3f) +
            0.015f * sin(t * 1.43f))).coerceIn(0.15f, 1f)
        baseX = (radius * cos(angle)).coerceIn(-1f, 1f)
        baseY = (radius * sin(angle)).coerceIn(-1f, 1f)
    } else {
        baseX = x.coerceIn(-1f, 1f)
        baseY = y.coerceIn(-1f, 1f)
    }
    val dispX by animateFloatAsState(
        targetValue = baseX,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "ballX",
    )
    val dispY by animateFloatAsState(
        targetValue = baseY,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "ballY",
    )
    val pulse by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(700),
        label = "radarPulse",
    )

    fun handlePoint(px: Float, py: Float, width: Int, height: Int) {
        val cx = width / 2f
        val cy = height / 2f
        val reach = min(width, height) * 0.415f
        var vx = (px - cx) / reach
        var vy = -(py - cy) / reach
        val len = sqrt(vx * vx + vy * vy)
        if (autoMotionNow) {
            onOrbitNow(len.coerceIn(0.20f, 1f))
        } else {
            if (len > 1f) {
                vx /= len
                vy /= len
            }
            onChangeNow(vx.coerceIn(-1f, 1f), vy.coerceIn(-1f, 1f))
        }
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    handlePoint(change.position.x, change.position.y, size.width, size.height)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    handlePoint(pos.x, pos.y, size.width, size.height)
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val outer = size.minDimension / 2f - 3.dp.toPx()
            val r = outer - 4.dp.toPx()

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF232327), Color(0xFF1C1C1F)),
                    center = c,
                    radius = outer,
                ),
                radius = outer,
                center = c,
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.04f + 0.04f * glow),
                radius = outer - 6.dp.toPx(),
                center = c,
            )

            val step = 26.dp.toPx()
            // The grid softly dims while paused and wakes up on play.
            val grid = Color.White.copy(alpha = 0.13f + 0.10f * glow)
            var gy = c.y - r + step
            while (gy < c.y + r) {
                val dy = gy - c.y
                val half = sqrt((r * r - dy * dy).coerceAtLeast(0f)) - 2.dp.toPx()
                if (half > 0f) {
                    drawLine(
                        grid,
                        Offset(c.x - half, gy),
                        Offset(c.x + half, gy),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                gy += step
            }
            var gx = c.x - r + step
            while (gx < c.x + r) {
                val dx = gx - c.x
                val half = sqrt((r * r - dx * dx).coerceAtLeast(0f)) - 2.dp.toPx()
                if (half > 0f) {
                    drawLine(
                        grid,
                        Offset(gx, c.y - half),
                        Offset(gx, c.y + half),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                gx += step
            }

            drawCircle(
                color = Color.White.copy(alpha = 0.82f + 0.18f * glow),
                radius = outer,
                center = c,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.5.dp.toPx()),
            )

            var bx = dispX
            var by = dispY
            val bl = sqrt(bx * bx + by * by)
            if (bl > 1f) {
                bx /= bl
                by /= bl
            }
            val maxR = outer - 12.dp.toPx()
            val ball = Offset(c.x + bx * maxR, c.y - by * maxR)

            if (pulse > 0f) {
                drawCircle(
                    color = accent.copy(alpha = 0.18f * pulse),
                    radius = (18.dp.toPx() + 5.dp.toPx() * pulse),
                    center = ball,
                )
                drawCircle(
                    color = accent.copy(alpha = 0.08f * pulse),
                    radius = (26.dp.toPx() + 8.dp.toPx() * pulse),
                    center = ball,
                )
            }
            drawCircle(color = Color(0xFF111114), radius = 13.dp.toPx(), center = ball)
            drawCircle(color = accent, radius = 10.dp.toPx(), center = ball)
        }
    }
}

@Composable
private fun MinimalSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val shown = dragValue ?: value.coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = shown,
        animationSpec = if (dragging) tween(0) else spring(dampingRatio = 0.8f, stiffness = 500f),
        label = "closeness",
    )
    val onChangeNow by rememberUpdatedState(onChange)
    val padPx = with(LocalDensity.current) { 12.dp.toPx() }

    fun update(px: Float, width: Int) {
        val usable = (width - padPx * 2).coerceAtLeast(1f)
        val v = ((px - padPx) / usable).coerceIn(0f, 1f)
        dragValue = v
        onChangeNow(v)
    }

    Canvas(
        modifier = modifier
            .height(34.dp)
            .pointerInput(Unit) {
                // Horizontal-only drag: the page itself scrolls vertically, so
                // this claims the gesture reliably without fighting the scroll.
                detectHorizontalDragGestures(
                    onDragStart = { pos ->
                        dragging = true
                        update(pos.x, size.width)
                    },
                    onDragEnd = {
                        dragging = false
                        dragValue = null
                    },
                    onDragCancel = {
                        dragging = false
                        dragValue = null
                    },
                ) { change, _ ->
                    change.consume()
                    update(change.position.x, size.width)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { pos -> update(pos.x, size.width) }
            },
    ) {
        val pad = 12.dp.toPx()
        val y = size.height / 2f
        val start = Offset(pad, y)
        val end = Offset(size.width - pad, y)
        val x = start.x + (end.x - start.x) * animated

        drawLine(
            color = Color.White.copy(alpha = 0.85f),
            start = start,
            end = end,
            strokeWidth = 2.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(color = RtsBlue.copy(alpha = 0.22f), radius = 17.dp.toPx(), center = Offset(x, y))
        drawCircle(color = RtsBlue, radius = 10.dp.toPx(), center = Offset(x, y))
    }
}

@Composable
private fun PlayerControls(
    isPlaying: Boolean,
    isBuffering: Boolean,
    durationMs: Long,
    positionMs: Long,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().widthIn(max = 340.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PlaybackProgress(
            durationMs = durationMs,
            positionMs = positionMs,
            onSeek = { RtsPlayer.seekTo(it) },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatTime(positionMs),
                fontSize = 10.sp,
                color = RtsMuted,
            )
            Text(
                text = formatTime(durationMs),
                fontSize = 10.sp,
                color = RtsMuted,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            SkipButton(Icons.Rounded.Replay10, "Back 10 seconds") { RtsPlayer.skipBy(-10_000L) }
            Spacer(Modifier.width(26.dp))
            PlayPauseButton(isPlaying = isPlaying, isBuffering = isBuffering)
            Spacer(Modifier.width(26.dp))
            SkipButton(Icons.Rounded.Forward10, "Forward 10 seconds") { RtsPlayer.skipBy(10_000L) }
        }
    }
}

@Composable
private fun SkipButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 800f),
        label = "skipScale",
    )
    Box(
        modifier = Modifier
            .size(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = Color(0xFFB8B8BD),
            modifier = Modifier.size(27.dp),
        )
    }
}

@Composable
private fun PlayPauseButton(isPlaying: Boolean, isBuffering: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 700f),
        label = "playScale",
    )
    Box(
        modifier = Modifier
            .size(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(RtsBlue)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = { RtsPlayer.togglePlayPause() },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(
            targetState = when {
                isBuffering && !isPlaying -> "loading"
                isPlaying -> "pause"
                else -> "play"
            },
            animationSpec = tween(220),
            label = "playIcon",
        ) { state ->
            when (state) {
                "loading" -> androidx.compose.material3.CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(24.dp),
                )
                "pause" -> Icon(
                    imageVector = Icons.Rounded.Pause,
                    contentDescription = "Pause",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp),
                )
                else -> Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaybackProgress(
    durationMs: Long,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var dragValue by remember { mutableStateOf<Float?>(null) }
    val base = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val shown = dragValue ?: base
    val animated by animateFloatAsState(
        targetValue = shown,
        animationSpec = if (dragValue != null) tween(0) else tween(180),
        label = "progress",
    )
    val onSeekNow by rememberUpdatedState(onSeek)
    val durationNow by rememberUpdatedState(durationMs)
    val padPx = with(LocalDensity.current) { 8.dp.toPx() }

    fun update(px: Float, width: Int) {
        if (durationNow <= 0L) return
        val usable = (width - padPx * 2).coerceAtLeast(1f)
        val v = ((px - padPx) / usable).coerceIn(0f, 1f)
        dragValue = v
    }

    Canvas(
        modifier = modifier
            .height(26.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { pos -> update(pos.x, size.width) },
                    onDragEnd = {
                        dragValue?.let { v -> onSeekNow((v * durationNow).toLong()) }
                        dragValue = null
                    },
                    onDragCancel = { dragValue = null },
                ) { change, _ ->
                    change.consume()
                    update(change.position.x, size.width)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (durationNow <= 0L) return@detectTapGestures
                    val pad = 8.dp.toPx()
                    val usable = (size.width - pad * 2).coerceAtLeast(1f)
                    val v = ((pos.x - pad) / usable).coerceIn(0f, 1f)
                    onSeekNow((v * durationNow).toLong())
                }
            },
    ) {
        val pad = 8.dp.toPx()
        val y = size.height / 2f
        val start = Offset(pad, y)
        val end = Offset(size.width - pad, y)
        val x = start.x + (end.x - start.x) * animated

        drawLine(
            color = Color.White.copy(alpha = 0.18f),
            start = start,
            end = end,
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = RtsBlue,
            start = start,
            end = Offset(x, y),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )
        drawCircle(color = RtsKnob, radius = 4.dp.toPx(), center = Offset(x, y))
    }
}

@Composable
private fun UpdateDialog(
    version: String,
    releaseUrl: String,
    notes: String?,
    hasApk: Boolean,
    download: AppUpdateChecker.DownloadState,
    onDownload: () -> Unit,
    onInstall: (java.io.File) -> Unit,
    onOpenRelease: () -> Unit,
    onDismiss: () -> Unit,
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = {
        if (download !is AppUpdateChecker.DownloadState.Downloading) onDismiss()
    }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFF222224))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "UPDATE AVAILABLE",
                fontSize = 11.sp,
                letterSpacing = 1.8.sp,
                color = RtsMuted,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "RTS AUDIO v$version",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = RtsText,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Official release from github.com/hanzeroe-lang/RTS-AUDIO",
                fontSize = 11.sp,
                color = Color(0xFF707075),
                textAlign = TextAlign.Center,
            )
            if (hasApk) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Android may ask you to allow installs from RTS AUDIO for this update.",
                    fontSize = 10.sp,
                    color = Color(0xFF66666B),
                    textAlign = TextAlign.Center,
                )
            }
            if (!notes.isNullOrBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    text = notes.lineSequence().take(8).joinToString("\n"),
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Color(0xFFB8B8BD),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(20.dp))

            val status = when (val d = download) {
                is AppUpdateChecker.DownloadState.Downloading ->
                    "Downloading… ${(d.fraction * 100).toInt()}%"
                is AppUpdateChecker.DownloadState.Ready -> "Ready to install"
                is AppUpdateChecker.DownloadState.Failed -> d.message
                else -> null
            }
            if (status != null) {
                Text(
                    text = status,
                    fontSize = 12.sp,
                    color = if (download is AppUpdateChecker.DownloadState.Failed) Color(0xFFE0A0A0) else RtsMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            if (download is AppUpdateChecker.DownloadState.Downloading) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF34343A)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(download.fraction.coerceIn(0f, 1f))
                            .height(4.dp)
                            .background(RtsBlue),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            when (download) {
                is AppUpdateChecker.DownloadState.Ready -> {
                    BlueCapsuleButton("Install update", onClick = { onInstall(download.file) })
                }
                is AppUpdateChecker.DownloadState.Downloading -> {
                    Text(
                        text = "Please keep the app open",
                        fontSize = 11.sp,
                        color = Color(0xFF707075),
                    )
                }
                is AppUpdateChecker.DownloadState.Failed -> {
                    BlueCapsuleButton("Try again", onClick = onDownload)
                }
                else -> {
                    if (hasApk) {
                        BlueCapsuleButton("Download update", onClick = onDownload)
                    } else {
                        BlueCapsuleButton("Open release page", onClick = onOpenRelease)
                    }
                }
            }
            if (download !is AppUpdateChecker.DownloadState.Downloading) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Later",
                    fontSize = 13.sp,
                    color = RtsMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BlueCapsuleButton(label: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "dialogButton",
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .height(50.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(RtsBlue)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.4.sp,
        )
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0L) / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
