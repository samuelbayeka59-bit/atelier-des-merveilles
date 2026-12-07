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
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

enum class MusicTrackChoice(
    val id: String,
    val title: String,
    val subtitle: String,
    @RawRes val rawRes: Int?,
    val isSynthesizedFantastic: Boolean = false
) {
    AUTO("AUTO", "Automatique (Selon les mondes)", "Musiques adaptées à chaque monde", null),
    ATELIER_ROYAL("ATELIER_ROYAL", "Atelier Royal", "Harpe & célesta apaisants", R.raw.music_atelier_royal),
    SYRACUSE_DAWN("SYRACUSE_DAWN", "Aube de Syracuse", "Marimba méditerranéen (Mondes 1-200)", R.raw.music_syracuse_dawn),
    BABYLONE_GARDENS("BABYLONE_GARDENS", "Jardins de Babylone", "Mélodie exotique suspendue (Mondes 201-400)", R.raw.music_babylone_gardens),
    CITES_DOR("CITES_DOR", "Cités d'Or", "Célesta lumineux & rythme enjoué (Mondes 401-600)", R.raw.music_cites_dor),
    SOMMETS_CELESTES("SOMMETS_CELESTES", "Sommets Célestes", "Cloches cristallines & hauteurs (Mondes 601-800)", R.raw.music_sommets_celestes),
    FANTASTIC_ABYSS("FANTASTIC_ABYSS", "Abysses Fantastiques", "Synthé cosmique arcane (Mondes 801-850)", null, isSynthesizedFantastic = true),
    FANTASTIC_NEBULA("FANTASTIC_NEBULA", "Nébuleuse Astrale", "Harpe stellaire & ondes célestes (Mondes 851-900)", null, isSynthesizedFantastic = true),
    FANTASTIC_SOLARIS("FANTASTIC_SOLARIS", "Sanctuaire Solaire", "Chœur mystique & pulsations dorées (Mondes 901-950)", null, isSynthesizedFantastic = true),
    FANTASTIC_APOTHEOSE("FANTASTIC_APOTHEOSE", "Apothéose des Étoiles", "Finale héroïque des mondes Fantastiques (951-1000)", null, isSynthesizedFantastic = true),
    BOSS_CITADELLE("BOSS_CITADELLE", "Citadelle du Boss", "Thème héroïque et intense", R.raw.music_boss_citadelle);

    companion object {
        fun fromId(raw: String?): MusicTrackChoice =
            entries.firstOrNull { it.id == raw } ?: AUTO

        val playableTracks: List<MusicTrackChoice> =
            entries.filter { it.rawRes != null || it.isSynthesizedFantastic }
    }
}

