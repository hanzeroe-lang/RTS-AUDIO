package com.rtsaudio.app

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SpatialAudioMode
import com.music.bitchord.data.settings.SpatialDirection
import com.music.bitchord.playback.SpatialAudioProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class RtsTrack(
    val uri: Uri,
    val title: String,
    val artist: String?,
    val fileName: String?,
)

/**
 * Single app-wide ExoPlayer whose audio sink runs BarrMusic's
 * [SpatialAudioProcessor] directly in the default processor chain - the same
 * PCM16 stereo path BarrMusic's player uses. Every RTS control writes straight
 * to the processor's @Volatile fields, so changes are audible immediately
 * without restarting playback.
 */
object RtsPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var appContext: Context
    private lateinit var prefs: android.content.SharedPreferences
    private var initialized = false

    private lateinit var processor: SpatialAudioProcessor
    private lateinit var player: ExoPlayer

    val isPlaying = MutableStateFlow(false)
    val isBuffering = MutableStateFlow(false)
    val durationMs = MutableStateFlow(0L)
    val positionMs = MutableStateFlow(0L)
    val currentTrack = MutableStateFlow<RtsTrack?>(null)
    val error = MutableStateFlow<String?>(null)

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        prefs = appContext.getSharedPreferences("rts_audio_player", Context.MODE_PRIVATE)

        processor = SpatialAudioProcessor()

        val renderersFactory = object : DefaultRenderersFactory(appContext) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ): AudioSink = DefaultAudioSink.Builder(context)
                // SpatialAudioProcessor accepts PCM16 stereo, exactly like
                // BarrMusic's stable PCM16 path on non-float routes.
                .setEnableFloatOutput(false)
                .setAudioProcessorChain(
                    DefaultAudioSink.DefaultAudioProcessorChain(processor),
                )
                .build()
        }.setEnableAudioFloatOutput(false)

        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        player = ExoPlayer.Builder(appContext)
            .setRenderersFactory(renderersFactory)
            .setAudioAttributes(attributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying.value = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering.value = playbackState == Player.STATE_BUFFERING
                when (playbackState) {
                    Player.STATE_READY -> {
                        error.value = null
                        val d = player.duration
                        durationMs.value = if (d == C.TIME_UNSET || d < 0L) 0L else d
                    }
                    Player.STATE_ENDED -> {
                        isPlaying.value = false
                        positionMs.value = durationMs.value
                    }
                }
            }

            override fun onPlayerError(e: PlaybackException) {
                isPlaying.value = false
                isBuffering.value = false
                error.value = "Couldn't play this file. Try importing it again."
            }
        })

        // Real-time bridge: settings flows -> processor volatile fields.
        scope.launch { AppSettings.spatialAudio.collect { processor.enabled = it } }
        scope.launch {
            AppSettings.spatialAudioMode.collect {
                processor.mode = when (it) {
                    SpatialAudioMode.ATMOS -> 1
                    SpatialAudioMode.SURROUND -> 2
                    SpatialAudioMode.CINEMA -> 3
                    SpatialAudioMode.DTSX -> 5
                    SpatialAudioMode.BARRX_PRO -> 6
                }
            }
        }
        scope.launch {
            AppSettings.spatialDirection.collect {
                processor.direction = when (it) {
                    SpatialDirection.BACK -> 1
                    SpatialDirection.ABOVE -> 2
                    SpatialDirection.BELOW -> 3
                    SpatialDirection.FRONT -> 0
                }
            }
        }
        scope.launch { AppSettings.spatialMotion.collect { processor.motion = it } }
        scope.launch { AppSettings.dtsxWidth.collect { processor.dtsxWidth = it } }
        scope.launch { AppSettings.spatialX.collect { processor.spatialX = it } }
        scope.launch { AppSettings.spatialY.collect { processor.spatialY = it } }
        scope.launch { AppSettings.barrxDistance.collect { processor.spatialDistance = it } }
        scope.launch { AppSettings.barrxAutoMotion.collect { processor.autoMotion = it } }
        scope.launch { AppSettings.barrxOrbitRadius.collect { processor.orbitRadius = it } }

        scope.launch {
            while (true) {
                if (player.isPlaying) {
                    positionMs.value = player.currentPosition.coerceAtLeast(0L)
                }
                delay(200L)
            }
        }

        restoreLastTrack()
    }

    private fun restoreLastTrack() {
        val saved = prefs.getString(KEY_URI, null) ?: return
        val uri = runCatching { Uri.parse(saved) }.getOrNull() ?: return
        val title = prefs.getString(KEY_TITLE, null) ?: return
        currentTrack.value = RtsTrack(
            uri = uri,
            title = title,
            artist = prefs.getString(KEY_ARTIST, null),
            fileName = prefs.getString(KEY_FILE_NAME, null),
        )
        runCatching {
            player.setMediaItem(MediaItem.fromUri(uri))
            player.prepare()
        }.onFailure {
            error.value = "Couldn't open the last track. Import it again."
        }
    }

    /**
     * Imports [uri] as the current track. The metadata read happens off the UI
     * thread because content providers can be slow.
     */
    fun openTrack(uri: Uri, takePersistable: Boolean = false, playWhenReady: Boolean = true) {
        if (!::player.isInitialized) return
        error.value = null
        if (takePersistable) {
            runCatching {
                appContext.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
        }
        scope.launch {
            val info = withContextIo { describe(appContext, uri) }
            currentTrack.value = info
            positionMs.value = 0L
            durationMs.value = 0L
            prefs.edit()
                .putString(KEY_URI, uri.toString())
                .putString(KEY_TITLE, info.title)
                .putString(KEY_ARTIST, info.artist)
                .putString(KEY_FILE_NAME, info.fileName)
                .apply()
            try {
                player.setMediaItem(MediaItem.fromUri(uri))
                player.prepare()
                player.playWhenReady = playWhenReady
            } catch (e: Exception) {
                error.value = "Couldn't open this file."
            }
        }
    }

    fun togglePlayPause() {
        if (!::player.isInitialized) return
        if (player.playbackState == Player.STATE_ENDED) {
            player.seekTo(0L)
            positionMs.value = 0L
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.mediaItemCount == 0) return
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
    }

    fun seekTo(ms: Long) {
        if (!::player.isInitialized) return
        val target = ms.coerceIn(0L, durationMs.value.coerceAtLeast(0L))
        player.seekTo(target)
        positionMs.value = target
    }

    fun skipBy(deltaMs: Long) {
        if (!::player.isInitialized) return
        seekTo(player.currentPosition + deltaMs)
    }

    private suspend fun <T> withContextIo(block: () -> T): T =
        kotlinx.coroutines.withContext(Dispatchers.IO) { block() }

    private fun describe(context: Context, uri: Uri): RtsTrack {
        var displayName: String? = null
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0) displayName = cursor.getString(index)
                }
            }
        }

        var metaTitle: String? = null
        var metaArtist: String? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
        } catch (_: Exception) {
            // Missing metadata is normal; fall back to the file name.
        } finally {
            runCatching { retriever.release() }
        }

        val file = displayName?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        val title = metaTitle?.trim()?.takeIf { it.isNotEmpty() }
            ?: file?.substringBeforeLast('.')?.takeIf { it.isNotEmpty() }
            ?: "Unknown track"
        val artist = metaArtist?.trim()?.takeIf { it.isNotEmpty() }
        return RtsTrack(uri = uri, title = title, artist = artist, fileName = file)
    }

    private const val KEY_URI = "uri"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_FILE_NAME = "file_name"
}
