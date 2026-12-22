package com.rtsaudio.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Bundle
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/**
 * Foreground media playback service.
 *
 * It wraps [RtsPlayer]'s ExoPlayer in a Media3 [MediaSession], which is what
 * makes RTS AUDIO behave like a normal music player to Android: the current
 * title/artist/cover art appear on the lock screen and in Control Centre, the
 * notification shade gets working play/pause and seek controls, headset and
 * Bluetooth buttons control playback, and audio keeps playing while the app is
 * in the background or swiped away from recents.
 */
class RtsPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(PLAYBACK_CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build()
            .apply { setSmallIcon(R.drawable.ic_rts_notification) }
        setMediaNotificationProvider(notificationProvider)

        RtsPlayer.init(this)
        val player = RtsPlayer.playerOrNull ?: return

        // Route lock-screen / notification / Bluetooth play & pause through the
        // same audible fade used by the in-app buttons.
        val sessionPlayer = object : ForwardingPlayer(player) {
            override fun play() = RtsPlayer.playWithFade()

            override fun pause() = RtsPlayer.pauseWithFade()

            override fun setPlayWhenReady(playWhenReady: Boolean) {
                if (playWhenReady) RtsPlayer.playWithFade() else RtsPlayer.pauseWithFade()
            }
        }

        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(CMD_REWIND, Bundle.EMPTY))
                    .add(SessionCommand(CMD_FORWARD, Bundle.EMPTY))
                    .build()
                val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                    .buildUpon()
                    .add(Player.COMMAND_SEEK_BACK)
                    .add(Player.COMMAND_SEEK_FORWARD)
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(playerCommands)
                    .build()
            }

            /**
             * Called when Android asks a freshly restarted service to resume
             * playback from a media button / Bluetooth key / Control Centre tap.
             */
            override fun onPlaybackResumption(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val item = RtsPlayer.currentMediaItemOrNull()
                    ?: return Futures.immediateFailedFuture(
                        IllegalStateException("No track has been imported yet"),
                    )
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(
                        listOf(item),
                        0,
                        RtsPlayer.savedPositionMs(),
                    ),
                )
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle,
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_REWIND -> RtsPlayer.skipBy(-10_000L)
                    CMD_FORWARD -> RtsPlayer.skipBy(10_000L)
                    else -> return super.onCustomCommand(session, controller, customCommand, args)
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, sessionPlayer)
            .setId("rts_audio")
            .setSessionActivity(sessionActivity)
            .setCallback(callback)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? =
        mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = RtsPlayer.playerOrNull
        // Keep playing (and keep the media notification/session) when the user
        // swipes the app away from recents. If paused, let the service go.
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }

    companion object {
        const val CMD_REWIND = "com.rtsaudio.app.action.REWIND"
        const val CMD_FORWARD = "com.rtsaudio.app.action.FORWARD"
        private const val PLAYBACK_CHANNEL_ID = "rts_audio_playback"
    }
}
