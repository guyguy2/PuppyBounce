package com.happypuppy.puppybounce.audio

import com.happypuppy.puppybounce.sim.BounceSettings
import com.happypuppy.puppybounce.sim.GamePhase
import org.junit.Assert.assertEquals
import org.junit.Test

class BounceAudioControllerTest {

    private class FakeAudioBackend : BounceAudioBackend {
        val playMusicCalls = mutableListOf<Triple<String, Boolean, Float>>()
        var pauseCalls = 0
        var stopCalls = 0
        var currentTimeMs = 1_000L

        override fun loadSound(path: String): Boolean = true
        override fun playSound(name: String, volume: Float, pitch: Float, pan: Float) = Unit
        override fun stopAllSounds() = Unit

        override fun playMusicTrack(name: String, looping: Boolean, volume: Float) {
            playMusicCalls.add(Triple(name, looping, volume))
        }

        override fun pauseMusic() {
            pauseCalls++
        }

        override fun stopMusic() {
            stopCalls++
        }

        override fun vibrate(ms: Int) = Unit
        override fun nowMs(): Long = currentTimeMs
        override fun dispose() = Unit
    }

    @Test
    fun `stage_clear_fanfare starts only once across consecutive STAGE_CLEAR frames`() {
        val backend = FakeAudioBackend()
        val controller = BounceAudioController(backend)
        val settings = BounceSettings(musicEnabled = true)

        repeat(120) {
            controller.syncMusic(
                phase = GamePhase.STAGE_CLEAR,
                settings = settings,
                splashActive = false,
                hasBalloon = false,
                chapter = 1,
            )
        }

        val fanfareCalls = backend.playMusicCalls.filter { it.first == "stage_clear_fanfare" }
        assertEquals(
            "One-shot stage_clear_fanfare must trigger once per STAGE_CLEAR, not loop every frame",
            1,
            fanfareCalls.size,
        )
        assertEquals(false, fanfareCalls.first().second)
    }

    @Test
    fun `stage_clear_fanfare plays again on a subsequent wave clear after playing`() {
        val backend = FakeAudioBackend()
        val controller = BounceAudioController(backend)
        val settings = BounceSettings(musicEnabled = true)

        controller.syncMusic(GamePhase.STAGE_CLEAR, settings, splashActive = false, hasBalloon = false, chapter = 1)
        controller.syncMusic(GamePhase.STAGE_CLEAR, settings, splashActive = false, hasBalloon = false, chapter = 1)
        controller.syncMusic(GamePhase.PLAYING, settings, splashActive = false, hasBalloon = false, chapter = 1)
        controller.syncMusic(GamePhase.STAGE_CLEAR, settings, splashActive = false, hasBalloon = false, chapter = 1)
        controller.syncMusic(GamePhase.STAGE_CLEAR, settings, splashActive = false, hasBalloon = false, chapter = 1)

        val fanfareCalls = backend.playMusicCalls.count { it.first == "stage_clear_fanfare" }
        assertEquals(2, fanfareCalls)
    }

    @Test
    fun `looping gameplay music resumes after PAUSED`() {
        val backend = FakeAudioBackend()
        val controller = BounceAudioController(backend)
        val settings = BounceSettings(musicEnabled = true)

        controller.syncMusic(GamePhase.PLAYING, settings, splashActive = false, hasBalloon = false, chapter = 1)
        controller.syncMusic(GamePhase.PAUSED, settings, splashActive = false, hasBalloon = false, chapter = 1)
        controller.syncMusic(GamePhase.PLAYING, settings, splashActive = false, hasBalloon = false, chapter = 1)

        val playCalls = backend.playMusicCalls.count { it.first == "tarantella_bounce" }
        assertEquals(2, playCalls)
    }
}
