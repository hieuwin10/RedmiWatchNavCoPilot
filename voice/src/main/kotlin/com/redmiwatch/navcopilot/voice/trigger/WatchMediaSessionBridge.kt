package com.redmiwatch.navcopilot.voice.trigger

import android.content.Context
import android.content.Intent
import android.os.Build
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.view.KeyEvent
import com.redmiwatch.navcopilot.core.contract.WatchConnectionGatekeeper
import com.redmiwatch.navcopilot.core.contract.WristTriggerSource
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.MediaAction
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Pure-JVM Single-Tap vs Double-Tap (600ms) multiplexer for the Redmi Watch 5 Lite Music Screen.
 * - Double-tap NEXT (<= 600ms): Always opens Wrist Gemini SCO even while music is playing.
 * - Single-tap NEXT: Skips track if music is playing; otherwise opens Wrist Gemini SCO.
 * - PREVIOUS: Goes to previous track if music is playing; otherwise refreshes watch nav card (NO traffic TTS).
 */
class WristMediaButtonMultiplexer(
    private val scope: CoroutineScope,
    private val doubleTapWindowMs: Long = DOUBLE_TAP_WINDOW_MS,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val isExternalMusicPlaying: () -> Boolean,
    private val onCommand: (OrchestratorCommand) -> Unit,
    private val onTriggerGemini: (WristTriggerSource) -> Unit,
    private val onRepeatNavCard: () -> Unit
) {
    companion object {
        const val DOUBLE_TAP_WINDOW_MS = 600L
    }

    private var pendingSingleNextJob: Job? = null
    private var lastNextTapMs: Long = 0L

    fun onNextTapped() {
        val now = nowProvider()
        if (lastNextTapMs > 0L && (now - lastNextTapMs) <= doubleTapWindowMs) {
            pendingSingleNextJob?.cancel()
            pendingSingleNextJob = null
            lastNextTapMs = 0L
            onCommand(OrchestratorCommand.TriggerWristGemini("WATCH_MEDIA_DOUBLE_NEXT"))
            onTriggerGemini(WristTriggerSource.WATCH_MEDIA_NEXT)
            return
        }

        lastNextTapMs = now
        val musicPlaying = isExternalMusicPlaying()
        pendingSingleNextJob?.cancel()
        pendingSingleNextJob = scope.launch {
            delay(doubleTapWindowMs)
            lastNextTapMs = 0L
            if (musicPlaying) {
                onCommand(OrchestratorCommand.MediaTransport(MediaAction.NEXT))
            } else {
                onCommand(OrchestratorCommand.TriggerWristGemini("WATCH_MEDIA_SINGLE_NEXT"))
                onTriggerGemini(WristTriggerSource.WATCH_MEDIA_NEXT)
            }
        }
    }

    fun onPreviousTapped() {
        if (isExternalMusicPlaying()) {
            onCommand(OrchestratorCommand.MediaTransport(MediaAction.PREVIOUS))
        } else {
            // Visual watch card refresh only — zero traffic/navigation TTS.
            onRepeatNavCard()
        }
    }

    fun onPlayPauseTapped(hasExternalMedia: Boolean) {
        if (hasExternalMedia) {
            onCommand(OrchestratorCommand.MediaTransport(MediaAction.PLAY_PAUSE))
        }
    }

    fun cancelPending() {
        pendingSingleNextJob?.cancel()
        pendingSingleNextJob = null
        lastNextTapMs = 0L
    }
}

/** Pure-JVM metadata formatter with alternating AVRCP zero-width nonce to force Mi Fitness refresh. */
object WatchMusicHudFormatter {
    private const val ZWSP = "\u200B"
    private const val ZWNJ = "\u200C"

    fun formatMetadata(
        snapshot: TacticalNavSnapshot?,
        media: ExternalMediaState?,
        syncNonce: Int
    ): Triple<String, String, String> {
        val nonceChar = if (syncNonce % 2 == 0) ZWSP else ZWNJ
        if (snapshot == null) {
            val title = if (media?.isPlaying == true) {
                "🎵 ${media.title.take(24)}$nonceChar"
            } else {
                "🧭 Sẵn sàng dẫn đường$nonceChar"
            }
            val artist = if (media?.isPlaying == true) {
                "${media.artist.take(18)} • ⏭️⏭️ Gemini"
            } else {
                "Nhấn ⏭️ trên đồng hồ để hỏi Gemini"
            }
            return Triple(title, artist, "⏭️⏭️ Hỏi Gemini • ⏮️ Làm mới thẻ")
        }

        val titleLine = snapshot.wazeHazard?.let { hz ->
            "🚨 ${hz.titleVi} ${hz.distanceMeters}m$nonceChar"
        } ?: run {
            val arrow = when (snapshot.maneuver) {
                ManeuverType.TURN_LEFT, ManeuverType.SHARP_LEFT, ManeuverType.SLIGHT_LEFT -> "↰"
                ManeuverType.TURN_RIGHT, ManeuverType.SHARP_RIGHT, ManeuverType.SLIGHT_RIGHT -> "↱"
                ManeuverType.FORK_RIGHT, ManeuverType.RAMP_RIGHT, ManeuverType.MERGE_RIGHT -> "↗️"
                ManeuverType.FORK_LEFT, ManeuverType.RAMP_LEFT, ManeuverType.MERGE_LEFT -> "↖️"
                ManeuverType.U_TURN_LEFT, ManeuverType.U_TURN_RIGHT -> "↩️"
                ManeuverType.ROUNDABOUT_EXIT_1, ManeuverType.ROUNDABOUT_EXIT_2,
                ManeuverType.ROUNDABOUT_EXIT_3, ManeuverType.ROUNDABOUT_EXIT_4,
                ManeuverType.ROUNDABOUT_EXIT_5, ManeuverType.ROUNDABOUT_GENERIC -> "🔄"
                ManeuverType.DESTINATION_ARRIVED -> "🏁"
                ManeuverType.REROUTING -> "🔄"
                ManeuverType.STRAIGHT, ManeuverType.UNKNOWN -> "⬆️"
            }
            val dist = if (snapshot.distanceToTurnMeters >= 1000) {
                String.format(Locale.US, "%.1fkm", snapshot.distanceToTurnMeters / 1000f)
            } else {
                "${snapshot.distanceToTurnMeters}m"
            }
            "$arrow $dist ${snapshot.primaryStreetName.take(18)}$nonceChar"
        }

        val artistLine = if (media?.isPlaying == true) {
            "🎵 ${media.title.take(18)} • ${snapshot.currentSpeedKmh}km/h"
        } else {
            "${snapshot.currentSpeedKmh} km/h • ${snapshot.remainingMinutesLabel} (${snapshot.etaText})"
        }
        return Triple(titleLine, artistLine, "⏭️⏭️ Hỏi Gemini • ⏮️ Làm mới thẻ")
    }
}

