package com.happypuppy.puppybounce.sim

/**
 * Minimal key-value abstraction so save persistence can be unit-tested on the JVM
 * without Android SharedPreferences or libGDX Preferences.
 * Pure Kotlin (zero android.* or com.badlogic.gdx.* imports).
 */
interface KeyValueStore {
    fun getInt(key: String, defaultValue: Int): Int
    fun getBoolean(key: String, defaultValue: Boolean): Boolean
    fun putInt(key: String, value: Int)
    fun putBoolean(key: String, value: Boolean)
    fun flush()
}

/**
 * Corruption-safe local serialization for scores, unlocked stages, and user settings.
 */
object BounceSaveCodec {
    const val KEY_ARCADE_HIGH_SCORE = "arcade_high_score"
    const val KEY_CLASSIC_HIGH_SCORE = "classic_high_score"
    const val KEY_ENDLESS_HIGH_SCORE = "endless_high_score"
    const val KEY_HIGHEST_STAGE = "highest_unlocked_stage"
    const val KEY_TOTAL_RESCUED = "total_puppies_rescued"

    const val KEY_MUSIC_ENABLED = "music_enabled"
    const val KEY_SFX_ENABLED = "sfx_enabled"
    const val KEY_HAPTICS_ENABLED = "haptics_enabled"
    const val KEY_CONTROL_PRESET = "control_preset"
    const val KEY_REDUCED_MOTION = "reduced_motion"

    const val MAX_PLAUSIBLE_SCORE = 9_999_999

    fun read(store: KeyValueStore): BounceProgress {
        return try {
            val arcadeHigh = store.getInt(KEY_ARCADE_HIGH_SCORE, 0).coerceIn(0, MAX_PLAUSIBLE_SCORE)
            val classicHigh = store.getInt(KEY_CLASSIC_HIGH_SCORE, 0).coerceIn(0, MAX_PLAUSIBLE_SCORE)
            val endlessHigh = store.getInt(KEY_ENDLESS_HIGH_SCORE, 0).coerceIn(0, MAX_PLAUSIBLE_SCORE)
            val unlocked = store.getInt(KEY_HIGHEST_STAGE, 1)
                .coerceIn(1, StageCatalog.TOTAL_ARCADE_STAGES)
            val totalRescued = store.getInt(KEY_TOTAL_RESCUED, 0).coerceAtLeast(0)

            val presetOrd = store.getInt(KEY_CONTROL_PRESET, ControlPreset.THREE_LANE_TAP.ordinal)
            val preset = ControlPreset.entries.getOrElse(presetOrd) { ControlPreset.THREE_LANE_TAP }

            val settings = BounceSettings(
                musicEnabled = store.getBoolean(KEY_MUSIC_ENABLED, true),
                sfxEnabled = store.getBoolean(KEY_SFX_ENABLED, true),
                hapticsEnabled = store.getBoolean(KEY_HAPTICS_ENABLED, true),
                controlPreset = preset,
                reducedMotion = store.getBoolean(KEY_REDUCED_MOTION, false),
            )

            BounceProgress(
                arcadeHighScore = arcadeHigh,
                classicHighScore = classicHigh,
                endlessHighScore = endlessHigh,
                highestUnlockedStage = unlocked,
                totalPuppiesRescued = totalRescued,
                settings = settings,
            )
        } catch (_: Exception) {
            BounceProgress()
        }
    }

    fun write(store: KeyValueStore, progress: BounceProgress) {
        store.putInt(KEY_ARCADE_HIGH_SCORE, progress.arcadeHighScore.coerceIn(0, MAX_PLAUSIBLE_SCORE))
        store.putInt(KEY_CLASSIC_HIGH_SCORE, progress.classicHighScore.coerceIn(0, MAX_PLAUSIBLE_SCORE))
        store.putInt(KEY_ENDLESS_HIGH_SCORE, progress.endlessHighScore.coerceIn(0, MAX_PLAUSIBLE_SCORE))
        store.putInt(
            KEY_HIGHEST_STAGE,
            progress.highestUnlockedStage.coerceIn(1, StageCatalog.TOTAL_ARCADE_STAGES),
        )
        store.putInt(KEY_TOTAL_RESCUED, progress.totalPuppiesRescued.coerceAtLeast(0))

        store.putBoolean(KEY_MUSIC_ENABLED, progress.settings.musicEnabled)
        store.putBoolean(KEY_SFX_ENABLED, progress.settings.sfxEnabled)
        store.putBoolean(KEY_HAPTICS_ENABLED, progress.settings.hapticsEnabled)
        store.putInt(KEY_CONTROL_PRESET, progress.settings.controlPreset.ordinal)
        store.putBoolean(KEY_REDUCED_MOTION, progress.settings.reducedMotion)
        store.flush()
    }

    fun resetProgressPreservingSettings(progress: BounceProgress): BounceProgress {
        return BounceProgress(
            arcadeHighScore = 0,
            classicHighScore = 0,
            endlessHighScore = 0,
            highestUnlockedStage = 1,
            totalPuppiesRescued = 0,
            settings = progress.settings,
        )
    }
}
