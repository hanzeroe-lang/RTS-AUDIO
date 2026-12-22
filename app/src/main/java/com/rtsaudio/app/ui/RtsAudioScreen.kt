package com.rtsaudio.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SpatialAudioMode
import com.rtsaudio.app.R
import com.rtsaudio.app.RtsPlayer
import com.rtsaudio.app.RtsTrack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Minimal icon aliases so the ported RTS block keeps BarrMusic's names. */
private object SfIcons {
    val SurroundSound: ImageVector get() = Icons.Rounded.SurroundSound
    val Check: ImageVector get() = Icons.Rounded.Check
    val ChevronRight: ImageVector get() = Icons.Rounded.ChevronRight
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun RtsAudioScreen() {
    val context = LocalContext.current
    val track by RtsPlayer.currentTrack.collectAsStateWithLifecycle()
    val isPlaying by RtsPlayer.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by RtsPlayer.isBuffering.collectAsStateWithLifecycle()
    val durationMs by RtsPlayer.durationMs.collectAsStateWithLifecycle()
    val positionMs by RtsPlayer.positionMs.collectAsStateWithLifecycle()
    val error by RtsPlayer.error.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            RtsPlayer.openTrack(uri, takePersistable = true, playWhenReady = true)
        }
    }
    val pickTrack = { picker.launch(arrayOf("audio/*")) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RtsBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            AppHeader()
            Spacer(Modifier.height(18.dp))

            TrackCard(
                track = track,
                isPlaying = isPlaying,
                isBuffering = isBuffering,
                durationMs = durationMs,
                positionMs = positionMs,
                error = error,
                onPickTrack = pickTrack,
            )

            Spacer(Modifier.height(14.dp))

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = RtsCard),
                modifier = Modifier.fillMaxWidth(),
            ) {
                RtsSpatialSection()
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "RTS 3D spatial engine · same processor and controls as BarrMusic",
                style = MaterialTheme.typography.labelSmall,
                color = RtsMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun AppHeader() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.foundation.Image(
                painter = painterResource(R.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "RTS AUDIO",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = RtsText,
            )
            Text(
                text = "3D spatial audio for your tracks",
                style = MaterialTheme.typography.bodySmall,
                color = RtsMuted,
            )
        }
    }
}

@Composable
private fun TrackCard(
    track: RtsTrack?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    durationMs: Long,
    positionMs: Long,
    error: String?,
    onPickTrack: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = RtsCard),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
        ) {
            if (track == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(RtsCardElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LibraryMusic,
                            contentDescription = null,
                            tint = RtsGreen,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "No track yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = RtsText,
                        )
                        Text(
                            text = "Import a song from your device to start",
                            style = MaterialTheme.typography.bodySmall,
                            color = RtsMuted,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onPickTrack,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RtsGreen,
                        contentColor = Color.Black,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Import track", fontWeight = FontWeight.SemiBold)
                }
            } else {
                TrackControls(
                    track = track,
                    isPlaying = isPlaying,
                    isBuffering = isBuffering,
                    durationMs = durationMs,
                    positionMs = positionMs,
                    onPickTrack = onPickTrack,
                )
            }
            if (error != null) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFFF6B6B),
                )
            }
        }
    }
}

