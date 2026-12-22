package com.rtsaudio.app

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

data class RtsTrack(
    val uri: Uri,
    val title: String,
    val artist: String?,
    val fileName: String?,
    val artwork: ByteArray? = null,
)

/**
 * Single app-wide ExoPlayer whose audio sink runs BarrMusic's
 * [SpatialAudioProcessor] directly in the default processor chain - the same
 * PCM16 stereo path BarrMusic's player uses. Every RTS control writes straight
 * to the processor's @Volatile fields, so changes are audible immediately
 * without restarting playback.
 *
 * [RtsPlaybackService] wraps this same player in a MediaSession and keeps it
 * alive in the foreground so playback continues in the background and the
 * system lock screen / Control Centre controls stay in sync.
 */
object RtsPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var appContext: Context
    private lateinit var prefs: android.content.SharedPreferences
    private var initialized = false

    private lateinit var processor: SpatialAudioProcessor
    private lateinit var player: ExoPlayer

    private var fadeJob: Job? = null
    private var fadeToken = 0
    private var fadeTarget = 1f
    private var pendingSeekOnPrepare: Long? = null

    val isPlaying = MutableStateFlow(false)
    val isBuffering = MutableStateFlow(false)
    val durationMs = MutableStateFlow(0L)
    val positionMs = MutableStateFlow(0L)
    val currentTrack = MutableStateFlow<RtsTrack?>(null)
    val error = MutableStateFlow<String?>(null)

    internal val playerOrNull: ExoPlayer?
        get() = if (::player.isInitialized) player else null

    internal fun currentMediaItemOrNull(): MediaItem? =
        if (::player.isInitialized) player.currentMediaItem else null

    internal fun savedPositionMs(): Long =
        if (::player.isInitialized) player.currentPosition.coerceAtLeast(0L) else 0L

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
            .setSeekBackIncrementMs(10_000L)
            .setSeekForwardIncrementMs(10_000L)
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
                        pendingSeekOnPrepare?.let { target ->
                            pendingSeekOnPrepare = null
                            if (target > 0L) player.seekTo(target)
                        }
                    }
                    Player.STATE_ENDED -> {
                        isPlaying.value = false
                        positionMs.value = durationMs.value
                        fadeJob?.cancel()
                        player.volume = 1f
                        fadeTarget = 1f
                    }
                }
            }

            override fun onPlayerError(e: PlaybackException) {
                isPlaying.value = false
                isBuffering.value = false
                error.value = "Couldn't play this file. Try importing it again."
                fadeJob?.cancel()
                player.volume = 1f
                fadeTarget = 1f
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
        val info = RtsTrack(
            uri = uri,
            title = title,
            artist = prefs.getString(KEY_ARTIST, null),
            fileName = prefs.getString(KEY_FILE_NAME, null),
            artwork = readCachedArtwork(),
        )
        currentTrack.value = info
        runCatching {
            player.setMediaItem(mediaItemFor(info))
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
            withContextIo { cacheArtwork(info.artwork) }
            currentTrack.value = info
            positionMs.value = 0L
            durationMs.value = 0L
            pendingSeekOnPrepare = null
            prefs.edit()
                .putString(KEY_URI, uri.toString())
                .putString(KEY_TITLE, info.title)
                .putString(KEY_ARTIST, info.artist)
                .putString(KEY_FILE_NAME, info.fileName)
                .apply()
            try {
                fadeJob?.cancel()
                player.pause()
                player.volume = 1f
                fadeTarget = 1f
                player.setMediaItem(mediaItemFor(info))
                player.prepare()
                if (playWhenReady) playWithFade()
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
        if (player.playWhenReady) {
            pauseWithFade()
        } else {
            if (player.mediaItemCount == 0) return
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            playWithFade()
        }
    }

    /**
     * Starts/resumes playback with a gentle volume fade-in and makes sure the
     * foreground media service (and therefore the lock-screen session) is up.
     */
    fun playWithFade() {
        if (!::player.isInitialized) return
        if (player.mediaItemCount == 0) return
        ensurePlaybackService()
        if (player.playbackState == Player.STATE_ENDED) {
            fadeJob?.cancel()
            player.seekTo(0L)
            positionMs.value = 0L
            player.volume = 0f
            player.play()
            fadeVolumeTo(1f, FADE_IN_MS)
            return
        }
        // Already playing or fading in: nothing to re-trigger.
        if (player.playWhenReady && fadeTarget >= 0.999f) return
        fadeJob?.cancel()
        if (!player.playWhenReady) {
            player.volume = 0f
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
        // If a fade-out was in progress, start the fade-in from the current
        // volume so tapping play/pause quickly reverses direction smoothly.
        fadeVolumeTo(1f, FADE_IN_MS)
    }

    /** Fades the audio out, then pauses, leaving the player ready to resume. */
    fun pauseWithFade() {
        if (!::player.isInitialized) return
        if (!player.playWhenReady) return
        if (fadeTarget <= 0.001f) return
        if (player.volume <= 0.001f) {
            fadeJob?.cancel()
            player.pause()
            player.volume = 1f
            fadeTarget = 1f
            return
        }
        fadeVolumeTo(0f, FADE_OUT_MS) {
            player.pause()
            player.volume = 1f
            fadeTarget = 1f
        }
    }

    private fun fadeVolumeTo(target: Float, durationMs: Long, after: (() -> Unit)? = null) {
        val token = ++fadeToken
        fadeJob?.cancel()
        fadeTarget = target
        val startVolume = player.volume
        fadeJob = scope.launch {
            val startMs = SystemClock.elapsedRealtime()
            while (true) {
                if (token != fadeToken) return@launch
                val fraction = ((SystemClock.elapsedRealtime() - startMs).toFloat() / durationMs)
                    .coerceIn(0f, 1f)
                // Smoothstep easing: no click or sudden drop at either end.
                val eased = fraction * fraction * (3f - 2f * fraction)
                player.volume = (startVolume + (target - startVolume) * eased).coerceIn(0f, 1f)
                if (fraction >= 1f) break
                delay(16L)
            }
            if (token == fadeToken) after?.invoke()
        }
    }

    private fun ensurePlaybackService() {
        runCatching {
            appContext.startService(Intent(appContext, RtsPlaybackService::class.java))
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

    private fun mediaItemFor(info: RtsTrack): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(info.title)
            .setArtist(info.artist ?: "RTS AUDIO")
            .setAlbumTitle("RTS AUDIO")
            .setGenre("RTS: 3D")
        info.artwork?.let {
            metadata.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }
        return MediaItem.Builder()
            .setUri(info.uri)
            .setMediaMetadata(metadata.build())
            .build()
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
        var artwork: ByteArray? = null
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            artwork = retriever.embeddedPicture?.let { compressArtwork(it) }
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
        return RtsTrack(
            uri = uri,
            title = title,
            artist = artist,
            fileName = file,
            artwork = artwork,
        )
    }

    /** Downscales embedded cover art so the media session metadata stays small. */
    private fun compressArtwork(raw: ByteArray): ByteArray? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 640) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
            ?: return@runCatching null
        try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 84, out)
            out.toByteArray().takeIf { it.isNotEmpty() }
        } finally {
            bitmap.recycle()
        }
    }.getOrNull()

    private fun artworkFile(): File = File(appContext.cacheDir, "artwork/current.jpg")

    private fun cacheArtwork(bytes: ByteArray?) {
        val file = artworkFile()
        runCatching {
            if (bytes == null) {
                file.delete()
            } else {
                file.parentFile?.mkdirs()
                file.writeBytes(bytes)
            }
        }
    }

    private fun readCachedArtwork(): ByteArray? = runCatching {
        val file = artworkFile()
        if (file.exists() && file.length() > 0L) file.readBytes() else null
    }.getOrNull()

    private const val FADE_IN_MS = 360L
    private const val FADE_OUT_MS = 260L
    private const val KEY_URI = "uri"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_FILE_NAME = "file_name"
}
