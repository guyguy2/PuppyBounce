package com.happypuppy.puppybounce.sim

import com.happypuppy.puppybounce.ui.StartupSplashController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SaveCodecTest {

    private class InMemoryStore : KeyValueStore {
        val ints = mutableMapOf<String, Int>()
        val bools = mutableMapOf<String, Boolean>()
        var throwOnRead = false
        var flushed = false

        override fun getInt(key: String, defaultValue: Int): Int {
            if (throwOnRead) error("Corrupt read")
            return ints[key] ?: defaultValue
        }

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean {
            if (throwOnRead) error("Corrupt read")
            return bools[key] ?: defaultValue
        }

        override fun putInt(key: String, value: Int) {
            ints[key] = value
        }

        override fun putBoolean(key: String, value: Boolean) {
            bools[key] = value
        }

        override fun flush() {
            flushed = true
        }
    }

    @Test
    fun `save codec round-trips all high scores, stage progress, and settings`() {
        val store = InMemoryStore()
        val input = BounceProgress(
            arcadeHighScore = 18_450,
            classicHighScore = 9_210,
            endlessHighScore = 24_700,
            highestUnlockedStage = 11,
            totalPuppiesRescued = 342,
            settings = BounceSettings(
                musicEnabled = false,
                sfxEnabled = true,
                hapticsEnabled = false,
                controlPreset = ControlPreset.DIRECT_DRAG,
                reducedMotion = true,
            ),
        )
        BounceSaveCodec.write(store, input)
        assertTrue(store.flushed)
        val loaded = BounceSaveCodec.read(store)
        assertEquals(input, loaded)
    }

    @Test
    fun `save codec clamps corrupt negative and out-of-range values safely`() {
        val store = InMemoryStore().apply {
            ints[BounceSaveCodec.KEY_ARCADE_HIGH_SCORE] = -400
            ints[BounceSaveCodec.KEY_CLASSIC_HIGH_SCORE] = Int.MAX_VALUE
            ints[BounceSaveCodec.KEY_ENDLESS_HIGH_SCORE] = -1
            ints[BounceSaveCodec.KEY_HIGHEST_STAGE] = 99
            ints[BounceSaveCodec.KEY_TOTAL_RESCUED] = -50
            ints[BounceSaveCodec.KEY_CONTROL_PRESET] = 77
        }
        val loaded = BounceSaveCodec.read(store)
        assertEquals(0, loaded.arcadeHighScore)
        assertEquals(BounceSaveCodec.MAX_PLAUSIBLE_SCORE, loaded.classicHighScore)
        assertEquals(0, loaded.endlessHighScore)
        assertEquals(StageCatalog.TOTAL_ARCADE_STAGES, loaded.highestUnlockedStage)
        assertEquals(0, loaded.totalPuppiesRescued)
        assertEquals(ControlPreset.THREE_LANE_TAP, loaded.settings.controlPreset)
    }

    @Test
    fun `save codec falls back to clean defaults if preference read throws`() {
        val store = InMemoryStore().apply { throwOnRead = true }
        val loaded = BounceSaveCodec.read(store)
        assertEquals(BounceProgress(), loaded)
    }

    @Test
    fun `resetProgressPreservingSettings zeroes scores and unlocks while keeping toggles`() {
        val settings = BounceSettings(
            musicEnabled = false,
            sfxEnabled = false,
            hapticsEnabled = false,
            controlPreset = ControlPreset.LEFT_RIGHT_BUTTONS,
            reducedMotion = true,
        )
        val input = BounceProgress(
            arcadeHighScore = 5000,
            classicHighScore = 3000,
            endlessHighScore = 7000,
            highestUnlockedStage = 12,
            totalPuppiesRescued = 99,
            settings = settings,
        )
        val reset = BounceSaveCodec.resetProgressPreservingSettings(input)
        assertEquals(0, reset.arcadeHighScore)
        assertEquals(0, reset.classicHighScore)
        assertEquals(0, reset.endlessHighScore)
        assertEquals(1, reset.highestUnlockedStage)
        assertEquals(0, reset.totalPuppiesRescued)
        assertEquals(settings, reset.settings)
    }

    @Test
    fun `startup splash controller clamps cold-start dt, supports tap-to-skip, and honors reduced motion`() {
        val splash = StartupSplashController()
        assertTrue(splash.isActive)

        splash.step(4.0f, reducedMotion = false)
        assertTrue(splash.isActive)
        assertTrue(splash.progress < 0.1f)

        assertTrue(splash.skip())
        assertFalse(splash.isActive)
        assertFalse(splash.skip())

        val rmSplash = StartupSplashController()
        rmSplash.step(0.1f, reducedMotion = true)
        assertEquals(1f, rmSplash.contentAlpha, 0.001f)
        assertEquals(1f, rmSplash.contentScale, 0.001f)
    }

    @Test
    fun `startup splash controller performs two-stage ghost-free fade out`() {
        val splash = StartupSplashController()
        repeat(26) { splash.step(0.05f, reducedMotion = false) }
        assertTrue(splash.isActive)
        assertTrue(splash.isRevealingUnderlying)
        assertEquals(0f, splash.contentAlpha, 0.001f)
        assertTrue(splash.backdropAlpha > 0f)
    }
}