@Composable
private fun TrackControls(
    track: RtsTrack,
    isPlaying: Boolean,
    isBuffering: Boolean,
    durationMs: Long,
    positionMs: Long,
    onPickTrack: () -> Unit,
) {
    var dragValue by remember(track.uri) { mutableStateOf<Float?>(null) }
    val progress = if (durationMs > 0L) {
        (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = RtsText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = buildList {
                track.artist?.let { add(it) }
                track.fileName
                    ?.takeIf { it.substringBeforeLast('.') != track.title && track.artist == null }
                    ?.let { add(it) }
            }.joinToString(" · ")
            if (subtitle.isNotEmpty()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = RtsMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        TextButton(onClick = onPickTrack) {
            Text("Change", color = RtsGreen, fontWeight = FontWeight.SemiBold)
        }
    }

    Spacer(Modifier.height(10.dp))
    Slider(
        value = dragValue ?: progress,
        onValueChange = { dragValue = it },
        onValueChangeFinished = {
            val target = dragValue
            if (target != null && durationMs > 0L) {
                RtsPlayer.seekTo((target * durationMs).toLong())
            }
            dragValue = null
        },
        colors = SliderDefaults.colors(
            thumbColor = RtsGreen,
            activeTrackColor = RtsGreen,
            inactiveTrackColor = RtsHairline,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(formatTime(positionMs), style = MaterialTheme.typography.labelSmall, color = RtsMuted)
        Text(formatTime(durationMs), style = MaterialTheme.typography.labelSmall, color = RtsMuted)
    }

    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { RtsPlayer.skipBy(-10_000L) }) {
            Icon(
                imageVector = Icons.Rounded.Replay10,
                contentDescription = "Back 10 seconds",
                tint = RtsText,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.width(22.dp))
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(RtsGreen)
                .clickable { RtsPlayer.togglePlayPause() },
            contentAlignment = Alignment.Center,
        ) {
            if (isBuffering && !isPlaying) {
                CircularProgressIndicator(
                    color = Color.Black,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.Black,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(Modifier.width(22.dp))
        IconButton(onClick = { RtsPlayer.skipBy(10_000L) }) {
            Icon(
                imageVector = Icons.Rounded.Forward10,
                contentDescription = "Forward 10 seconds",
                tint = RtsText,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/**
 * RTS: 3D controls - ported from BarrMusic's SettingsSheet.kt, including the
 * mode chooser, Auto Rotate switch, direction dome, Closeness slider and the
 * DTS:X width control. The callbacks point at the same AppSettings methods.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RtsSpatialSection() {
    val settingsScope = rememberCoroutineScope()
    val spatialAudio by AppSettings.spatialAudio.collectAsStateWithLifecycle()
    val spatialAudioMode by AppSettings.spatialAudioMode.collectAsStateWithLifecycle()
    val spatialAudioModeChosen by AppSettings.spatialAudioModeChosen.collectAsStateWithLifecycle()
    var spatialModeListOpen by remember { mutableStateOf(false) }
    LaunchedEffect(spatialAudio) { if (!spatialAudio) spatialModeListOpen = false }
    val spatialX by AppSettings.spatialX.collectAsStateWithLifecycle()
    val spatialY by AppSettings.spatialY.collectAsStateWithLifecycle()
    val barrxAutoMotion by AppSettings.barrxAutoMotion.collectAsStateWithLifecycle()
    val barrxOrbitRadius by AppSettings.barrxOrbitRadius.collectAsStateWithLifecycle()
    val barrxDistance by AppSettings.barrxDistance.collectAsStateWithLifecycle()
    val dtsxWidth by AppSettings.dtsxWidth.collectAsStateWithLifecycle()
    val spatialReveal = remember { BringIntoViewRequester() }

    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        SettingsRow(
            icon = SfIcons.SurroundSound,
            title = "Spatial Audio [Beta]",
            subtitle = if (spatialAudio) "${spatialAudioMode.label}: ${spatialAudioMode.detail}" else "Immersive 3D soundstage for any headphones. Off by default.",
            trailing = {
                IosSwitch(
                    checked = spatialAudio,
                    onCheckedChange = AppSettings::setSpatialAudio,
                )
            },
            onClick = { AppSettings.setSpatialAudio(!spatialAudio) },
        )
        AnimatedVisibility(
            visible = spatialAudio,
            enter = expandVertically(tween(280), expandFrom = Alignment.Top) +
                fadeIn(tween(180)),
            exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) +
                fadeOut(tween(140)),
        ) {
            Column(
                Modifier
                    .padding(start = 56.dp, end = 16.dp, bottom = 10.dp)
                    .bringIntoViewRequester(spatialReveal),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val showModeList = spatialModeListOpen || !spatialAudioModeChosen
                AnimatedVisibility(
                    visible = showModeList,
                    enter = expandVertically(tween(260), expandFrom = Alignment.Top) +
                        fadeIn(tween(200)),
                    exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) +
                        fadeOut(tween(120)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        SpatialAudioMode.entries.forEach { mode ->
                            val selected = mode == spatialAudioMode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        AppSettings.setSpatialAudioMode(mode)
                                        spatialModeListOpen = false
                                        settingsScope.launch {
                                            delay(300)
                                            spatialReveal.bringIntoView()
                                        }
                                    }
                                    .padding(vertical = 8.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (mode == SpatialAudioMode.BARRX_PRO) {
                                            androidx.compose.foundation.Image(
                                                painter = painterResource(R.drawable.ic_rts3d),
                                                contentDescription = null,
                                                modifier = Modifier
                                                    .width(21.dp)
                                                    .height(11.dp)
                                                    .padding(end = 5.dp),
                                            )
                                        }
                                        Text(mode.label, style = MaterialTheme.typography.bodyMedium, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                                    }
                                    Text(mode.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (selected) {
                                    Icon(SfIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(
                    visible = !showModeList,
                    enter = expandVertically(tween(300), expandFrom = Alignment.Top) +
                        fadeIn(tween(220, delayMillis = 40)),
                    exit = shrinkVertically(tween(220), shrinkTowards = Alignment.Top) +
                        fadeOut(tween(120)),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    spatialModeListOpen = true
                                    settingsScope.launch {
                                        delay(260)
                                        spatialReveal.bringIntoView()
                                    }
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (spatialAudioMode == SpatialAudioMode.BARRX_PRO) {
                                        androidx.compose.foundation.Image(
                                            painter = painterResource(R.drawable.ic_rts3d),
                                            contentDescription = null,
                                            modifier = Modifier
                                                .width(21.dp)
                                                .height(11.dp)
                                                .padding(end = 5.dp),
                                        )
                                    }
                                    Text(spatialAudioMode.label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                                }
                                Text(spatialAudioMode.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("Change", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            Icon(SfIcons.ChevronRight, contentDescription = "Change mode", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }

                        if (spatialAudioMode == SpatialAudioMode.SURROUND) {
                            Text("BarrMusic Surround-Sound is tuned for clean, Apple-like 3D depth and instrument layering (no direction gimmicks).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                        }
                        if (spatialAudioMode == SpatialAudioMode.BARRX_PRO) {
                            val bxAccent = Color(0xFF34C759)
                            val bxBg = Color(0xFF1B1B1D)
                            val bxLabel = Color(0xFF8E8E93)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(bxBg)
                                    .padding(horizontal = 16.dp, vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Auto Rotate",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = bxLabel,
                                )
                                Spacer(Modifier.height(8.dp))
                                IosSwitch(
                                    checked = barrxAutoMotion,
                                    onCheckedChange = AppSettings::setBarrxAutoMotion,
                                )
                                Spacer(Modifier.height(22.dp))
                                BarrxDirectionPad(
                                    x = spatialX,
                                    y = spatialY,
                                    autoMotion = barrxAutoMotion,
                                    orbitRadius = barrxOrbitRadius,
                                    accent = bxAccent,
                                    onChange = { nx, ny ->
                                        AppSettings.setSpatialX(nx)
                                        AppSettings.setSpatialY(ny)
                                    },
                                    onOrbitRadiusChange = AppSettings::setBarrxOrbitRadius,
                                    modifier = Modifier.size(228.dp),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Direction",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = bxLabel,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(26.dp))
                                Slider(
                                    value = barrxDistance,
                                    onValueChange = { AppSettings.setBarrxDistance(it) },
                                    valueRange = 0f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = bxAccent,
                                        activeTrackColor = Color(0xFFD1D1D6),
                                        inactiveTrackColor = Color(0xFF7C7C80),
                                        activeTickColor = Color.Transparent,
                                        inactiveTickColor = Color.Transparent,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Closeness",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = bxLabel,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = if (barrxAutoMotion) {
                                        "Drag the ball toward the middle for more bleed in both ears, or outward for a tighter orbit."
                                    } else {
                                        "Drag the ball to place the sound around you."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF6E6E73),
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (spatialAudioMode == SpatialAudioMode.DTSX) {
                            Text("Width / Intensity: ${dtsxWidth}%", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 8.dp))
                            Slider(
                                value = dtsxWidth.toFloat(),
                                onValueChange = { AppSettings.setDtsxWidth(it.toInt()) },
                                valueRange = 0f..100f,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared UI atoms (ported from BarrMusic's SettingsSheet.kt / IosSwitch.kt).
// ---------------------------------------------------------------------------

private val ROW_INSET = 16.dp
private val ICON_SIZE = 22.dp
private val ICON_GAP = 14.dp

@Composable
private fun SettingsRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 52.dp)
            .padding(horizontal = ROW_INSET, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(ICON_SIZE),
            )
        }
        Spacer(Modifier.width(ICON_GAP))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(
                imageVector = SfIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * The iOS 26 switch: a wide green capsule and a white pill of a thumb that
 * stretches toward where it is going while pressed. Same drawing as BarrMusic.
 */
@Composable
private fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f),
        label = "iosSwitchThumb",
    )
    val stretch by animateFloatAsState(
        targetValue = if (pressed) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "iosSwitchStretch",
    )
    val track by animateColorAsState(
        targetValue = when {
            checked && dark -> Color(0xFF30D158)
            checked -> Color(0xFF34C759)
            else -> Color(0xFF8E8E93).copy(alpha = if (dark) 0.36f else 0.22f)
        },
        label = "iosSwitchTrack",
    )
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(
                if (onCheckedChange != null) {
                    Modifier
                        .toggleable(
                            value = checked,
                            enabled = enabled,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.Switch,
                            onValueChange = onCheckedChange,
                        )
                } else {
                    Modifier
                },
            )
            .size(TrackWidth, TrackHeight)
            .clip(CircleShape)
            .background(track),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .graphicsLayer {
                    val travel = (TrackWidth - ThumbWidth - ThumbPadding * 2).toPx()
                    val x = ThumbPadding.toPx() + travel * position
                    translationX = if (ltr) x else -x
                    transformOrigin = TransformOrigin(if (checked == ltr) 1f else 0f, 0.5f)
                    scaleX = stretch
                }
                .size(ThumbWidth, ThumbHeight)
                .shadow(2.dp, CircleShape)
                .background(Color.White, CircleShape),
        )
    }
}

private val TrackWidth = 64.dp
private val TrackHeight = 28.dp
private val ThumbWidth = 40.dp
private val ThumbHeight = 24.dp
private val ThumbPadding = 2.dp

/**
 * The RTS: 3D direction dome. Kept line-for-line equivalent to BarrMusic's
 * BarrxDirectionPad so the ball, auto-orbit maths and drag mapping match.
 */
@Composable
private fun BarrxDirectionPad(
    x: Float,
    y: Float,
    autoMotion: Boolean,
    orbitRadius: Float,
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
                    if (last != 0L) {
                        autoT += (now - last) / 1_000_000_000f
                    }
                    last = now
                }
            }
        }
    }
    val autoMotionNow by rememberUpdatedState(autoMotion)
    val onChangeNow by rememberUpdatedState(onChange)
    val onOrbitNow by rememberUpdatedState(onOrbitRadiusChange)
    val dispX: Float
    val dispY: Float
    if (autoMotion) {
        val t = autoT
        // Matches the processor: orbit the dome at the listener's chosen radius.
        val angle = t * 0.3927f + 0.10f * kotlin.math.sin(t * 0.37f + 0.8f) +
            x.coerceIn(-1f, 1f) * 0.70f + y.coerceIn(-1f, 1f) * 0.35f
        val base = orbitRadius.coerceIn(0.20f, 1f)
        val radius = (base * (1f + 0.04f * kotlin.math.sin(t * 0.61f + 0.3f) +
            0.015f * kotlin.math.sin(t * 1.43f))).coerceIn(0.15f, 1f)
        dispX = (radius * kotlin.math.cos(angle)).coerceIn(-1f, 1f)
        dispY = (radius * kotlin.math.sin(angle)).coerceIn(-1f, 1f)
    } else {
        dispX = x.coerceIn(-1f, 1f)
        dispY = y.coerceIn(-1f, 1f)
    }
    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val reach = kotlin.math.min(size.width, size.height) * 0.43f
                    var vx = (change.position.x - cx) / reach
                    var vy = -(change.position.y - cy) / reach
                    val len = kotlin.math.sqrt(vx * vx + vy * vy)
                    if (autoMotionNow) {
                        // In auto mode the drag sets how far from the centre the
                        // ball orbits: inward = more bleed in both ears.
                        onOrbitNow(len.coerceIn(0.20f, 1f))
                    } else {
                        if (len > 1f) {
                            vx /= len
                            vy /= len
                        }
                        onChangeNow(vx.coerceIn(-1f, 1f), vy.coerceIn(-1f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val pos = event.changes.firstOrNull()?.position ?: continue
                        if (event.changes.any { it.pressed }) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val reach = kotlin.math.min(size.width, size.height) * 0.43f
                            var vx = (pos.x - cx) / reach
                            var vy = -(pos.y - cy) / reach
                            val len = kotlin.math.sqrt(vx * vx + vy * vy)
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
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val r = size.minDimension / 2f - 4.dp.toPx()
            // Dark disc.
            drawCircle(color = Color(0xFF232326), radius = r, center = c)
            // Fine grid, clipped to the disc by chord maths.
            val step = 18.dp.toPx()
            val grid = Color.White.copy(alpha = 0.16f)
            var gy = c.y - r + step
            while (gy < c.y + r) {
                val dy = gy - c.y
                val half = kotlin.math.sqrt((r * r - dy * dy).coerceAtLeast(0f)) - 4f
                if (half > 0f) drawLine(grid, Offset(c.x - half, gy), Offset(c.x + half, gy), strokeWidth = 1.2f)
                gy += step
            }
            var gx = c.x - r + step
            while (gx < c.x + r) {
                val dx = gx - c.x
                val half = kotlin.math.sqrt((r * r - dx * dx).coerceAtLeast(0f)) - 4f
                if (half > 0f) drawLine(grid, Offset(gx, c.y - half), Offset(gx, c.y + half), strokeWidth = 1.2f)
                gx += step
            }
            // Clean white outline.
            drawCircle(color = Color.White, radius = r, center = c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()))
            // Direction ball riding near the rim.
            var bxv = dispX
            var byv = dispY
            val bl = kotlin.math.sqrt(bxv * bxv + byv * byv)
            if (bl > 1f) {
                bxv /= bl
                byv /= bl
            }
            val ball = Offset(c.x + bxv * r * 0.89f, c.y - byv * r * 0.89f)
            drawCircle(color = accent, radius = 10.dp.toPx(), center = ball)
            drawCircle(color = Color(0xFF1B1B1D), radius = 11.5.dp.toPx(), center = ball, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
