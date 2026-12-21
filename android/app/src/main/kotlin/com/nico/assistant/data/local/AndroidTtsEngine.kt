package com.nico.assistant.data.local

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

// Speaks replies with the Piper voice for the app language when it is downloaded, and with the
// platform TTS engine otherwise.
// Lazy: doesn't initialize TextToSpeech until first speak() call.
@Singleton
class AndroidTtsEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val lang: AppLanguage,
    private val piper: PiperVoice,
) {
    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var ready = false
    // Set when the engine refuses to initialise (missing engine on the device) or never calls
    // back. Callers suspend on speech, so they must be released instead of hanging forever.
    @Volatile private var unavailable = false
    private val initLock = Any()
    private val pendingInit = mutableListOf<() -> Unit>()
    private val pendingCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private val idCounter = AtomicInteger()

    fun speak(text: String, onDone: (() -> Unit)? = null) {
        if (text.isBlank()) {
            onDone?.invoke()
            return
        }
        ensureInitialized {
            if (!ready) {
                onDone?.invoke()
                return@ensureInitialized
            }
            val id = "nico-${idCounter.incrementAndGet()}"
            if (onDone != null) pendingCallbacks[id] = onDone
            tts?.stop()
            val queued = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
            if (queued == TextToSpeech.ERROR) pendingCallbacks.remove(id)?.invoke()
        }
    }

    // Coroutine convenience: suspends until the utterance finishes (or the engine gives up).
    // Used by the VoiceInteractionSession to choreograph the loading ack and the final reply.
    suspend fun speakAndAwait(text: String) {
        if (text.isBlank()) return
        if (piper.isAvailable()) return piper.speak(text)
        withTimeoutOrNull(AWAIT_TIMEOUT_MS) {
            suspendCancellableCoroutine<Unit> { cont ->
                speak(text) { if (cont.isActive) cont.resume(Unit) }
            }
        }
    }

    // Speaks a reply in the app language and returns when it has finished playing.
    suspend fun speakReplyAndAwait(text: String) {
        if (text.isBlank()) return
        if (piper.isAvailable()) return piper.speak(text)
        val locale = lang.locale
        withTimeoutOrNull(AWAIT_TIMEOUT_MS) {
            suspendCancellableCoroutine<Unit> { cont ->
                ensureInitialized {
                    if (!ready) {
                        if (cont.isActive) cont.resume(Unit)
                        return@ensureInitialized
                    }
                    applyLanguageOrFallback(locale)
                    val id = "nico-${idCounter.incrementAndGet()}"
                    pendingCallbacks[id] = { if (cont.isActive) cont.resume(Unit) }
                    tts?.stop()
                    val queued = tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
                    if (queued == TextToSpeech.ERROR) pendingCallbacks.remove(id)?.invoke()
                }
            }
        }
    }

    private fun applyLanguageOrFallback(locale: Locale) {
        val handle = tts ?: return
        val result = handle.setLanguage(locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Timber.w("TTS locale ${locale.toLanguageTag()} unavailable (result=$result); falling back to en-US")
            handle.setLanguage(Locale.US)
        }
    }

    fun stop() {
        // Resolve pending awaiters instead of dropping them: a caller suspended in speakAndAwait
        // would otherwise never resume.
        piper.stop()
        val callbacks = pendingCallbacks.values.toList()
        pendingCallbacks.clear()
        tts?.stop()
        callbacks.forEach { it() }
    }

    fun shutdown() {
        pendingCallbacks.clear()
        synchronized(initLock) {
            pendingInit.clear()
            ready = false
            unavailable = false
        }
        tts?.stop()
        tts?.shutdown()
        tts = null
    }

    // Confirmation chime: tells the user Nico has the request before the reply is ready.
    // Synthesized once into 16-bit PCM and played one-shot through a STATIC AudioTrack.
    fun playConfirmChime() {
        try {
            val pcm = chimePcm
            val track = AudioTrack(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(CHIME_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
                pcm.size * 2,
                AudioTrack.MODE_STATIC,
                AudioManager.AUDIO_SESSION_ID_GENERATE,
            )
            track.write(pcm, 0, pcm.size)
            track.play()
            chimeReleaseHandler.postDelayed({
                runCatching { track.stop() }
                runCatching { track.release() }
            }, CHIME_MS + 150L)
        } catch (t: Throwable) {
            Timber.w(t, "playConfirmChime failed")
        }
    }

    private val chimeReleaseHandler by lazy { Handler(Looper.getMainLooper()) }

    private val chimePcm: ShortArray by lazy { synthesizeChime() }

    // A soft rising fifth, A4 then E5: each note a warm bell (the fundamental plus overtones that die
    // out first) with a gentle attack and an exponential tail, the second struck before the first
    // fades. Lower and quieter than a UI beep, so it confirms without startling.
    private fun synthesizeChime(): ShortArray {
        val rate = CHIME_SAMPLE_RATE
        val total = rate * CHIME_MS / 1000
        val mix = DoubleArray(total)
        for ((startMs, hz) in listOf(0 to 440.0, 90 to 659.25)) {
            val start = rate * startMs / 1000
            for (i in 0 until total - start) {
                val t = i.toDouble() / rate
                val tone = sin(2 * PI * hz * t) +
                    0.3 * sin(4 * PI * hz * t) * exp(-t / 0.05) +
                    0.1 * sin(6 * PI * hz * t) * exp(-t / 0.03)
                mix[start + i] += tone * minOf(1.0, t / 0.012) * exp(-t / 0.11)
            }
        }
        val gain = CHIME_PEAK / mix.maxOf { abs(it) }
        val fade = rate * 0.02
        return ShortArray(total) { i ->
            (mix[i] * gain * minOf(1.0, (total - i) / fade) * Short.MAX_VALUE).toInt().toShort()
        }
    }

    private companion object {
        const val CHIME_SAMPLE_RATE = 44_100
        const val CHIME_MS = 420
        const val CHIME_PEAK = 0.2
        // Upper bound on TTS initialisation. Real devices report back in well under a second.
        const val INIT_TIMEOUT_MS = 5_000L
        // Safety net for an engine that accepts speak() but never fires onDone. Long enough for
        // any real reply, short enough that a wedged engine can't freeze the assistant for good.
        const val AWAIT_TIMEOUT_MS = 60_000L
    }

    private fun ensureInitialized(onReady: () -> Unit) {
        synchronized(initLock) {
            if (ready || unavailable) {
                onReady()
                return
            }
            pendingInit += onReady
            if (tts != null) return // init already in flight; the callback will drain the queue

            tts = TextToSpeech(context) { status ->
                synchronized(initLock) {
                    if (status == TextToSpeech.SUCCESS) {
                        // Hardcoded to English while the app is English-only. If we re-introduce
                        // localized voices we'd flip back to Locale.getDefault() with this as fallback.
                        val result = tts?.setLanguage(Locale.US)
                        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                            Timber.w("TTS US English unavailable on this device")
                        }
                        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}
                            override fun onDone(utteranceId: String?) {
                                utteranceId?.let { pendingCallbacks.remove(it)?.invoke() }
                            }
                            @Deprecated("Required by base class")
                            override fun onError(utteranceId: String?) {
                                utteranceId?.let { pendingCallbacks.remove(it)?.invoke() }
                            }
                            override fun onError(utteranceId: String?, errorCode: Int) {
                                utteranceId?.let { pendingCallbacks.remove(it)?.invoke() }
                            }
                        })
                        ready = true
                    } else {
                        Timber.e("TTS init failed: status=$status")
                        unavailable = true
                    }
                    drainInitQueue()
                }
            }

            // The TextToSpeech callback is not guaranteed if the engine process dies. Without this
            // the loading ack would leave the voice overlay stuck forever.
            initHandler.postDelayed({
                synchronized(initLock) {
                    if (!ready) {
                        Timber.w("TTS init timed out")
                        unavailable = true
                        drainInitQueue()
                    }
                }
            }, INIT_TIMEOUT_MS)
        }
    }

    // Caller must hold initLock.
    private fun drainInitQueue() {
        val callbacks = pendingInit.toList()
        pendingInit.clear()
        callbacks.forEach { it() }
    }

    private val initHandler by lazy { Handler(Looper.getMainLooper()) }
}