data class AudioSettingsState(
    val musicEnabled: Boolean = true,
    val sfxEnabled: Boolean = true,
    val christmasModeEnabled: Boolean = true,
    val selectedTrackChoice: MusicTrackChoice = MusicTrackChoice.AUTO,
    val currentlyPlayingTrack: MusicTrackChoice = MusicTrackChoice.ATELIER_ROYAL,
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
            currentlyPlayingTrack = MusicTrackChoice.ATELIER_ROYAL,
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
    @Volatile private var wheelTickSoundId: Int = 0
    @Volatile private var jackpotSoundId: Int = 0
    @Volatile private var buildSoundId: Int = 0
    @Volatile private var hintSoundId: Int = 0
    @Volatile private var errorSoundId: Int = 0
    @Volatile private var fireworksSoundId: Int = 0

    private var mediaPlayer: MediaPlayer? = null
    private var mediaPlayerPrepared: Boolean = false
    private var activeTrackId: String? = null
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
        if (activeLevel != null) {
            if (activeLevel >= 40_001) {
                if (isBossLevel) return MusicTrackChoice.FANTASTIC_APOTHEOSE
                val world = ((activeLevel - 1) / 50) + 1
                return when {
                    world <= 850 -> MusicTrackChoice.FANTASTIC_ABYSS
                    world <= 900 -> MusicTrackChoice.FANTASTIC_NEBULA
                    world <= 950 -> MusicTrackChoice.FANTASTIC_SOLARIS
                    else -> MusicTrackChoice.FANTASTIC_APOTHEOSE
                }
            }
            if (isBossLevel) return MusicTrackChoice.BOSS_CITADELLE
            val world = ((activeLevel - 1) / 50) + 1
            return when {
                world <= 200 -> MusicTrackChoice.SYRACUSE_DAWN
                world <= 400 -> MusicTrackChoice.BABYLONE_GARDENS
                world <= 600 -> MusicTrackChoice.CITES_DOR
                else -> MusicTrackChoice.SOMMETS_CELESTES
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

    private fun ensureFantasticLoopFile(track: MusicTrackChoice): File {
        val file = File(appContext.cacheDir, "music_${track.id.lowercase()}_v1.wav")
        if (file.exists() && file.length() > 10_000L) return file

        val sampleRate = 22050
        val durationSec = 16
        val totalSamples = sampleRate * durationSec
        val pcmBytes = ByteArray(totalSamples * 2)
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)

        val chordRoots: DoubleArray
        val arpMultipliers: DoubleArray
        val stepDurationSec: Double
        val decayRate: Double
        val harmonicWeight: Double

        when (track) {
            MusicTrackChoice.FANTASTIC_NEBULA -> {
                // Lydian celestial harp: F3, G3, E3, A3
                chordRoots = doubleArrayOf(174.61, 196.00, 164.81, 220.00)
                arpMultipliers = doubleArrayOf(1.0, 1.25, 1.5, 1.875, 2.0, 2.5, 2.0, 1.5)
                stepDurationSec = 0.4
                decayRate = 3.6
                harmonicWeight = 0.42
            }
            MusicTrackChoice.FANTASTIC_SOLARIS -> {
                // Mystical Hijaz / golden sanctuary pulse: A2, Bb2, G2, E2
                chordRoots = doubleArrayOf(110.00, 116.54, 98.00, 82.41)
                arpMultipliers = doubleArrayOf(2.0, 2.119, 2.667, 3.0, 4.0, 3.0, 2.667, 2.119)
                stepDurationSec = 0.3333
                decayRate = 5.5
                harmonicWeight = 0.50
            }
            MusicTrackChoice.FANTASTIC_APOTHEOSE -> {
                // Heroic cosmic finale: C3, Ab2, Bb2, G2
                chordRoots = doubleArrayOf(130.81, 103.83, 116.54, 98.00)
                arpMultipliers = doubleArrayOf(1.0, 1.5, 2.0, 2.4, 3.0, 4.0, 3.0, 2.0)
                stepDurationSec = 0.25
                decayRate = 5.2
                harmonicWeight = 0.45
            }
            else -> {
                // FANTASTIC_ABYSS: Lush arcane D Dorian cosmic shimmer
                chordRoots = doubleArrayOf(146.83, 174.61, 130.81, 164.81)
                arpMultipliers = doubleArrayOf(1.0, 1.5, 2.0, 2.25, 3.0, 2.25, 2.0, 1.5)
                stepDurationSec = 0.5
                decayRate = 4.8
                harmonicWeight = 0.35
            }
        }

        for (i in 0 until totalSamples) {
            val t = i.toDouble() / sampleRate
            val barIdx = ((t / 4.0).toInt()) % chordRoots.size
            val root = chordRoots[barIdx]
            val stepT = t % stepDurationSec
            val stepIdx = ((t / stepDurationSec).toInt()) % arpMultipliers.size
            val arpFreq = root * arpMultipliers[stepIdx]

            val shimmer = 0.85 + 0.15 * sin(2.0 * PI * 1.5 * t)
            val pad = (0.24 * sin(2.0 * PI * (root * 0.5) * t) +
                0.18 * sin(2.0 * PI * (root * 1.498) * t) +
                0.12 * sin(2.0 * PI * (root * 2.0) * t)) * shimmer
            val env = exp(-decayRate * stepT) * (1.0 - exp(-90.0 * stepT))
            val arp = 0.28 * env * (
                sin(2.0 * PI * arpFreq * t) +
                    harmonicWeight * sin(2.0 * PI * arpFreq * 2.0 * t)
                )
            val fade = when {
                t < 0.3 -> t / 0.3
                t > durationSec - 0.3 -> (durationSec - t) / 0.3
                else -> 1.0
            }.coerceIn(0.0, 1.0)
            val sample = ((pad + arp) * fade * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
            buffer.putShort(sample)
        }

        val dataSize = pcmBytes.size
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray())
            putInt(36 + dataSize)
            put("WAVE".toByteArray())
            put("fmt ".toByteArray())
            putInt(16)
            putShort(1.toShort()) // PCM
            putShort(1.toShort()) // Mono
            putInt(sampleRate)
            putInt(sampleRate * 2)
            putShort(2.toShort())
            putShort(16.toShort())
            put("data".toByteArray())
            putInt(dataSize)
        }
        FileOutputStream(file).use { out ->
            out.write(header.array())
            out.write(pcmBytes)
        }
        return file
    }

    private fun syncMediaPlayer(track: MusicTrackChoice) {
        if (!_settings.value.musicEnabled || isPausedByLifecycle || isDuckedByAd) {
            refreshSystemStatus()
            return
        }
        if (activeTrackId == track.id && mediaPlayer != null) {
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
        val targetTrackId = track.id
        if (track.isSynthesizedFantastic) {
            activeTrackId = targetTrackId
            sfxExecutor.execute {
                val wavFile = runCatching { ensureFantasticLoopFile(track) }.getOrNull() ?: return@execute
                startMediaPlayerFromSource(targetTrackId) { mp ->
                    mp.setDataSource(wavFile.absolutePath)
                }
            }
            refreshSystemStatus()
            return
        }

        val rawRes = track.rawRes ?: R.raw.music_atelier_royal
        activeTrackId = targetTrackId
        startMediaPlayerFromSource(targetTrackId) { mp ->
            val afd = appContext.resources.openRawResourceFd(rawRes)
                ?: throw IllegalStateException("Missing raw music resource")
            try {
                mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            } finally {
                runCatching { afd.close() }
            }
        }
        refreshSystemStatus()
    }

    private fun startMediaPlayerFromSource(
        targetTrackId: String,
        configureSource: (MediaPlayer) -> Unit
    ) {
        runCatching {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            configureSource(mp)
            mp.isLooping = true
            val vol = currentMusicVolume()
            mp.setVolume(vol, vol)
            mp.setOnPreparedListener { preparedPlayer ->
                if (mediaPlayer === preparedPlayer && activeTrackId == targetTrackId) {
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
            if (activeTrackId != targetTrackId) {
                runCatching { mp.release() }
                return
            }
            mediaPlayer = mp
            mediaPlayerPrepared = false
            mp.prepareAsync()
        }.onFailure {
            if (activeTrackId == targetTrackId) {
                releaseMediaPlayer()
            }
        }
    }

    private fun releaseMediaPlayer() {
        val old = mediaPlayer
        mediaPlayer = null
        mediaPlayerPrepared = false
        activeTrackId = null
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
    }
    fun playWheelTick() = playSfx(wheelTickSoundId, 0.86f, 1.0f)
    fun playJackpot() = playSfx(jackpotSoundId, 1.0f, 1.0f)
    fun playBuild() = playSfx(buildSoundId, 1.0f, 1.0f)
    fun playHint() = playSfx(hintSoundId, 0.95f, 1.0f)
    fun playError() = playSfx(errorSoundId, 0.92f, 1.0f)
    fun playFireworks() = playSfx(fireworksSoundId, 1.0f, 1.0f)

    /**
     * Distinct melodic pitches and SFX per gameplay emoticon reaction tier.
     */
    fun playEmoticonSfx(tier: Int) {
        when (tier) {
            0 -> playSfx(hintSoundId, 0.88f, 1.15f)
            1 -> playSfx(gainSoundId, 0.95f, 1.12f)
            2 -> playSfx(gainSoundId, 1.0f, 1.32f)
            3 -> playSfx(jackpotSoundId, 0.96f, 1.08f)
            4 -> playSfx(errorSoundId, 0.85f, 0.88f)
            else -> playSfx(fireworksSoundId, 0.96f, 1.20f)
        }
    }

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
