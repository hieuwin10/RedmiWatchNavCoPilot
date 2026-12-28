package com.redmiwatch.navcopilot.voice

import com.redmiwatch.navcopilot.core.contract.WristTriggerSource
import com.redmiwatch.navcopilot.core.model.DispatchPriority
import com.redmiwatch.navcopilot.core.model.ExternalMediaState
import com.redmiwatch.navcopilot.core.model.ManeuverType
import com.redmiwatch.navcopilot.core.model.MediaAction
import com.redmiwatch.navcopilot.core.model.OrchestratorCommand
import com.redmiwatch.navcopilot.core.model.TacticalNavSnapshot
import com.redmiwatch.navcopilot.core.model.WatchCardScenario
import com.redmiwatch.navcopilot.voice.trigger.WatchMusicHudFormatter
import com.redmiwatch.navcopilot.voice.trigger.WristMediaButtonMultiplexer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WatchMediaSessionBridgeTest {

    @Test
    fun doubleTapNextWithin600msOpensGeminiEvenWhileMusicIsPlaying() = runTest {
        var now = 1_000L
        val cmds = mutableListOf<OrchestratorCommand>()
        val triggers = mutableListOf<WristTriggerSource>()
        var repeatCount = 0

        val mux = WristMediaButtonMultiplexer(
            scope = backgroundScope,
            nowProvider = { now },
            isExternalMusicPlaying = { true },
            onCommand = { cmds.add(it) },
            onTriggerGemini = { triggers.add(it) },
            onRepeatNavCard = { repeatCount++ }
        )

        mux.onNextTapped()
        now += 350L
        mux.onNextTapped()
        advanceTimeBy(700L)
        runCurrent()

        assertEquals(1, triggers.size)
        assertEquals(WristTriggerSource.WATCH_MEDIA_NEXT, triggers.single())
        assertTrue(cmds.any { it is OrchestratorCommand.TriggerWristGemini && it.source == "WATCH_MEDIA_DOUBLE_NEXT" })
        assertTrue(cmds.none { it is OrchestratorCommand.MediaTransport })
        assertEquals(0, repeatCount)
    }

    @Test
    fun singleTapNextSkipsTrackWhenPlayingAndPrevRefreshesCardWhenIdle() = runTest {
        var now = 1_000L
        var playing = true
        val cmds = mutableListOf<OrchestratorCommand>()
        val triggers = mutableListOf<WristTriggerSource>()
        var repeatCount = 0

        val mux = WristMediaButtonMultiplexer(
            scope = backgroundScope,
            nowProvider = { now },
            isExternalMusicPlaying = { playing },
            onCommand = { cmds.add(it) },
            onTriggerGemini = { triggers.add(it) },
            onRepeatNavCard = { repeatCount++ }
        )

        // Single-tap NEXT while music plays -> MediaAction.NEXT
        mux.onNextTapped()
        advanceTimeBy(650L)
        runCurrent()
        assertEquals(OrchestratorCommand.MediaTransport(MediaAction.NEXT), cmds.single())
        assertTrue(triggers.isEmpty())

        // PREVIOUS while music plays -> MediaAction.PREVIOUS
        mux.onPreviousTapped()
        assertEquals(OrchestratorCommand.MediaTransport(MediaAction.PREVIOUS), cmds.last())
        assertEquals(0, repeatCount)

        // PREVIOUS when music stopped -> visual card refresh (no TTS)
        playing = false
        mux.onPreviousTapped()
        assertEquals(1, repeatCount)
    }

    @Test
    fun formatterBlendsNavAndSpotifyAndAlternatesAvrcpNonce() {
        val snap = TacticalNavSnapshot(
            timestampMs = 1L,
            scenario = WatchCardScenario.STANDARD_MANEUVER,
            priority = DispatchPriority.MILESTONE_NORMAL,
            maneuver = ManeuverType.TURN_RIGHT,
            distanceToTurnMeters = 487,
            primaryStreetName = "Võ Văn Kiệt",
            currentSpeedKmh = 29,
            etaText = "16:22",
            remainingMinutesLabel = "32 ph"
        )
        val media = ExternalMediaState("com.spotify.music", "Spotify", "Nơi Này Có Anh", "Sơn Tùng", true)

        val (t1, a1, _) = WatchMusicHudFormatter.formatMetadata(snap, media, 0)
        val (t2, _, _) = WatchMusicHudFormatter.formatMetadata(snap, media, 1)

        assertTrue(t1.contains("487m"))
        assertTrue(a1.contains("Nơi Này Có Anh"))
        assertTrue(a1.contains("29km/h"))
        assertTrue(t1.last() != t2.last())
    }

    @Test
    fun hazardPreservesTurnInfoOnMusicHud() {
        val snap = TacticalNavSnapshot(
            timestampMs = 1L,
            scenario = WatchCardScenario.WAZE_HAZARD_PREEMPT,
            priority = DispatchPriority.PREEMPT_IMMEDIATE,
            maneuver = ManeuverType.TURN_RIGHT,
            distanceToTurnMeters = 487,
            primaryStreetName = "Võ Văn Kiệt",
            currentSpeedKmh = 42,
            speedLimitKmh = 50,
            etaText = "16:22",
            remainingMinutesLabel = "32 ph",
            wazeHazard = com.redmiwatch.navcopilot.core.model.WazeHazardBanner(
                com.redmiwatch.navcopilot.core.model.HazardType.SPEED_CAMERA,
                "CAM 50",
                300,
                50
            )
        )
        val (title, artist, _) = WatchMusicHudFormatter.formatMetadata(snap, null, 0)
        assertTrue(title.contains("CAM 50"))
        assertTrue("Expected turn distance preserved in Music HUD title: $title", title.contains("487m"))
        assertTrue("Expected speed limit shown when idle: $artist", artist.contains("42/50"))
    }
}