/**
 * Upgrades the Redmi Watch 5 Lite Music Screen into a Wrist Steering-Wheel Multiplexer
 * backed by MediaSessionCompat + SilentAudioAnchor.
 */
class WatchMediaSessionBridge(
    private val context: Context,
    scope: CoroutineScope,
    private val gatekeeper: WatchConnectionGatekeeper,
    private val onCommand: (OrchestratorCommand) -> Unit,
    private val onTriggerGemini: (WristTriggerSource) -> Unit,
    private val onRepeatNavCard: () -> Unit
) {
    private val silentAnchor = SilentAudioAnchor()
    private var mediaSession: MediaSessionCompat? = null
    private var syncNonce: Int = 0

    @Volatile
    var externalMediaState: ExternalMediaState? = null

    private val multiplexer = WristMediaButtonMultiplexer(
        scope = scope,
        isExternalMusicPlaying = { externalMediaState?.isPlaying == true },
        onCommand = onCommand,
        onTriggerGemini = onTriggerGemini,
        onRepeatNavCard = onRepeatNavCard
    )

    private val availableActions =
        PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS

    fun activateBridge() {
        if (!gatekeeper.isWatchConnectedFast && !gatekeeper.isLabBypassEnabled.value) return
        if (mediaSession?.isActive == true) return

        silentAnchor.start()
        val session = MediaSessionCompat(context.applicationContext, "RedmiWatchNavHudSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onSkipToNext() {
                    multiplexer.onNextTapped()
                }

                override fun onSkipToPrevious() {
                    multiplexer.onPreviousTapped()
                }

                override fun onPlay() {
                    multiplexer.onPlayPauseTapped(externalMediaState != null)
                    pulsePlaybackState()
                }

                override fun onPause() {
                    multiplexer.onPlayPauseTapped(externalMediaState != null)
                    // Keep STATE_PLAYING so Mi Fitness does not hide wrist buttons.
                    pulsePlaybackState()
                }

                override fun onMediaButtonEvent(mediaButtonEvent: Intent?): Boolean {
                    val keyEvent: KeyEvent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        mediaButtonEvent?.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        mediaButtonEvent?.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
                    }
                    if (keyEvent?.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.keyCode) {
                            KeyEvent.KEYCODE_MEDIA_NEXT -> {
                                multiplexer.onNextTapped()
                                return true
                            }
                            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                                multiplexer.onPreviousTapped()
                                return true
                            }
                        }
                    }
                    return super.onMediaButtonEvent(mediaButtonEvent)
                }
            })
            isActive = true
        }
        mediaSession = session
        pulsePlaybackState()
        updateWatchMusicHud(null)
    }

    fun updateExternalMediaState(media: ExternalMediaState?, latestNav: TacticalNavSnapshot?) {
        externalMediaState = media
        updateWatchMusicHud(latestNav)
    }

    fun updateWatchMusicHud(snapshot: TacticalNavSnapshot?) {
        val session = mediaSession ?: return
        if (!session.isActive) return
        val (title, artist, album) = WatchMusicHudFormatter.formatMetadata(snapshot, externalMediaState, ++syncNonce)
        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, album)
                .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, 3_600_000L)
                .build()
        )
        pulsePlaybackState()
    }

    fun showGeminiStateOnMusicHud(statusTitle: String, subText: String) {
        val session = mediaSession ?: return
        if (!session.isActive) return
        syncNonce++
        val nonce = if (syncNonce % 2 == 0) "\u200B" else "\u200C"
        session.setMetadata(
            MediaMetadataCompat.Builder()
                .putString(MediaMetadataCompat.METADATA_KEY_TITLE, "$statusTitle$nonce")
                .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, subText)
                .build()
        )
        pulsePlaybackState()
    }

    /** Lab helper simulating double-tap NEXT (<= 600ms) from the watch music screen. */
    fun simulateDoubleTapNext() {
        multiplexer.onNextTapped()
        multiplexer.onNextTapped()
    }

    /** Lab helper simulating PREVIOUS tap from the watch music screen. */
    fun simulatePreviousTap() {
        multiplexer.onPreviousTapped()
    }

    fun deactivateBridge() {
        multiplexer.cancelPending()
        silentAnchor.stop()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
    }

    private fun pulsePlaybackState() {
        val position = (syncNonce % 2).toLong()
        val pbState = PlaybackStateCompat.Builder()
            .setActions(availableActions)
            .setState(PlaybackStateCompat.STATE_PLAYING, position, 1.0f)
            .build()
        mediaSession?.setPlaybackState(pbState)
    }
}
