package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

enum class PraiseCue {
    GOOD,
    SWEET,
    MAGNIFIQUE,
    DIVINE,
    LEGENDARY,
    BOSS_CRUSHED,
    WONDER_BUILT,
    ALMOST
}

data class PraiseBanner(
    val id: Long,
    val cue: PraiseCue,
    val title: String,
    val subtitle: String
)

val LocalAtelierVoice = staticCompositionLocalOf<AtelierVoiceCoach?> { null }

class AtelierVoiceCoach(
    context: Context,
    private val enableTts: Boolean = true
) {

    private data class PhraseSpec(
        val id: String,
        val display: String,
        val spoken: String,
        val preferEnglishVoice: Boolean = false
    )

    private data class BakeTask(
        val cacheKey: String,
        val phrase: PhraseSpec,
        val cue: PraiseCue,
        val useEnglishVoice: Boolean,
        val file: File
    )

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val cacheDir: File? = runCatching {
        File(appContext.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
    }.getOrNull()

    private val _voiceEnabled = MutableStateFlow(prefs.getBoolean(KEY_VOICE_ENABLED, true))
    val voiceEnabled: StateFlow<Boolean> = _voiceEnabled.asStateFlow()

    private val _liveBanner = MutableStateFlow<PraiseBanner?>(null)
    val liveBanner: StateFlow<PraiseBanner?> = _liveBanner.asStateFlow()

    private val _isVoiceActive = MutableStateFlow(false)
    val isVoiceActive: StateFlow<Boolean> = _isVoiceActive.asStateFlow()

    private val soundPool: SoundPool?
    private val sampleIdsByKey = ConcurrentHashMap<String, Int>()
    private val loadedSampleIds = ConcurrentHashMap.newKeySet<Int>()

    private val pendingBannerByUtterance = ConcurrentHashMap<String, PraiseBanner>()
    private val activeBakeByUtterance = ConcurrentHashMap<String, BakeTask>()
    private val bakeQueue = ConcurrentLinkedQueue<BakeTask>()
    private val lastPhraseIdByCue = ConcurrentHashMap<PraiseCue, String>()

    private val isReady = AtomicBoolean(false)
    private val isLiveSpeaking = AtomicBoolean(false)
    private val isBakingNow = AtomicBoolean(false)
    private val utteranceCounter = AtomicLong(0L)

    private var tts: TextToSpeech? = null
    private var currentLanguage: AppLanguage = AppLanguage.FR
    private var primaryMaleVoice: Voice? = null
    private var englishMaleVoice: Voice? = null
    private var lastSpokenAtMs: Long = 0L

    private var clearBannerRunnable: Runnable? = null
    private var clearVoiceActiveRunnable: Runnable? = null
    private val pendingTimeoutRunnables = ConcurrentHashMap<String, Runnable>()

    init {
        val speechAttrs = runCatching {
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        }.getOrNull()

        soundPool = runCatching {
            SoundPool.Builder()
                .setMaxStreams(4)
                .apply { if (speechAttrs != null) setAudioAttributes(speechAttrs) }
                .build().apply {
                    setOnLoadCompleteListener { _, sampleId, status ->
                        if (status == 0) {
                            loadedSampleIds.add(sampleId)
                        }
                    }
                }
        }.getOrNull()

        if (enableTts) {
            mainHandler.postDelayed({
                runCatching {
                    var engine: TextToSpeech? = null
                    engine = TextToSpeech(appContext) { status ->
                        runCatching {
                            if (status == TextToSpeech.SUCCESS) {
                                val readyEngine = engine ?: return@runCatching
                                runCatching {
                                    if (speechAttrs != null) {
                                        readyEngine.setAudioAttributes(speechAttrs)
                                    }
                                    readyEngine.setOnUtteranceProgressListener(progressListener)
                                }
                                isReady.set(true)
                                configureVoicesAndPrebake(readyEngine, currentLanguage)
                            }
                        }
                    }
                    tts = engine
                }
            }, 1400L)
        }
    }

    private val progressListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            if (utteranceId == null) return
            if (utteranceId.startsWith(LIVE_PREFIX)) {
                pendingTimeoutRunnables.remove(utteranceId)?.let { mainHandler.removeCallbacks(it) }
                pendingBannerByUtterance.remove(utteranceId)?.let { banner ->
                    emitBannerNow(banner)
                }
            }
        }

        override fun onDone(utteranceId: String?) {
            if (utteranceId == null) return
            if (utteranceId.startsWith(LIVE_PREFIX)) {
                isLiveSpeaking.set(false)
                clearVoiceActiveSoon(150L)
                pendingTimeoutRunnables.remove(utteranceId)?.let { mainHandler.removeCallbacks(it) }
                pendingBannerByUtterance.remove(utteranceId)?.let { banner ->
                    emitBannerNow(banner)
                }
                mainHandler.post { pumpBakeQueue() }
            } else if (utteranceId.startsWith(BAKE_PREFIX)) {
                isBakingNow.set(false)
                val task = activeBakeByUtterance.remove(utteranceId)
                if (task != null) {
                    runCatching {
                        ioExecutor.execute {
                            if (task.file.exists() && task.file.length() > MIN_WAV_BYTES) {
                                boostWavFileGain(task.file)
                                loadWavIntoSoundPool(task.cacheKey, task.file)
                            }
                            mainHandler.post { pumpBakeQueue() }
                        }
                    }.onFailure {
                        mainHandler.post { pumpBakeQueue() }
                    }
                } else {
                    mainHandler.post { pumpBakeQueue() }
                }
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            handleUtteranceError(utteranceId)
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            handleUtteranceError(utteranceId)
        }
    }

    private fun handleUtteranceError(utteranceId: String?) {
        if (utteranceId == null) return
        if (utteranceId.startsWith(LIVE_PREFIX)) {
            isLiveSpeaking.set(false)
            clearVoiceActiveSoon(100L)
            pendingTimeoutRunnables.remove(utteranceId)?.let { mainHandler.removeCallbacks(it) }
            pendingBannerByUtterance.remove(utteranceId)?.let { banner ->
                emitBannerNow(banner)
            }
            mainHandler.post { pumpBakeQueue() }
        } else if (utteranceId.startsWith(BAKE_PREFIX)) {
            isBakingNow.set(false)
            activeBakeByUtterance.remove(utteranceId)
            mainHandler.post { pumpBakeQueue() }
        }
    }

    fun updateLanguage(language: AppLanguage) {
        val changed = currentLanguage != language
        currentLanguage = language
        val engine = tts
        if (changed && isReady.get() && engine != null) {
            configureVoicesAndPrebake(engine, language)
        }
    }

    fun setVoiceEnabled(enabled: Boolean, sampleLanguage: AppLanguage = currentLanguage) {
        prefs.edit().putBoolean(KEY_VOICE_ENABLED, enabled).apply()
        _voiceEnabled.value = enabled
        if (enabled) {
            triggerBannerAndSpeak(
                cue = PraiseCue.GOOD,
                language = sampleLanguage,
                bypassCooldown = true,
                emitVisualBanner = false
            )
        } else {
            isLiveSpeaking.set(false)
            clearVoiceActiveSoon(0L)
            pendingBannerByUtterance.clear()
            runCatching { tts?.stop() }
        }
    }

    fun clearBanner() {
        clearBannerRunnable?.let { mainHandler.removeCallbacks(it) }
        clearBannerRunnable = null
        _liveBanner.value = null
    }

    fun speakPraise(
        cue: PraiseCue,
        language: AppLanguage = currentLanguage,
        bypassCooldown: Boolean = false
    ) {
        triggerBannerAndSpeak(
            cue = cue,
            language = language,
            detailSubtitle = "",
            bypassCooldown = bypassCooldown,
            emitVisualBanner = false
        )
    }

    fun triggerBannerAndSpeak(
        cue: PraiseCue,
        language: AppLanguage = currentLanguage,
        detailSubtitle: String = "",
        bypassCooldown: Boolean = false,
        emitVisualBanner: Boolean = true
    ) {
        val now = System.currentTimeMillis()
        val isHighPriority = isPriorityCue(cue)
        if (!bypassCooldown && !isHighPriority && (now - lastSpokenAtMs) < 700L) {
            return
        }
        lastSpokenAtMs = now

        val pool = phrasePoolFor(cue, language)
        if (pool.isEmpty()) return

        // Prefer phrases already loaded in SoundPool for guaranteed 0ms audio + visual sync
        val bakedCandidates = pool.filter { phrase ->
            val key = cacheKeyFor(language, phrase)
            val sid = sampleIdsByKey[key]
            sid != null && loadedSampleIds.contains(sid)
        }

        val voiceOn = _voiceEnabled.value && isReady.get()

        if (!voiceOn) {
            val phrase = pickNonRepeating(cue, pool)
            if (emitVisualBanner) {
                emitBannerNow(PraiseBanner(System.nanoTime(), cue, phrase.display, detailSubtitle))
            }
            return
        }

        if (bakedCandidates.isNotEmpty()) {
            val phrase = pickNonRepeating(cue, bakedCandidates)
            val sampleId = sampleIdsByKey[cacheKeyFor(language, phrase)]
            val pool = soundPool
            if (pool != null && sampleId != null && loadedSampleIds.contains(sampleId)) {
                val played = runCatching {
                    pool.play(sampleId, 1.0f, 1.0f, 2, 0, 1.0f) != 0
                }.getOrDefault(false)
                if (played) {
                    markVoiceSpeaking(1150L)
                }
                if (emitVisualBanner) {
                    emitBannerNow(PraiseBanner(System.nanoTime(), cue, phrase.display, detailSubtitle))
                }
                if (played) return
            }
        }

        // Uncached fallback while initial SoundPool WAVs finish baking:
        // Use only native-language phrases with the ALREADY-loaded primaryMaleVoice (no slow voice switch)
        // and display the visual banner ONLY inside onStart() when TTS audio starts playing!
        val nativePool = pool.filter { !it.preferEnglishVoice }.ifEmpty { pool }
        val phrase = pickNonRepeating(cue, nativePool)
        val banner = PraiseBanner(System.nanoTime(), cue, phrase.display, detailSubtitle)
        val engine = tts
        if (engine == null) {
            if (emitVisualBanner) emitBannerNow(banner)
            return
        }

        val uttId = "$LIVE_PREFIX${utteranceCounter.incrementAndGet()}"
        if (emitVisualBanner) {
            pendingBannerByUtterance[uttId] = banner
            val timeout = Runnable {
                pendingTimeoutRunnables.remove(uttId)
                pendingBannerByUtterance.remove(uttId)?.let { pending ->
                    emitBannerNow(pending)
                }
            }
            pendingTimeoutRunnables[uttId] = timeout
            mainHandler.postDelayed(timeout, 1500L)
        }

        runCatching {
            // Cancel any active background bake safely so live praise plays right away
            isBakingNow.set(false)
            activeBakeByUtterance.clear()
            isLiveSpeaking.set(true)
            markVoiceSpeaking(1800L)
            applyVoiceForLanguage(engine, primaryMaleVoice, localeFor(language))
            val (pitch, rate) = tuningFor(cue)
            engine.setPitch(pitch)
            engine.setSpeechRate(rate)
            val speakParams = Bundle().apply {
                putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
            }
            engine.speak(phrase.spoken, TextToSpeech.QUEUE_FLUSH, speakParams, uttId)
        }.onFailure {
            isLiveSpeaking.set(false)
            clearVoiceActiveSoon(0L)
            pendingTimeoutRunnables.remove(uttId)?.let { mainHandler.removeCallbacks(it) }
            pendingBannerByUtterance.remove(uttId)
            if (emitVisualBanner) emitBannerNow(banner)
        }
    }

    fun release() {
        isReady.set(false)
        isLiveSpeaking.set(false)
        isBakingNow.set(false)
        clearBannerRunnable?.let { mainHandler.removeCallbacks(it) }
        clearVoiceActiveRunnable?.let { mainHandler.removeCallbacks(it) }
        _isVoiceActive.value = false
        pendingTimeoutRunnables.values.forEach { mainHandler.removeCallbacks(it) }
        pendingTimeoutRunnables.clear()
        pendingBannerByUtterance.clear()
        activeBakeByUtterance.clear()
        bakeQueue.clear()
        runCatching { ioExecutor.shutdownNow() }
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        runCatching { soundPool?.release() }
        loadedSampleIds.clear()
        sampleIdsByKey.clear()
    }

    private fun markVoiceSpeaking(durationMs: Long) {
        mainHandler.post {
            clearVoiceActiveRunnable?.let { mainHandler.removeCallbacks(it) }
            _isVoiceActive.value = true
            val clearTask = Runnable {
                clearVoiceActiveRunnable = null
                _isVoiceActive.value = false
            }
            clearVoiceActiveRunnable = clearTask
            mainHandler.postDelayed(clearTask, durationMs)
        }
    }

    private fun clearVoiceActiveSoon(delayMs: Long) {
        mainHandler.post {
            clearVoiceActiveRunnable?.let { mainHandler.removeCallbacks(it) }
            if (delayMs <= 0L) {
                clearVoiceActiveRunnable = null
                _isVoiceActive.value = false
            } else {
                val clearTask = Runnable {
                    clearVoiceActiveRunnable = null
                    _isVoiceActive.value = false
                }
                clearVoiceActiveRunnable = clearTask
                mainHandler.postDelayed(clearTask, delayMs)
            }
        }
    }

    private fun emitBannerNow(banner: PraiseBanner) {
        mainHandler.post {
            clearBannerRunnable?.let { mainHandler.removeCallbacks(it) }
            _liveBanner.value = banner
            val clearTask = Runnable {
                if (_liveBanner.value?.id == banner.id) {
                    _liveBanner.value = null
                }
            }
            clearBannerRunnable = clearTask
            mainHandler.postDelayed(clearTask, BANNER_DURATION_MS)
        }
    }

    private fun configureVoicesAndPrebake(engine: TextToSpeech, language: AppLanguage) {
        runCatching {
            val targetLocale = localeFor(language)
            primaryMaleVoice = selectBestMaleVoice(engine, targetLocale)
            englishMaleVoice = selectBestMaleVoice(engine, Locale.US)

            applyVoiceForLanguage(engine, primaryMaleVoice, targetLocale)

            val dir = cacheDir ?: return@runCatching
            bakeQueue.clear()
            val orderedCues = listOf(
                PraiseCue.GOOD,
                PraiseCue.SWEET,
                PraiseCue.MAGNIFIQUE,
                PraiseCue.DIVINE,
                PraiseCue.BOSS_CRUSHED,
                PraiseCue.LEGENDARY,
                PraiseCue.ALMOST,
                PraiseCue.WONDER_BUILT
            )

            val pools = orderedCues.map { it to phrasePoolFor(it, language) }
            val maxLen = pools.maxOfOrNull { it.second.size } ?: 0
            runCatching {
                ioExecutor.execute {
                    val seenKeys = HashSet<String>()
                    for (round in 0 until maxLen) {
                        for ((cue, list) in pools) {
                            val phrase = list.getOrNull(round) ?: continue
                            val key = cacheKeyFor(language, phrase)
                            if (!seenKeys.add(key)) continue
                            val file = File(dir, "$key.wav")
                            if (file.exists() && file.length() > MIN_WAV_BYTES) {
                                loadWavIntoSoundPool(key, file)
                            } else {
                                bakeQueue.add(
                                    BakeTask(
                                        cacheKey = key,
                                        phrase = phrase,
                                        cue = cue,
                                        useEnglishVoice = phrase.preferEnglishVoice,
                                        file = file
                                    )
                                )
                            }
                        }
                    }
                    mainHandler.post { pumpBakeQueue() }
                }
            }
        }
    }

    private fun pumpBakeQueue() {
        val engine = tts ?: return
        if (!isReady.get() || isLiveSpeaking.get() || isBakingNow.get()) return
        if (soundPool == null || cacheDir == null) return

        while (true) {
            val next = bakeQueue.poll() ?: return
            if (next.file.exists() && next.file.length() > MIN_WAV_BYTES) {
                loadWavIntoSoundPool(next.cacheKey, next.file)
                continue
            }

            isBakingNow.set(true)
            val uttId = "$BAKE_PREFIX${utteranceCounter.incrementAndGet()}"
            activeBakeByUtterance[uttId] = next

            val ok = runCatching {
                val targetLocale = if (next.useEnglishVoice) Locale.US else localeFor(currentLanguage)
                val targetVoice = if (next.useEnglishVoice) englishMaleVoice else primaryMaleVoice
                applyVoiceForLanguage(engine, targetVoice, targetLocale)
                val (pitch, rate) = tuningFor(next.cue)
                engine.setPitch(pitch)
                engine.setSpeechRate(rate)
                val res = engine.synthesizeToFile(next.phrase.spoken, Bundle(), next.file, uttId)
                // Restore primary voice immediately so live fallback stays warm
                applyVoiceForLanguage(engine, primaryMaleVoice, localeFor(currentLanguage))
                res == TextToSpeech.SUCCESS
            }.getOrDefault(false)

            if (!ok) {
                isBakingNow.set(false)
                activeBakeByUtterance.remove(uttId)
            } else {
                return
            }
        }
    }

    private fun loadWavIntoSoundPool(cacheKey: String, file: File) {
        val pool = soundPool ?: return
        if (sampleIdsByKey.containsKey(cacheKey)) return
        runCatching {
            val sid = pool.load(file.absolutePath, 1)
            if (sid > 0) {
                sampleIdsByKey[cacheKey] = sid
            }
        }
    }

    /**
     * TTS engines synthesize speech at conservative (~ -18 dBFS) levels.
     * Amplifies 16-bit PCM WAV data using peak normalization + gentle soft-clip saturation
     * so voice callouts sound loud, warm, and crystal clear above game SFX and music.
     */
    private fun boostWavFileGain(file: File) {
        runCatching {
            RandomAccessFile(file, "rw").use { raf ->
                val totalLen = raf.length()
                if (totalLen < 44L || totalLen > 4_000_000L) return
                val bytes = ByteArray(totalLen.toInt())
                raf.seek(0L)
                raf.readFully(bytes)

                if (bytes[0] != 'R'.code.toByte() || bytes[1] != 'I'.code.toByte() ||
                    bytes[2] != 'F'.code.toByte() || bytes[3] != 'F'.code.toByte()
                ) return

                var offset = 12
                var audioFormat = 1
                var bitsPerSample = 16
                var dataOffset = -1
                var dataSize = 0

                while (offset + 8 <= bytes.size) {
                    val chunkId = String(bytes, offset, 4, Charsets.US_ASCII)
                    val chunkSize = ((bytes[offset + 4].toInt() and 0xFF)) or
                        ((bytes[offset + 5].toInt() and 0xFF) shl 8) or
                        ((bytes[offset + 6].toInt() and 0xFF) shl 16) or
                        ((bytes[offset + 7].toInt() and 0xFF) shl 24)
                    val payloadStart = offset + 8
                    if (chunkId == "fmt " && chunkSize >= 16 && payloadStart + 16 <= bytes.size) {
                        audioFormat = (bytes[payloadStart].toInt() and 0xFF) or
                            ((bytes[payloadStart + 1].toInt() and 0xFF) shl 8)
                        bitsPerSample = (bytes[payloadStart + 14].toInt() and 0xFF) or
                            ((bytes[payloadStart + 15].toInt() and 0xFF) shl 8)
                    } else if (chunkId == "data" && chunkSize > 0) {
                        dataOffset = payloadStart
                        dataSize = minOf(chunkSize, bytes.size - payloadStart)
                        break
                    }
                    val padded = if (chunkSize % 2 == 1) chunkSize + 1 else chunkSize
                    if (padded < 0) break
                    offset = payloadStart + padded
                }

                if (audioFormat != 1 || bitsPerSample != 16 || dataOffset < 0 || dataSize < 4) return

                val sampleCount = dataSize / 2
                var peak = 0
                for (i in 0 until sampleCount) {
                    val p = dataOffset + i * 2
                    val s = ((bytes[p].toInt() and 0xFF) or (bytes[p + 1].toInt() shl 8))
                    val a = abs(s)
                    if (a > peak) peak = a
                }
                if (peak < 80) return

                // Aim for strong, punchy announcer presence while preserving dynamics via tanh limiter
                val peakBoost = 31000.0 / peak.toDouble()
                val driveGain = peakBoost.coerceIn(1.8, 5.2)

                for (i in 0 until sampleCount) {
                    val p = dataOffset + i * 2
                    val raw = ((bytes[p].toInt() and 0xFF) or (bytes[p + 1].toInt() shl 8)).toDouble()
                    val normalized = (raw * driveGain) / 32767.0
                    val limited = (tanh(normalized * 1.15) / tanh(1.15)) * 31500.0
                    val clamped = limited.roundToInt().coerceIn(-32767, 32767)
                    bytes[p] = (clamped and 0xFF).toByte()
                    bytes[p + 1] = ((clamped shr 8) and 0xFF).toByte()
                }

                raf.seek(0L)
                raf.write(bytes)
            }
        }
    }

    private fun applyVoiceForLanguage(engine: TextToSpeech, preferredVoice: Voice?, fallbackLocale: Locale) {
        runCatching {
            if (preferredVoice != null) {
                engine.voice = preferredVoice
                return
            }
            if (engine.isLanguageAvailable(fallbackLocale) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = fallbackLocale
            } else if (engine.isLanguageAvailable(Locale.ENGLISH) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = Locale.ENGLISH
            }
        }
    }

    private fun selectBestMaleVoice(engine: TextToSpeech, desiredLocale: Locale): Voice? = runCatching {
        val voices = engine.voices.orEmpty()
        if (voices.isEmpty()) return null

        val matching = voices.filter { voice ->
            voice?.locale?.language?.equals(desiredLocale.language, ignoreCase = true) == true
        }
        if (matching.isEmpty()) return null

        matching.maxByOrNull { voice ->
            scoreMaleGameVoice(voice, desiredLocale)
        }
    }.getOrNull()

    private fun scoreMaleGameVoice(voice: Voice, desiredLocale: Locale): Int = runCatching {
        var score = 0
        val name = (voice.name ?: "").lowercase(Locale.ROOT)
        val features = runCatching { voice.features }.getOrNull().orEmpty()
            .filterNotNull()
            .joinToString(" ") { it.lowercase(Locale.ROOT) }

        // Strongly prefer offline voices for low latency & reliability
        if (!voice.isNetworkConnectionRequired) {
            score += 600
        }

        // Gender detection: explicit male features or known Google/Android male voice identifiers
        val hasMaleFeature = features.contains("male") && !features.contains("female")
        val hasFemaleFeature = features.contains("female")
        if (hasMaleFeature) score += 1200
        if (hasFemaleFeature) score -= 1200

        val maleTokens = listOf(
            "-frb-", "-frd-", "-cab-", "-cad-", "-vlf-",
            "-tpd-", "-iol-", "-iom-", "-gbd-", "-rjs-", "-aud-", "-inb-",
            "-esd-", "-ptd-", "-deb-", "-ded-", "-itc-", "-itd-",
            "-nlc-", "-nld-", "-plc-", "-trd-", "-rud-", "-ard-",
            "-hid-", "-jpc-", "-koc-", "-zhc-",
            "male", "homme", "hombre", "mascul", "man", "guy",
            "david", "thomas", "nicolas", "paul", "pierre", "henri",
            "antoine", "daniel", "oliver", "george", "brian", "ryan", "matthew"
        )
        val femaleTokens = listOf(
            "-fra-", "-frc-", "-caa-", "-cac-", "-sfg-", "-tpf-", "-iob-",
            "-gba-", "-gbb-", "-esa-", "-esb-", "-esc-", "-pta-", "-ptb-", "-ptc-",
            "-dea-", "-dec-", "-ita-", "-itb-", "-vle-",
            "female", "femme", "mujer", "woman", "girl", "femenin"
        )

        if (maleTokens.any { name.contains(it) }) score += 1000
        if (femaleTokens.any { name.contains(it) }) score -= 1000

        if (voice.locale?.country?.equals(desiredLocale.country, ignoreCase = true) == true) {
            score += 120
        }
        score += (voice.quality / 10)
        score -= (voice.latency / 10)
        score
    }.getOrDefault(0)

    private fun tuningFor(cue: PraiseCue): Pair<Float, Float> = when (cue) {
        PraiseCue.ALMOST -> 0.72f to 0.90f
        PraiseCue.BOSS_CRUSHED, PraiseCue.LEGENDARY, PraiseCue.WONDER_BUILT -> 0.83f to 1.00f
        PraiseCue.DIVINE, PraiseCue.MAGNIFIQUE -> 0.81f to 0.99f
        PraiseCue.GOOD, PraiseCue.SWEET -> 0.78f to 0.98f
    }

    private fun isPriorityCue(cue: PraiseCue): Boolean = when (cue) {
        PraiseCue.BOSS_CRUSHED,
        PraiseCue.LEGENDARY,
        PraiseCue.DIVINE,
        PraiseCue.WONDER_BUILT,
        PraiseCue.ALMOST -> true
        else -> false
    }

    private fun pickNonRepeating(cue: PraiseCue, candidates: List<PhraseSpec>): PhraseSpec {
        if (candidates.size == 1) return candidates.first()
        val lastId = lastPhraseIdByCue[cue]
        val filtered = candidates.filter { it.id != lastId }.ifEmpty { candidates }
        val chosen = filtered.random()
        lastPhraseIdByCue[cue] = chosen.id
        return chosen
    }

    private fun cacheKeyFor(language: AppLanguage, phrase: PhraseSpec): String {
        val voiceGroup = if (phrase.preferEnglishVoice) "EN_M" else "${language.name}_M"
        return "${voiceGroup}_${phrase.id}"
    }

    private fun localeFor(language: AppLanguage): Locale = when (language) {
        AppLanguage.FR -> Locale.FRENCH
        AppLanguage.EN -> Locale.US
        AppLanguage.ES -> Locale("es", "ES")
        AppLanguage.PT -> Locale("pt", "BR")
        AppLanguage.DE -> Locale.GERMAN
        AppLanguage.IT -> Locale.ITALIAN
        AppLanguage.NL -> Locale("nl", "NL")
        AppLanguage.PL -> Locale("pl", "PL")
        AppLanguage.TR -> Locale("tr", "TR")
        AppLanguage.RU -> Locale("ru", "RU")
        AppLanguage.AR -> Locale("ar")
        AppLanguage.HI -> Locale("hi", "IN")
        AppLanguage.ZH -> Locale.SIMPLIFIED_CHINESE
        AppLanguage.JA -> Locale.JAPANESE
        AppLanguage.KO -> Locale.KOREAN
    }

    private fun phrasePoolFor(cue: PraiseCue, language: AppLanguage): List<PhraseSpec> = when (language) {
        AppLanguage.FR -> when (cue) {
            PraiseCue.GOOD -> listOf(
                PhraseSpec("good_en", "GOOD !", "Good!", preferEnglishVoice = true),
                PhraseSpec("bien_joue", "BIEN JOUÉ !", "Bien joué !"),
                PhraseSpec("super", "SUPER !", "Super !"),
                PhraseSpec("bravo", "BRAVO !", "Bravo !"),
                PhraseSpec("joli_coup", "JOLI COUP !", "Joli coup !"),
                PhraseSpec("bien_vu", "BIEN VU !", "Bien vu !"),
                PhraseSpec("pas_mal", "PAS MAL !", "Pas mal !"),
                PhraseSpec("impeccable", "IMPECCABLE !", "Impeccable !")
            )
            PraiseCue.SWEET -> listOf(
                PhraseSpec("sweet_en", "SWEET !", "Sweet!", preferEnglishVoice = true),
                PhraseSpec("genial", "GÉNIAL !", "Génial !"),
                PhraseSpec("parfait", "PARFAIT !", "Parfait !"),
                PhraseSpec("excellent", "EXCELLENT !", "Excellent !"),
                PhraseSpec("trop_fort", "TROP FORT !", "Trop fort !"),
                PhraseSpec("brillant", "BRILLANT !", "Brillant !"),
                PhraseSpec("enchainement", "ENCHAÎNEMENT !", "Enchaînement !"),
                PhraseSpec("splendide", "SPLENDIDE !", "Splendide !")
            )
            PraiseCue.MAGNIFIQUE -> listOf(
                PhraseSpec("magnifique", "MAGNIFIQUE !", "Magnifique !"),
                PhraseSpec("tasty_en", "TASTY !", "Tasty!", preferEnglishVoice = true),
                PhraseSpec("formidable", "FORMIDABLE !", "Formidable !"),
                PhraseSpec("spectaculaire", "SPECTACULAIRE !", "Spectaculaire !"),
                PhraseSpec("fantastique", "FANTASTIQUE !", "Fantastique !"),
                PhraseSpec("sensationnel", "SENSATIONNEL !", "Sensationnel !"),
                PhraseSpec("coup_maitre", "COUP DE MAÎTRE !", "Coup de maître !"),
                PhraseSpec("incroyable", "INCROYABLE !", "Incroyable !")
            )
            PraiseCue.DIVINE -> listOf(
                PhraseSpec("divin", "DIVIN !", "Divin !"),
                PhraseSpec("divine_en", "DIVINE !", "Divine!", preferEnglishVoice = true),
                PhraseSpec("sublime", "SUBLIME !", "Sublime !"),
                PhraseSpec("extraordinaire", "EXTRAORDINAIRE !", "Extraordinaire !"),
                PhraseSpec("eblouissant", "ÉBLOUISSANT !", "Éblouissant !"),
                PhraseSpec("magistral", "MAGISTRAL !", "Magistral !"),
                PhraseSpec("prodigieux", "PRODIGIEUX !", "Prodigieux !")
            )
            PraiseCue.LEGENDARY -> listOf(
                PhraseSpec("delicious_en", "DELICIOUS !", "Delicious!", preferEnglishVoice = true),
                PhraseSpec("legendaire", "LÉGENDAIRE !", "Légendaire !"),
                PhraseSpec("maitrise", "QUELLE MAÎTRISE !", "Quelle maîtrise !"),
                PhraseSpec("phenomenal", "PHÉNOMÉNAL !", "Phénoménal !"),
                PhraseSpec("triomphe", "TRIOMPHE TOTAL !", "Triomphe total !")
            )
            PraiseCue.BOSS_CRUSHED -> listOf(
                PhraseSpec("boss_vaincu", "BOSS VAINCU !", "Boss vaincu ! Incroyable !"),
                PhraseSpec("boss_ecrase", "BOSS ÉCRASÉ !", "Boss écrasé ! Quelle puissance !"),
                PhraseSpec("victoire_leg", "VICTOIRE LÉGENDAIRE !", "Victoire légendaire !"),
                PhraseSpec("chef_oeuvre", "CHEF-D'ŒUVRE !", "Chef-d'œuvre absolu !")
            )
            PraiseCue.WONDER_BUILT -> listOf(
                PhraseSpec("merveille", "MERVEILLE BÂTIE !", "Fantastique ! Merveille bâtie !"),
                PhraseSpec("monument_exc", "SPLENDIDE !", "Splendide chef-d'œuvre !"),
                PhraseSpec("glorieux", "GLORIEUX !", "Glorieuse architecture !")
            )
            PraiseCue.ALMOST -> listOf(
                PhraseSpec("dommage", "DOMMAGE !", "Dommage ! Réessayez !"),
                PhraseSpec("presque", "PRESQUE !", "Presque ! Ne lâchez rien !"),
                PhraseSpec("si_pres", "SI PRÈS DU BUT !", "Si près du but !"),
                PhraseSpec("courage", "COURAGE !", "Courage, vous allez réussir !")
            )
        }
        AppLanguage.ES -> when (cue) {
            PraiseCue.GOOD -> listOf(
                PhraseSpec("good_en", "GOOD!", "Good!", preferEnglishVoice = true),
                PhraseSpec("bien", "¡BIEN!", "¡Muy bien!"),
                PhraseSpec("genial", "¡GENIAL!", "¡Genial!"),
                PhraseSpec("bravo", "¡BRAVO!", "¡Bravo!")
            )
            PraiseCue.SWEET -> listOf(
                PhraseSpec("sweet_en", "SWEET!", "Sweet!", preferEnglishVoice = true),
                PhraseSpec("perfecto", "¡PERFECTO!", "¡Perfecto!"),
                PhraseSpec("excelente", "¡EXCELENTE!", "¡Excelente!"),
                PhraseSpec("brillante", "¡BRILLANTE!", "¡Brillante!")
            )
            PraiseCue.MAGNIFIQUE -> listOf(
                PhraseSpec("magnifico", "¡MAGNÍFICO!", "¡Magnífico!"),
                PhraseSpec("espectacular", "¡ESPECTACULAR!", "¡Espectacular!"),
                PhraseSpec("increible", "¡INCREÍBLE!", "¡Increíble!"),
                PhraseSpec("fantastico", "¡FANTÁSTICO!", "¡Fantástico!")
            )
            PraiseCue.DIVINE -> listOf(
                PhraseSpec("divino", "¡DIVINO!", "¡Divino!"),
                PhraseSpec("sublime", "¡SUBLIME!", "¡Sublime!"),
                PhraseSpec("maestro", "¡GOLPE MAESTRO!", "¡Golpe maestro!")
            )
            PraiseCue.LEGENDARY -> listOf(
                PhraseSpec("legendario", "¡LEGENDARIO!", "¡Legendario!"),
                PhraseSpec("delicious_en", "DELICIOUS!", "Delicious!", preferEnglishVoice = true),
                PhraseSpec("triunfo", "¡TRIUNFO!", "¡Triunfo total!")
            )
            PraiseCue.BOSS_CRUSHED -> listOf(
                PhraseSpec("jefe_derrotado", "¡JEFE DERROTADO!", "¡Jefe derrotado! ¡Increíble!"),
                PhraseSpec("victoria_epica", "¡VICTORIA ÉPICA!", "¡Victoria épica!")
            )
            PraiseCue.WONDER_BUILT -> listOf(
                PhraseSpec("maravilla", "¡MARAVILLA!", "¡Maravilla construida!"),
                PhraseSpec("obra_maestra", "¡OBRA MAESTRA!", "¡Obra maestra!")
            )
            PraiseCue.ALMOST -> listOf(
                PhraseSpec("casi", "¡CASI!", "¡Qué pena, inténtalo otra vez!"),
                PhraseSpec("animo", "¡ÁNIMO!", "¡Ánimo, tú puedes!")
            )
        }
        AppLanguage.PT -> when (cue) {
            PraiseCue.GOOD -> listOf(
                PhraseSpec("good_en", "GOOD!", "Good!", preferEnglishVoice = true),
                PhraseSpec("muito_bem", "MUITO BEM!", "Muito bem!"),
                PhraseSpec("otimo", "ÓTIMO!", "Ótimo!")
            )
            PraiseCue.SWEET -> listOf(
                PhraseSpec("sweet_en", "SWEET!", "Sweet!", preferEnglishVoice = true),
                PhraseSpec("incrivel", "INCRÍVEL!", "Incrível!"),
                PhraseSpec("perfeito", "PERFEITO!", "Perfeito!"),
                PhraseSpec("excelente", "EXCELENTE!", "Excelente!")
            )
            PraiseCue.MAGNIFIQUE -> listOf(
                PhraseSpec("magnifico", "MAGNÍFICO!", "Magnífico!"),
                PhraseSpec("espetacular", "ESPETACULAR!", "Espetacular!"),
                PhraseSpec("fantastico", "FANTÁSTICO!", "Fantástico!")
            )
            PraiseCue.DIVINE -> listOf(
                PhraseSpec("divino", "DIVINO!", "Divino!"),
                PhraseSpec("sublime", "SUBLIME!", "Sublime!")
            )
            PraiseCue.LEGENDARY -> listOf(
                PhraseSpec("lendario", "LENDÁRIO!", "Lendário!"),
                PhraseSpec("mestre", "JOGADA MESTRA!", "Jogada mestra!")
            )
            PraiseCue.BOSS_CRUSHED -> listOf(
                PhraseSpec("chefe_vencido", "CHEFE VENCIDO!", "Chefe vencido! Espetacular!"),
                PhraseSpec("vitoria", "VITÓRIA ÉPICA!", "Vitória épica!")
            )
            PraiseCue.WONDER_BUILT -> listOf(
                PhraseSpec("maravilha", "MARAVILHA!", "Maravilha construída!")
            )
            PraiseCue.ALMOST -> listOf(
                PhraseSpec("quase", "QUASE LÁ!", "Que pena, tente novamente!")
            )
        }
        AppLanguage.AR -> when (cue) {
            PraiseCue.GOOD -> listOf(
                PhraseSpec("ar_good1", "رائع!", "رائع!"),
                PhraseSpec("ar_good2", "أحسنت!", "أحسنت!")
            )
            PraiseCue.SWEET -> listOf(
                PhraseSpec("ar_sweet1", "ممتاز!", "ممتاز!"),
                PhraseSpec("ar_sweet2", "عظيم!", "عظيم!")
            )
            PraiseCue.MAGNIFIQUE -> listOf(
                PhraseSpec("ar_mag1", "مدهش!", "مدهش!"),
                PhraseSpec("ar_mag2", "خارق!", "خارق!")
            )
            PraiseCue.DIVINE -> listOf(
                PhraseSpec("ar_div1", "أسطوري!", "أسطوري!"),
                PhraseSpec("ar_div2", "لا يُصدق!", "لا يُصدق!")
            )
            PraiseCue.LEGENDARY -> listOf(
                PhraseSpec("ar_leg1", "انتصار باهر!", "انتصار باهر!")
            )
            PraiseCue.BOSS_CRUSHED -> listOf(
                PhraseSpec("ar_boss", "هزمت الزعيم!", "هزمت الزعيم! عمل أسطوري!")
            )
            PraiseCue.WONDER_BUILT -> listOf(
                PhraseSpec("ar_won", "أُعجوبة مكتملة!", "تحفة رائعة!")
            )
            PraiseCue.ALMOST -> listOf(
                PhraseSpec("ar_alm", "حاول مجدداً!", "حظاً أوفر في المرة القادمة!")
            )
        }
        else -> when (cue) {
            PraiseCue.GOOD -> listOf(
                PhraseSpec("good", "GOOD!", "Good!", preferEnglishVoice = true),
                PhraseSpec("nice", "NICE!", "Nice move!", preferEnglishVoice = true),
                PhraseSpec("great", "GREAT!", "Great!", preferEnglishVoice = true),
                PhraseSpec("smooth", "SMOOTH!", "Smooth!", preferEnglishVoice = true)
            )
            PraiseCue.SWEET -> listOf(
                PhraseSpec("sweet", "SWEET!", "Sweet!", preferEnglishVoice = true),
                PhraseSpec("awesome", "AWESOME!", "Awesome!", preferEnglishVoice = true),
                PhraseSpec("brilliant", "BRILLIANT!", "Brilliant!", preferEnglishVoice = true),
                PhraseSpec("superb", "SUPERB!", "Superb!", preferEnglishVoice = true)
            )
            PraiseCue.MAGNIFIQUE -> listOf(
                PhraseSpec("tasty", "TASTY!", "Tasty!", preferEnglishVoice = true),
                PhraseSpec("fantastic", "FANTASTIC!", "Fantastic!", preferEnglishVoice = true),
                PhraseSpec("amazing", "AMAZING!", "Amazing!", preferEnglishVoice = true),
                PhraseSpec("masterstroke", "MASTERSTROKE!", "Masterstroke!", preferEnglishVoice = true)
            )
            PraiseCue.DIVINE -> listOf(
                PhraseSpec("divine", "DIVINE!", "Divine!", preferEnglishVoice = true),
                PhraseSpec("incredible", "INCREDIBLE!", "Incredible!", preferEnglishVoice = true),
                PhraseSpec("magnificent", "MAGNIFICENT!", "Magnificent!", preferEnglishVoice = true)
            )
            PraiseCue.LEGENDARY -> listOf(
                PhraseSpec("delicious", "DELICIOUS!", "Delicious!", preferEnglishVoice = true),
                PhraseSpec("legendary", "LEGENDARY!", "Legendary!", preferEnglishVoice = true),
                PhraseSpec("unstoppable", "UNSTOPPABLE!", "Unstoppable!", preferEnglishVoice = true)
            )
            PraiseCue.BOSS_CRUSHED -> listOf(
                PhraseSpec("boss_crushed", "BOSS CRUSHED!", "Boss crushed! Legendary!", preferEnglishVoice = true),
                PhraseSpec("epic_victory", "EPIC VICTORY!", "Epic victory!", preferEnglishVoice = true)
            )
            PraiseCue.WONDER_BUILT -> listOf(
                PhraseSpec("wonder_built", "WONDER BUILT!", "Fantastic wonder!", preferEnglishVoice = true),
                PhraseSpec("masterpiece", "MASTERPIECE!", "A true masterpiece!", preferEnglishVoice = true)
            )
            PraiseCue.ALMOST -> listOf(
                PhraseSpec("so_close", "SO CLOSE!", "Oh no, so close!", preferEnglishVoice = true),
                PhraseSpec("try_again", "TRY AGAIN!", "Don't give up, try again!", preferEnglishVoice = true)
            )
        }
    }

    private companion object {
        const val PREFS_NAME = "atelier_audio_prefs"
        const val KEY_VOICE_ENABLED = "voice_enabled"
        const val CACHE_DIR_NAME = "voice_cache_male_v2"
        const val LIVE_PREFIX = "live_"
        const val BAKE_PREFIX = "bake_"
        const val MIN_WAV_BYTES = 1024L
        const val BANNER_DURATION_MS = 1450L
    }
}
