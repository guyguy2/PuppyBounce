package com.happypuppy.puppybounce.data

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Preferences
import com.happypuppy.puppybounce.sim.BounceProgress
import com.happypuppy.puppybounce.sim.BounceSaveCodec
import com.happypuppy.puppybounce.sim.BounceSettings
import com.happypuppy.puppybounce.sim.KeyValueStore

private class GdxPreferencesStore(private val prefs: Preferences) : KeyValueStore {
    override fun getInt(key: String, defaultValue: Int): Int = prefs.getInteger(key, defaultValue)
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = prefs.getBoolean(key, defaultValue)
    override fun putInt(key: String, value: Int) {
        prefs.putInteger(key, value)
    }
    override fun putBoolean(key: String, value: Boolean) {
        prefs.putBoolean(key, value)
    }
    override fun flush() {
        prefs.flush()
    }
}

/**
 * Local offline-only Preferences wrapper backed by pure-Kotlin BounceSaveCodec.
 */
class GameRepository {
    private val prefs: Preferences = Gdx.app.getPreferences(PREFS_NAME)
    private val store: KeyValueStore = GdxPreferencesStore(prefs)

    fun loadProgress(): BounceProgress = BounceSaveCodec.read(store)

    fun saveProgress(progress: BounceProgress): BounceProgress {
        BounceSaveCodec.write(store, progress)
        return progress
    }

    fun saveSettings(current: BounceProgress, newSettings: BounceSettings): BounceProgress {
        val updated = current.copy(settings = newSettings)
        BounceSaveCodec.write(store, updated)
        return updated
    }

    fun resetProgress(current: BounceProgress): BounceProgress {
        val reset = BounceSaveCodec.resetProgressPreservingSettings(current)
        BounceSaveCodec.write(store, reset)
        return reset
    }

    companion object {
        const val PREFS_NAME = "puppy_bounce_prefs"
    }
}
