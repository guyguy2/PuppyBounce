package com.happypuppy.puppybounce.audio

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.TimeUtils
import com.happypuppy.puppybounce.sim.BounceEvent
import com.happypuppy.puppybounce.sim.BounceSettings
import com.happypuppy.puppybounce.sim.GamePhase

interface BounceAudioBackend {
    fun loadSound(path: String): Boolean
    fun playSound(name: String, volume: Float, pitch: Float, pan: Float)
    fun stopAllSounds()
    fun playMusicTrack(name: String, looping: Boolean, volume: Float)
    fun pauseMusic()
    fun stopMusic()
    fun vibrate(ms: Int)
    fun nowMs(): Long
    fun dispose()
}

private class GdxBounceAudioBackend : BounceAudioBackend {
    private val sounds = HashMap<String, Sound>(24)
    private val musicTracks = HashMap<String, Music>(8)
    private var currentTrackName: String? = null
    private var currentTrackStarted: Boolean = false
    private var currentTrackPaused: Boolean = false

    override fun loadSound(path: String): Boolean {
        val file = Gdx.files.internal(path)
        if (!file.exists()) return false
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        sounds[name] = Gdx.audio.newSound(file)
        return true
    }

    override fun playSound(name: String, volume: Float, pitch: Float, pan: Float) {
        val s = sounds[name] ?: return
        s.play(volume, pitch.coerceIn(0.5f, 2.0f), pan.coerceIn(-1f, 1f))
    }

    override fun stopAllSounds() {
        for (s in sounds.values) {
            s.stop()
        }
    }

    override fun playMusicTrack(name: String, looping: Boolean, volume: Float) {
        val track = musicTracks.getOrPut(name) {
            val file = Gdx.files.internal("music/$name.wav")
            if (!file.exists()) return
            Gdx.audio.newMusic(file)
        }
        if (currentTrackName != name) {
            currentTrackName?.let { prev -> musicTracks[prev]?.stop() }
            currentTrackName = name
            currentTrackStarted = false
            currentTrackPaused = false
        }
        track.isLooping = looping
        track.volume = volume
        if (looping) {
            if (!track.isPlaying) {
                track.play()
                currentTrackStarted = true
                currentTrackPaused = false
            }
        } else if (!currentTrackStarted || currentTrackPaused) {
            track.play()
            currentTrackStarted = true
            currentTrackPaused = false
        }
    }

    override fun pauseMusic() {
        currentTrackName?.let { name ->
            val m = musicTracks[name]
            if (m != null && m.isPlaying) {
                m.pause()
                currentTrackPaused = true
            }
        }
    }

    override fun stopMusic() {
        for (m in musicTracks.values) {
            if (m.isPlaying) m.stop()
        }
        currentTrackName = null
        currentTrackStarted = false
        currentTrackPaused = false
    }

    override fun vibrate(ms: Int) {
        try {
            Gdx.input.vibrate(ms)
        } catch (_: Exception) {
            // Emulator or hardware without vibrator
        }
    }

    override fun nowMs(): Long = TimeUtils.millis()

    override fun dispose() {
        for (s in sounds.values) s.dispose()
        sounds.clear()
        for (m in musicTracks.values) m.dispose()
        musicTracks.clear()
        currentTrackName = null
        currentTrackStarted = false
        currentTrackPaused = false
    }
}

/**
 * Cooldown-throttled 16-bit WAV SFX controller, ascending bounce chord player,
 * multi-track music manager, and haptics controller.
 */
