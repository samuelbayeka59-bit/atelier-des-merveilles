package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import androidx.annotation.RawRes
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

enum class MusicTrackChoice(
    val id: String,
    val title: String,
    val subtitle: String,
    @RawRes val rawRes: Int?
) {
    AUTO("AUTO", "Automatique (Noël & Mondes)", "Chansons de Noël et ambiances des mondes", null),
    NOEL_VIVE_LE_VENT("NOEL_VIVE_LE_VENT", "Vive le Vent (Noël)", "Grelots joyeux & célesta festif", R.raw.music_noel_vive_le_vent),
    NOEL_MON_BEAU_SAPIN("NOEL_MON_BEAU_SAPIN", "Mon Beau Sapin (Noël)", "Valse dorée de Noël & harpe", R.raw.music_noel_mon_beau_sapin),
    NOEL_DOUCE_NUIT("NOEL_DOUCE_NUIT", "Douce Nuit (Noël)", "Boîte à musique hivernale apaisante", R.raw.music_noel_douce_nuit),
    ATELIER_ROYAL("ATELIER_ROYAL", "Atelier Royal", "Harpe & célesta apaisants", R.raw.music_atelier_royal),
    SYRACUSE_DAWN("SYRACUSE_DAWN", "Aube de Syracuse", "Marimba méditerranéen (Mondes 1-25)", R.raw.music_syracuse_dawn),
    BABYLONE_GARDENS("BABYLONE_GARDENS", "Jardins de Babylone", "Mélodie exotique suspendue (Mondes 26-50)", R.raw.music_babylone_gardens),
    CITES_DOR("CITES_DOR", "Cités d'Or", "Célesta lumineux & rythme enjoué (Mondes 51-75)", R.raw.music_cites_dor),
    SOMMETS_CELESTES("SOMMETS_CELESTES", "Sommets Célestes", "Cloches cristallines & hauteurs (Mondes 76-100)", R.raw.music_sommets_celestes),
    BOSS_CITADELLE("BOSS_CITADELLE", "Citadelle du Boss", "Thème héroïque et intense", R.raw.music_boss_citadelle);

    companion object {
        fun fromId(raw: String?): MusicTrackChoice =
            entries.firstOrNull { it.id == raw } ?: AUTO

        val playableTracks: List<MusicTrackChoice> =
            entries.filter { it.rawRes != null }

        val christmasTracks: List<MusicTrackChoice> =
            listOf(NOEL_VIVE_LE_VENT, NOEL_MON_BEAU_SAPIN, NOEL_DOUCE_NUIT)
    }
}

data class AudioSettingsState(
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val christmasModeEnabled: Boolean = true,
    val selectedTrackChoice: MusicTrackChoice = MusicTrackChoice.AUTO,
    val currentlyPlayingTrack: MusicTrackChoice = MusicTrackChoice.NOEL_VIVE_LE_VENT,
    val systemVolumePercent: Int = 100,
    val isMediaPlaying: Boolean = false
)

val LocalAtelierAudio = staticCompositionLocalOf<AtelierAudioManager?> { null }

class AtelierAudioManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val systemAudioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _settings = MutableStateFlow(
        AudioSettingsState(
            musicEnabled = prefs.getBoolean(KEY_MUSIC_ENABLED, true),
            sfxEnabled = prefs.getBoolean(KEY_SFX_ENABLED, true),
            christmasModeEnabled = prefs.getBoolean(KEY_CHRISTMAS_MODE, true),
            selectedTrackChoice = MusicTrackChoice.fromId(prefs.getString(KEY_TRACK_CHOICE, MusicTrackChoice.AUTO.id)),
            currentlyPlayingTrack = if (prefs.getBoolean(KEY_CHRISTMAS_MODE, true)) {
                MusicTrackChoice.NOEL_VIVE_LE_VENT
            } else {
                MusicTrackChoice.ATELIER_ROYAL
            },
            systemVolumePercent = readSystemVolumePercent(),
            isMediaPlaying = false
        )
    )
    val settings: StateFlow<AudioSettingsState> = _settings.asStateFlow()

    private val sfxExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val soundPool: SoundPool?
    @Volatile private var clickSoundId: Int = 0
    @Volatile private var rotateSoundId: Int = 0
    @Volatile private var gainSoundId: Int = 0
    @Volatile private var victorySoundId: Int = 0
    @Volatile private var bossVictorySoundId: Int = 0
    @Volatile private var christmasVictorySoundId: Int = 0
    @Volatile private var wheelTickSoundId: Int = 0
    @Volatile private var jackpotSoundId: Int = 0
    @Volatile private var buildSoundId: Int = 0
    @Volatile private var hintSoundId: Int = 0
    @Volatile private var errorSoundId: Int = 0
    @Volatile private var fireworksSoundId: Int = 0

    private var mediaPlayer: MediaPlayer? = null
    private var mediaPlayerPrepared: Boolean = false
    private var activeRawRes: Int? = null
    private var isPausedByLifecycle: Boolean = false
    private var isDuckedByAd: Boolean = false
    private var isDuckedByVoice: Boolean = false
    private var lastContextLevel: Int? = null
    private var lastContextIsBoss: Boolean = false

    init {
        soundPool = runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            SoundPool.Builder()
                .setMaxStreams(10)
                .setAudioAttributes(attrs)
                .build()
        }.getOrNull()

        runCatching {
            sfxExecutor.execute {
                clickSoundId = safeLoadSfx(R.raw.sfx_click)
                rotateSoundId = safeLoadSfx(R.raw.sfx_rotate)
                gainSoundId = safeLoadSfx(R.raw.sfx_gain)
                victorySoundId = safeLoadSfx(R.raw.sfx_victory)
                bossVictorySoundId = safeLoadSfx(R.raw.sfx_boss_victory)
                christmasVictorySoundId = safeLoadSfx(R.raw.sfx_christmas_victory)
                wheelTickSoundId = safeLoadSfx(R.raw.sfx_wheel_tick)
                jackpotSoundId = safeLoadSfx(R.raw.sfx_jackpot)
                buildSoundId = safeLoadSfx(R.raw.sfx_build)
                hintSoundId = safeLoadSfx(R.raw.sfx_hint)
                errorSoundId = safeLoadSfx(R.raw.sfx_error)
                fireworksSoundId = safeLoadSfx(R.raw.sfx_fireworks)
            }
        }
    }

    private fun safeLoadSfx(@RawRes resId: Int): Int {
        val pool = soundPool ?: return 0
        return runCatching { pool.load(appContext, resId, 1) }.getOrDefault(0)
    }

    private fun readSystemVolumePercent(): Int = runCatching {
        val am = systemAudioManager ?: return 100
        val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        ((current * 100f) / max).toInt().coerceIn(0, 100)
    }.getOrDefault(100)

    fun refreshSystemStatus() {
        val vol = readSystemVolumePercent()
        val playing = runCatching { mediaPlayer?.isPlaying == true }.getOrDefault(false)
        _settings.value = _settings.value.copy(
            systemVolumePercent = vol,
            isMediaPlaying = playing
        )
    }

    fun raiseDeviceVolumeAndTestGain() {
        val am = systemAudioManager
        if (am != null) {
            runCatching {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                val target = ((max * 7) / 10).coerceAtLeast(1)
                if (current < target) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                } else {
                    am.adjustStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        AudioManager.ADJUST_SAME,
                        AudioManager.FLAG_SHOW_UI
                    )
                }
            }
        }
        setMusicEnabled(true)
        setSfxEnabled(true)
        playGain()
        refreshSystemStatus()
    }

    fun updateMusicContext(activeLevel: Int?, isBossLevel: Boolean, activeTabRoute: String?) {
        lastContextLevel = activeLevel
        lastContextIsBoss = isBossLevel

        val choice = _settings.value.selectedTrackChoice
        val resolved = if (choice != MusicTrackChoice.AUTO) {
            choice
        } else {
            resolveAutoTrack(activeLevel, isBossLevel, activeTabRoute)
        }

        _settings.value = _settings.value.copy(
            currentlyPlayingTrack = resolved,
            systemVolumePercent = readSystemVolumePercent()
        )
        syncMediaPlayer(resolved)
    }

    private fun resolveAutoTrack(activeLevel: Int?, isBossLevel: Boolean, activeTabRoute: String?): MusicTrackChoice {
        val christmasOn = _settings.value.christmasModeEnabled
        if (activeLevel != null) {
            if (isBossLevel) return MusicTrackChoice.BOSS_CITADELLE
            if (christmasOn) {
                return when (activeLevel % 3) {
                    1 -> MusicTrackChoice.NOEL_VIVE_LE_VENT
                    2 -> MusicTrackChoice.NOEL_MON_BEAU_SAPIN
                    else -> MusicTrackChoice.NOEL_DOUCE_NUIT
                }
            }
            val world = ((activeLevel - 1) / 50) + 1
            return when {
                world <= 25 -> MusicTrackChoice.SYRACUSE_DAWN
                world <= 50 -> MusicTrackChoice.BABYLONE_GARDENS
                world <= 75 -> MusicTrackChoice.CITES_DOR
                else -> MusicTrackChoice.SOMMETS_CELESTES
            }
        }
        if (christmasOn) {
            return when (activeTabRoute) {
                "worlds" -> MusicTrackChoice.NOEL_MON_BEAU_SAPIN
                "builder", "profile" -> MusicTrackChoice.NOEL_DOUCE_NUIT
                else -> MusicTrackChoice.NOEL_VIVE_LE_VENT
            }
        }
        return when (activeTabRoute) {
            "worlds" -> MusicTrackChoice.SYRACUSE_DAWN
            "builder" -> MusicTrackChoice.BABYLONE_GARDENS
            "profile" -> MusicTrackChoice.CITES_DOR
            else -> MusicTrackChoice.ATELIER_ROYAL
        }
    }

    fun setChristmasModeEnabled(enabled: Boolean) {
        playClick()
        prefs.edit().putBoolean(KEY_CHRISTMAS_MODE, enabled).apply()
        _settings.value = _settings.value.copy(christmasModeEnabled = enabled)
        val resolved = if (_settings.value.selectedTrackChoice == MusicTrackChoice.AUTO) {
            resolveAutoTrack(lastContextLevel, lastContextIsBoss, null)
        } else {
            _settings.value.selectedTrackChoice
        }
        _settings.value = _settings.value.copy(currentlyPlayingTrack = resolved)
        syncMediaPlayer(resolved)
    }

    fun cycleChristmasSong() {
        val list = MusicTrackChoice.christmasTracks
        val currentIdx = list.indexOf(_settings.value.currentlyPlayingTrack)
        val next = list[(currentIdx + 1) % list.size]
        setMusicEnabled(true)
        selectMusicTrack(next)
    }

    fun setMusicEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MUSIC_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(musicEnabled = enabled)
        if (!enabled) {
            runCatching { mediaPlayer?.pause() }
            refreshSystemStatus()
        } else {
            syncMediaPlayer(_settings.value.currentlyPlayingTrack)
        }
    }

    fun toggleMusicEnabled() {
        playClick()
        setMusicEnabled(!_settings.value.musicEnabled)
    }

    fun setSfxEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SFX_ENABLED, enabled).apply()
        _settings.value = _settings.value.copy(sfxEnabled = enabled)
        if (enabled) playClick()
    }

    fun selectMusicTrack(choice: MusicTrackChoice) {
        playClick()
        prefs.edit().putString(KEY_TRACK_CHOICE, choice.id).apply()
        val resolved = if (choice == MusicTrackChoice.AUTO) {
            resolveAutoTrack(lastContextLevel, lastContextIsBoss, null)
        } else {
            choice
        }
        _settings.value = _settings.value.copy(
            selectedTrackChoice = choice,
            currentlyPlayingTrack = resolved
        )
        syncMediaPlayer(resolved)
    }

    fun nextMusicTrack() {
        val list = MusicTrackChoice.playableTracks
        val currentIdx = list.indexOf(_settings.value.currentlyPlayingTrack)
        val next = list[(currentIdx + 1) % list.size]
        selectMusicTrack(next)
    }

    fun setDuckedForAd(ducked: Boolean) {
        isDuckedByAd = ducked
        if (ducked) {
            runCatching { mediaPlayer?.pause() }
            refreshSystemStatus()
        } else if (!isPausedByLifecycle && _settings.value.musicEnabled) {
            syncMediaPlayer(_settings.value.currentlyPlayingTrack)
        }
    }

    fun setVoiceDucking(ducking: Boolean) {
        if (isDuckedByVoice == ducking) return
        isDuckedByVoice = ducking
        val vol = currentMusicVolume()
        runCatching { mediaPlayer?.setVolume(vol, vol) }
    }

    private fun currentMusicVolume(): Float =
        if (isDuckedByVoice) MUSIC_VOLUME_DUCKED else MUSIC_VOLUME_NORMAL

    fun onAppPause() {
        isPausedByLifecycle = true
        runCatching {
            if (mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
        refreshSystemStatus()
    }

    fun onAppResume() {
        isPausedByLifecycle = false
        if (!isDuckedByAd && _settings.value.musicEnabled) {
            syncMediaPlayer(_settings.value.currentlyPlayingTrack)
        } else {
            refreshSystemStatus()
        }
    }

    private fun syncMediaPlayer(track: MusicTrackChoice) {
        val rawRes = track.rawRes ?: R.raw.music_atelier_royal
        if (!_settings.value.musicEnabled || isPausedByLifecycle || isDuckedByAd) {
            refreshSystemStatus()
            return
        }
        if (activeRawRes == rawRes && mediaPlayer != null) {
            if (mediaPlayerPrepared) {
                runCatching {
                    if (mediaPlayer?.isPlaying == false) {
                        mediaPlayer?.start()
                    }
                }
            }
            refreshSystemStatus()
            return
        }

        releaseMediaPlayer()
        runCatching {
            val afd = appContext.resources.openRawResourceFd(rawRes) ?: return@runCatching
            val mp = MediaPlayer()
            try {
                mp.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } finally {
                runCatching { afd.close() }
            }
            mp.isLooping = true
            val vol = currentMusicVolume()
            mp.setVolume(vol, vol)
            mp.setOnPreparedListener { preparedPlayer ->
                if (mediaPlayer === preparedPlayer && activeRawRes == rawRes) {
                    mediaPlayerPrepared = true
                    if (_settings.value.musicEnabled && !isPausedByLifecycle && !isDuckedByAd) {
                        runCatching {
                            val curVol = currentMusicVolume()
                            preparedPlayer.setVolume(curVol, curVol)
                            preparedPlayer.start()
                        }
                    }
                    refreshSystemStatus()
                } else {
                    runCatching { preparedPlayer.release() }
                }
            }
            mp.setOnErrorListener { failedPlayer, _, _ ->
                if (mediaPlayer === failedPlayer) {
                    releaseMediaPlayer()
                    refreshSystemStatus()
                } else {
                    runCatching { failedPlayer.release() }
                }
                true
            }
            mediaPlayer = mp
            mediaPlayerPrepared = false
            activeRawRes = rawRes
            mp.prepareAsync()
        }.onFailure {
            releaseMediaPlayer()
        }
        refreshSystemStatus()
    }

    private fun releaseMediaPlayer() {
        val old = mediaPlayer
        mediaPlayer = null
        mediaPlayerPrepared = false
        activeRawRes = null
        if (old != null) {
            runCatching { old.reset() }
            runCatching { old.release() }
        }
    }

    private fun playSfx(soundId: Int, volume: Float = 0.95f, rate: Float = 1.0f) {
        if (!_settings.value.sfxEnabled || soundId <= 0) return
        val pool = soundPool ?: return
        runCatching {
            pool.play(soundId, volume, volume, 1, 0, rate)
        }
    }

    fun playClick() = playSfx(clickSoundId, 0.88f, 1.0f)
    fun playRotate() = playSfx(rotateSoundId, 0.94f, 1.0f)
    fun playGain() = playSfx(gainSoundId, 1.0f, 1.0f)
    fun playVictory(isBoss: Boolean) {
        playSfx(if (isBoss) bossVictorySoundId else victorySoundId, 1.0f, 1.0f)
        if (_settings.value.christmasModeEnabled) {
            playSfx(christmasVictorySoundId, 0.95f, 1.0f)
        }
    }
    fun playWheelTick() = playSfx(wheelTickSoundId, 0.86f, 1.0f)
    fun playJackpot() = playSfx(jackpotSoundId, 1.0f, 1.0f)
    fun playBuild() = playSfx(buildSoundId, 1.0f, 1.0f)
    fun playHint() = playSfx(hintSoundId, 0.95f, 1.0f)
    fun playError() = playSfx(errorSoundId, 0.92f, 1.0f)
    fun playFireworks() = playSfx(fireworksSoundId, 1.0f, 1.0f)

    fun release() {
        runCatching { sfxExecutor.shutdownNow() }
        releaseMediaPlayer()
        runCatching { soundPool?.release() }
    }

    private companion object {
        const val PREFS_NAME = "atelier_audio_prefs"
        const val KEY_MUSIC_ENABLED = "music_enabled"
        const val KEY_SFX_ENABLED = "sfx_enabled"
        const val KEY_CHRISTMAS_MODE = "christmas_mode_enabled"
        const val KEY_TRACK_CHOICE = "track_choice"
        const val MUSIC_VOLUME_NORMAL = 0.52f
        const val MUSIC_VOLUME_DUCKED = 0.14f
    }
}
