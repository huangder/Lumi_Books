package com.huangder.lumibooks.tts

import android.content.Context
import android.os.Handler
import android.os.HandlerThread
import com.huangder.lumibooks.data.local.DataStoreManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import android.os.SystemClock
import com.huangder.lumibooks.BuildConfig
import com.huangder.lumibooks.util.diagnostics.DiagnosticLoggerRegistry
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Streams externally synthesized 24 kHz mono PCM16LE through [ExternalTtsAudioPlayer].
 * Complete utterances are retained in a bounded application-private cache for exact resume.
 *
 * Audio infrastructure (HandlerThread, ExternalTtsAudioPlayer, CoroutineScope) is created
 * lazily on first actual use rather than at construction time. This prevents the presence
 * of a HandlerThread and AudioManager-bound player from interfering with system TextToSpeech
 * on devices with aggressive audio policy (e.g. MIUI).
 */
@Singleton
class ExternalTtsEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStoreManager: DataStoreManager,
    private val tokenStore: ExternalTtsTokenStore,
    private val audioCache: ExternalTtsAudioCache
) : TtsPlaybackEngine {
    override val isExternal = true
    override val canResumeWithoutRestart: Boolean = true

    private val httpClient = ExternalTtsHttpClient(tokenStore)

    @Volatile
    private var audioInit = false

    private lateinit var audioThread: HandlerThread
    private lateinit var audioHandler: Handler
    private lateinit var engineDispatcher: CoroutineDispatcher
    private lateinit var audioPlayer: ExternalTtsAudioPlayer
    private lateinit var scope: CoroutineScope

    private val initLock = Any()

    private fun ensureAudioInitialized() {
        if (audioInit) return
        synchronized(initLock) {
            if (audioInit) return
            audioThread = HandlerThread("LumiExternalTtsAudio").apply { start() }
            audioHandler = Handler(audioThread.looper)
            engineDispatcher = audioHandler.asCoroutineDispatcher("ExternalTtsEngine")
            audioPlayer = ExternalTtsAudioPlayer(context, audioHandler)
            scope = CoroutineScope(SupervisorJob() + engineDispatcher)
            scope.launch {
                dataStoreManager.ttsAllowConcurrentPlayback.collect { allow ->
                    audioPlayer.setAllowConcurrentPlayback(allow)
                }
            }
            audioInit = true
        }
    }

    @Volatile
    private var listener: TtsPlaybackListener? = null
    private var sessionJob: Job? = null
    private var renderActivity: RenderedAudioActivity? = null
    private var currentSessionId = 0L
    private val upcoming = ArrayDeque<ExternalPcmSentence>()
    private val output = Mutex()
    private var writer: Job? = null
    private var lastBoundaryMs: Long? = null
    @Volatile private var current: ExternalPcmSentence? = null
    private val requests by lazy {
        ExternalPcmQueue(scope, audioCache::contains) { key, text, settings ->
            flow {
                val start = SystemClock.elapsedRealtime()
                val pcm = httpClient.synthesizeAsPcm(settings, text)
                emitAll(audioCache.writeThrough(key, pcm, cacheLimitBytes()))
                diagnostic("external_synthesis", SystemClock.elapsedRealtime() - start)
            }.flowOn(Dispatchers.IO)
        }
    }

    @Volatile
    private var activeUtteranceId: String? = null

    @Volatile
    private var activeCacheKey: String? = null

    @Volatile
    private var lastReportedFrame = -1L

    @Volatile
    private var pauseRequested = false

    override suspend fun initialize(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val settings = dataStoreManager.externalTtsSettings.first()
            when {
                !settings.enabled -> throw ExternalTtsException.InvalidConfiguration(
                    "External TTS is not enabled"
                )
                settings.consentVersion < ExternalTtsConfig.CONSENT_VERSION -> {
                    throw ExternalTtsException.InvalidConfiguration("External TTS consent is not accepted")
                }
                !settings.hasRequiredFields -> throw ExternalTtsException.InvalidConfiguration(
                    "External TTS requires base URL, model, and voice"
                )
            }
            ExternalTtsEndpointValidator.validate(settings.baseUrl, settings.allowHttp).getOrThrow()
            if (tokenStore.read() == null) throw ExternalTtsException.MissingApiKey
            audioCache.trimToLimit(cacheLimitBytes())
            Result.success(Unit)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            Result.failure(error)
        }
    }

    override suspend fun speak(text: String, utteranceId: String): Result<Unit> =
        speak(text, utteranceId, cacheKey = null, startFrame = 0L)

    override suspend fun speak(
        text: String,
        utteranceId: String,
        cacheKey: String?,
        startFrame: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        ensureAudioInitialized()
        withContext(engineDispatcher) {
            try {
                val settings = effectiveSettings()
                val key = audioCache.createKey(settings, text)
                val next = upcoming.firstOrNull()
                val sentence = if (next != null && next.id == utteranceId && next.key == key &&
                    startFrame == 0L && current?.done == true) {
                    upcoming.removeFirst()
                } else {
                    val keepPrepared = current?.done == true && upcoming.isEmpty() && current?.settings == settings
                    cancelCurrentSession()
                    if (!keepPrepared) clearPrefetch()
                    val frames = audioCache.frameCount(key)
                    val resume = if (key == cacheKey && frames > 0) startFrame.coerceIn(0L, frames - 1) else 0L
                    audioPlayer.setOnFocusLost {
                        pauseRequested = true
                        reportActiveProgressAsync()
                        renderActivity?.pause()
                        activeUtteranceId?.let { listener?.onPlaybackActivity(it, false) }
                        listener?.onPlaybackInterrupted()
                    }
                    audioPlayer.setAllowConcurrentPlayback(dataStoreManager.ttsAllowConcurrentPlayback.first())
                    if (!audioPlayer.prepare()) throw ExternalTtsException.Network(
                        IllegalStateException("Audio focus is unavailable")
                    )
                    ExternalPcmSentence(utteranceId, key, text, settings, resume).also { enqueue(it) }
                }
                current = sentence
                activeUtteranceId = utteranceId
                activeCacheKey = key
                lastReportedFrame = -1L
                sessionJob = scope.launch { observe(sentence, currentSessionId) }
                Result.success(Unit)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                Result.failure(error)
            }
        }
    }

    override suspend fun cacheKey(text: String): String? = withContext(Dispatchers.IO) {
        if (text.isBlank()) return@withContext null
        ensureAudioInitialized()
        withContext(engineDispatcher) {
            audioCache.createKey(effectiveSettings(), text)
        }
    }

    override fun currentPcmFrameOffset(): Long {
        if (!audioInit) return 0L
        return current?.offset(audioPlayer.renderedFrameOffset()) ?: 0L
    }

    override fun currentPcmFrameCount(): Long {
        val sentence = current ?: return 0L
        return sentence.end?.let { sentence.offset(it) } ?: audioCache.frameCount(sentence.key)
    }

    override val supportsQueuedPlayback = true
    override val maxQueuedUtterances = PREFETCH_DEPTH
    override val prefetchDepth = PREFETCH_DEPTH

    override suspend fun queueNext(text: String, utteranceId: String): Result<Unit> =
        withContext(engineDispatcher) {
            val settings = current?.settings
            if (settings == null || upcoming.size >= PREFETCH_DEPTH) {
                return@withContext Result.failure(IllegalStateException("No queue slot"))
            }
            val sentence = ExternalPcmSentence(utteranceId, audioCache.createKey(settings, text), text, settings)
            upcoming.addLast(sentence)
            enqueue(sentence)
            Result.success(Unit)
        }

    // A visual page turn must not flush the PCM already written for the next page.
    override suspend fun stopForPageTurn() = Unit

    override suspend fun prefetch(text: String) = prefetchAll(listOf(text))

    // Explicit pauses use synthesis lookahead only. Do not write across the requested gap.
    override suspend fun prefetchAll(texts: List<String>) {
        ensureAudioInitialized()
        withContext(engineDispatcher) {
            val settings = current?.settings ?: return@withContext
            val wanted = texts.take(PREFETCH_DEPTH).associateBy { audioCache.createKey(settings, it) }
            requests.retain(wanted.keys)
            for ((key, text) in wanted) {
                if (key != current?.key) requests.prepare(key, text, settings)
            }
        }
    }

    override suspend fun pause() {
        if (!audioInit) return
        withContext(engineDispatcher) {
            pauseRequested = true
            renderActivity?.pause()
            audioPlayer.pause()
            activeUtteranceId?.let { listener?.onPlaybackActivity(it, false) }
            reportActiveProgress()
        }
    }

    override suspend fun resume(): Boolean {
        if (!audioInit) return false
        return withContext(engineDispatcher) {
            if (sessionJob?.isActive != true) return@withContext false
            pauseRequested = false
            audioPlayer.resume()
        }
    }

    override suspend fun stop() {
        if (!audioInit) return
        withContext(engineDispatcher) {
            reportActiveProgress()
            cancelCurrentSession()
            clearPrefetch()
        }
    }

    override suspend fun setSpeechRate(rate: Float) {
        ensureAudioInitialized()
        withContext(engineDispatcher) {
            audioPlayer.setPlaybackRate(rate)
        }
    }

    override suspend fun setPitch(pitch: Float) {
        // OpenAI Speech and MiMo Chat expose no reliable pitch parameter.
    }

    override suspend fun applyProsody(rate: Float?, pitch: Float?) {
        setSpeechRate(rate ?: 1f)
    }

    override fun setListener(listener: TtsPlaybackListener) {
        this.listener = listener
    }

    override fun shutdown() {
        if (!audioInit) return
        val finalProgress = kotlinx.coroutines.runBlocking {
            withContext(engineDispatcher) {
                val snapshot = activeProgressSnapshot()
                cancelCurrentSession()
                clearPrefetch()
                snapshot
            }
        }
        finalProgress?.let { progress ->
            listener?.onProgress(progress.utteranceId, progress.cacheKey, progress.frameOffset)
        }
        scope.cancel()
        audioThread.quitSafely()
    }

    suspend fun testConnection(): Result<Unit> = withContext(Dispatchers.IO) {
        httpClient.testConnection(dataStoreManager.externalTtsSettings.first())
    }

    // Serialize writes, never network requests. An unadopted sentence cannot publish callbacks.
    private fun enqueue(sentence: ExternalPcmSentence) {
        val previous = writer
        val key = sentence.key
        if (current?.key != key && upcoming.none { it !== sentence && it.key == key }) {
            requests.prepare(key, sentence.text, sentence.settings)
        }
        val job = scope.launch {
            previous?.join()
            if (current?.failure != null || upcoming.takeWhile { it !== sentence }.any { it.failure != null }) return@launch
            try {
                val read = audioCache.open(key, sentence.resume)
                val pending = requests.claim(key)
                diagnostic("external_pcm", cacheHit = read != null)
                read.use {
                    val chunks = if (read != null) {
                        pending?.cancel()
                        read.chunks
                    } else {
                        if (pending == null) requests.prepare(key, sentence.text, sentence.settings)
                        (pending ?: requests.claim(key) ?: throw ExternalTtsException.InvalidAudio).chunks
                    }
                    chunks.collect { chunk ->
                        output.withLock {
                            if (sentence.start == null) sentence.start = audioPlayer.writtenFrameCount()
                            if (!audioPlayer.write(chunk)) throw ExternalTtsException.InvalidAudio
                        }
                    }
                }
                if (sentence.start == null) throw ExternalTtsException.InvalidAudio
                sentence.end = audioPlayer.writtenFrameCount()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                sentence.failure = error
            }
        }
        writer = job
        sentence.job = job
    }

    private suspend fun observe(sentence: ExternalPcmSentence, sessionId: Long) {
        val activity = RenderedAudioActivity(SystemClock::elapsedRealtime, sentence.resume)
        renderActivity = activity
        var started = false
        var lastHead = audioPlayer.renderedFrameOffset()
        var advancedAt = SystemClock.elapsedRealtime()
        var progressAt = advancedAt
        try {
            while (current === sentence) {
                val head = audioPlayer.renderedFrameOffset()
                val now = SystemClock.elapsedRealtime()
                if (head != lastHead || pauseRequested) {
                    lastHead = head
                    advancedAt = now
                }
                if (!pauseRequested) {
                    sentence.failure?.let { throw it }
                    val frame = sentence.offset(head)
                    activity.update(frame, false)?.let { active ->
                        if (active && !started) {
                            started = true
                            lastBoundaryMs?.let { diagnostic("external_boundary_observed", now - it) }
                            listener?.onStart(sentence.id)
                        }
                        listener?.onPlaybackActivity(sentence.id, active)
                    }
                    if (sentence.finished(head)) {
                        lastBoundaryMs = now
                        reportActiveProgress(sessionId, force = true)
                        if (pauseRequested) continue
                        sentence.done = true
                        listener?.onPlaybackActivity(sentence.id, false)
                        listener?.onDone(sentence.id)
                        return
                    }
                    if (started && now - progressAt >= PROGRESS_INTERVAL_MS) {
                        reportActiveProgress(sessionId)
                        progressAt = now
                    }
                    if (sentence.end != null && now - advancedAt >= 80L && output.tryLock()) {
                        try { audioPlayer.primeIfStalled(head) } finally { output.unlock() }
                        advancedAt = now
                    }
                }
                delay(5)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            if (current === sentence) {
                listener?.onError(sentence.id, error)
            }
        }
    }

    private fun diagnostic(event: String, duration: Long? = null, cacheHit: Boolean? = null) {
        if (!BuildConfig.DIAGNOSTIC_BUILD) return
        DiagnosticLoggerRegistry.logger?.log("tts", event, durationMs = duration,
            attributes = if (cacheHit == null) emptyMap() else mapOf("cacheHit" to cacheHit))
    }

    private data class ProgressSnapshot(
        val utteranceId: String,
        val cacheKey: String,
        val frameOffset: Long
    )

    private fun activeProgressSnapshot(): ProgressSnapshot? {
        val utteranceId = activeUtteranceId ?: return null
        val cacheKey = activeCacheKey ?: return null
        return ProgressSnapshot(
            utteranceId = utteranceId,
            cacheKey = cacheKey,
            frameOffset = currentPcmFrameOffset()
        )
    }

    private suspend fun reportActiveProgress(sessionId: Long? = null, force: Boolean = false) {
        if (sessionId != null && sessionId != currentSessionId) return
        val utteranceId = activeUtteranceId ?: return
        val cacheKey = activeCacheKey ?: return
        val frame = currentPcmFrameOffset()
        if (!force && frame == lastReportedFrame) return
        lastReportedFrame = frame
        withContext(Dispatchers.Main) {
            if (sessionId == null || sessionId == currentSessionId) {
                listener?.onProgress(utteranceId, cacheKey, frame)
            }
        }
    }

    private fun reportActiveProgressAsync() {
        if (activeUtteranceId == null || activeCacheKey == null) return
        scope.launch { reportActiveProgress(force = true) }
    }

    private suspend fun effectiveSettings(): ExternalTtsSettings {
        return dataStoreManager.externalTtsSettings.first().normalized()
    }

    private suspend fun cacheLimitBytes(): Long =
        dataStoreManager.externalTtsCacheLimitMb.first().toLong() * BYTES_PER_MEBIBYTE

    private fun cancelCurrentSession() {
        current?.job?.cancel()
        upcoming.forEach { it.job?.cancel() }
        upcoming.clear()
        current = null
        writer = null
        lastBoundaryMs = null
        renderActivity = null
        activeUtteranceId?.let { listener?.onPlaybackActivity(it, false) }
        sessionJob?.cancel()
        sessionJob = null
        currentSessionId++
        pauseRequested = false
        audioPlayer.stop()
        activeUtteranceId = null
        activeCacheKey = null
        lastReportedFrame = -1L
    }

    private fun clearPrefetch() = requests.retain(emptySet())

    private companion object {
        const val PROGRESS_INTERVAL_MS = 500L

        /** Several short sentences can finish faster than one MiMo request returns. */
        const val PREFETCH_DEPTH = 3
        const val BYTES_PER_MEBIBYTE = 1_048_576L
    }
}