class BounceAudioController(
    private val backend: BounceAudioBackend = GdxBounceAudioBackend(),
) {
    private val lastPlayedMs = HashMap<String, Long>(24)
    private var activeMusicTrack: String? = null
    private var activeMusicLooping: Boolean = true
    private var musicPaused: Boolean = false

    init {
        val sfxNames = arrayOf(
            "boing_arc_1",
            "boing_arc_2",
            "boing_arc_3",
            "marshmallow_wide_boing",
            "pup_window_hop",
            "pup_happy_yip",
            "wagon_snuggle_chime",
            "mama_cheer_chord",
            "combo_up_sparkle",
            "stage_clear_bark",
            "flower_cushion_poof",
            "pup_giggle_squeak",
            "pup_scamper_paws",
            "cozy_yawn_zzz",
            "balloon_toss_whoosh",
            "balloon_volley_bonk",
            "confetti_pop_cheer",
            "squeaky_bone_pickup",
            "lane_snap_tick",
            "ui_tap_pop",
        )
        for (name in sfxNames) {
            backend.loadSound("sfx/$name.wav")
        }
    }

    fun syncMusic(
        phase: GamePhase,
        settings: BounceSettings,
        splashActive: Boolean,
        hasBalloon: Boolean,
        chapter: Int,
    ) {
        if (splashActive || !settings.musicEnabled || phase == GamePhase.INTRO || phase == GamePhase.PAUSED) {
            backend.pauseMusic()
            musicPaused = true
            return
        }
        val trackName: String
        val looping: Boolean
        val volume: Float
        when (phase) {
            GamePhase.READY, GamePhase.STAGE_SELECT -> {
                trackName = "title_meadow"
                looping = true
                volume = 0.55f
            }
            GamePhase.PLAYING -> {
                trackName = if (hasBalloon || chapter >= 4) "rally_rush" else "tarantella_bounce"
                looping = true
                volume = 0.55f
            }
            GamePhase.STAGE_CLEAR -> {
                trackName = "stage_clear_fanfare"
                looping = false
                volume = 0.65f
            }
            GamePhase.NAPTIME_OVER -> {
                trackName = "naptime_lullaby"
                looping = true
                volume = 0.55f
            }
            GamePhase.INTRO, GamePhase.PAUSED -> return
        }

        val trackChanged = activeMusicTrack != trackName
        if (trackChanged || (musicPaused && looping)) {
            activeMusicTrack = trackName
            activeMusicLooping = looping
            musicPaused = false
            backend.playMusicTrack(trackName, looping = looping, volume = volume)
        }
    }

    fun handleEvents(
        events: List<BounceEvent>,
        settings: BounceSettings,
        wideBoneActive: Boolean,
    ) {
        for (i in 0 until events.size) {
            when (val ev = events[i]) {
                is BounceEvent.PupLaunched -> playSfx("pup_window_hop", settings, 0.55f)
                is BounceEvent.PupBounced -> {
                    val sfxName = when {
                        wideBoneActive -> "marshmallow_wide_boing"
                        ev.bounceIndex <= 1 -> "boing_arc_1"
                        ev.bounceIndex == 2 -> "boing_arc_2"
                        else -> "boing_arc_3"
                    }
                    val pan = (ev.column - 1) * 0.45f
                    playSfx(sfxName, settings, 0.85f, pan = pan)
                    if (ev.edgeSave) {
                        playSfx("pup_happy_yip", settings, 0.70f, pan = pan)
                    }
                    vibrate(settings, 14)
                }
                is BounceEvent.PupRescued -> {
                    playSfx("wagon_snuggle_chime", settings, 0.85f, pan = 0.65f)
                    if (ev.combo >= 3) {
                        playSfx("combo_up_sparkle", settings, 0.75f, pan = 0.65f)
                    }
                }
                is BounceEvent.CushionBoing -> {
                    val pan = (ev.column - 1) * 0.45f
                    playSfx("flower_cushion_poof", settings, 0.85f, pan = pan)
                    vibrate(settings, 20)
                }
                is BounceEvent.CushionGiggle -> {
                    val pan = (ev.column - 1) * 0.45f
                    playSfx("pup_giggle_squeak", settings, 0.80f, pan = pan)
                }
                is BounceEvent.CushionNapTucked -> {
                    playSfx("cozy_yawn_zzz", settings, 0.75f)
                }
                is BounceEvent.BalloonLaunched -> playSfx("balloon_toss_whoosh", settings, 0.80f)
                is BounceEvent.BalloonBounced -> {
                    playSfx("balloon_volley_bonk", settings, 0.85f, pan = (ev.column - 1) * 0.45f)
                    vibrate(settings, 18)
                }
                is BounceEvent.BalloonMamaBat -> playSfx("mama_cheer_chord", settings, 0.85f, pan = 0.65f)
                is BounceEvent.BalloonRascalReturn -> playSfx("balloon_toss_whoosh", settings, 0.80f, pan = -0.65f)
                is BounceEvent.BalloonRascalPop -> {
                    playSfx("confetti_pop_cheer", settings, 0.90f, pan = -0.55f)
                    vibrate(settings, 32)
                }
                is BounceEvent.BalloonCushionPop -> playSfx("flower_cushion_poof", settings, 0.75f)
                is BounceEvent.BoneSpawned -> playSfx("pup_window_hop", settings, 0.55f)
                is BounceEvent.BonePickedUp -> {
                    playSfx("squeaky_bone_pickup", settings, 0.90f)
                    vibrate(settings, 24)
                }
                is BounceEvent.StageCleared -> playSfx("stage_clear_bark", settings, 0.90f)
                is BounceEvent.NaptimeReached -> playSfx("cozy_yawn_zzz", settings, 0.85f)
                is BounceEvent.LaneMoved -> playSfx("lane_snap_tick", settings, 0.45f)
            }
        }
    }

    fun playLaneTick(settings: BounceSettings) {
        playSfx("lane_snap_tick", settings, 0.45f)
    }

    fun playUiClick(settings: BounceSettings) {
        playSfx("ui_tap_pop", settings, 0.65f)
        vibrate(settings, 10)
    }

    fun pauseAll() {
        backend.stopAllSounds()
        backend.pauseMusic()
        musicPaused = true
    }

    fun stopAll() {
        backend.stopAllSounds()
        backend.stopMusic()
        activeMusicTrack = null
        musicPaused = false
    }

    private fun playSfx(
        name: String,
        settings: BounceSettings,
        volume: Float,
        pitch: Float = 1f,
        pan: Float = 0f,
    ) {
        if (!settings.sfxEnabled) return
        val now = backend.nowMs()
        val prev = lastPlayedMs[name] ?: 0L
        if (now - prev < SFX_COOLDOWN_MS) return
        lastPlayedMs[name] = now
        backend.playSound(name, volume, pitch, pan)
    }

    private fun vibrate(settings: BounceSettings, ms: Int) {
        if (settings.hapticsEnabled) {
            backend.vibrate(ms)
        }
    }

    fun dispose() {
        backend.dispose()
        activeMusicTrack = null
        musicPaused = false
    }

    companion object {
        const val SFX_COOLDOWN_MS = 45L
    }
}
