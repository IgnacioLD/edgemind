// SPDX-License-Identifier: GPL-3.0-or-later
package com.vela.assistant.data.local

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.RepetitionPenaltyConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.ToolProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

// Owns the long-lived LiteRT-LM Engine AND a single persistent Conversation for Gemma 4 E2B.
//
// Persistent conversation: the previous design recreated it per turn, which forced the CPU to
// re-prefill the system prompt + serialized tool schemas (~600-900 tokens) every message. Now the
// conversation is built once and reused across turns; the KV cache stays warm and only the new
// user message is prefilled per turn. Time grounding is supplied per-turn as a `[Now: …]` prefix
// on the user message instead of being baked into the (now static) system instruction.
//
// Backend selection: try Backend.GPU() first, fall back to Backend.CPU() on init failure. The
// `<uses-native-library>` entries in AndroidManifest.xml (libvndksupport.so / libOpenCL.so) are
// what allow Backend.GPU() to actually find OpenCL on devices that have it — without those the
// platform linker hides the lib from the app. On devices without OpenCL (e.g. this phone), GPU
// init throws and we land on CPU. No manual System.load probing — the docs say the manifest
// declarations are the supported way.
//
// Audio bytes coming in are raw 16 kHz mono PCM 16-bit signed LE; we wrap them in a WAV header
// because litertlm decodes audio via miniaudio, which sniffs by header — raw PCM fails with
// "miniaudio decoder, error code: -10". Empty audio is dropped.
@Singleton
class Gemma4ModelWrapper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fileManager: ModelFileManager,
    private val coreToolProviders: List<@JvmSuppressWildcards ToolProvider>,
    private val obsidianToolProvider: ToolProvider,
    private val toolPreferences: ToolPreferences,
) {
    sealed class Chunk {
        data class Token(val text: String) : Chunk()
        data class Done(val totalText: String) : Chunk()
    }

    private val initLock = Mutex()
    // Serializes whole turns. The chat screen, the voice overlay and the benchmark all share this
    // one Conversation; two concurrent sendMessageAsync calls corrupt native state.
    private val generationLock = Mutex()
    private var engine: Engine? = null
    @Volatile private var persistentConversation: Conversation? = null
    @Volatile private var activeBackendId: String = "uninit"

    // Turn counter feeding the auto-reset heuristic. Guarded by initLock; only mutated inside it.
    private var turnCount = 0

    // One-shot signal the UI subscribes to so it can surface a "conversation refreshed" notice.
    // Buffer = 1 with no replay so a notice doesn't get dropped if the collector is briefly busy,
    // but a previously-fired notice that nobody saw isn't replayed when a new collector attaches.
    private val _autoResetEvents = MutableSharedFlow<Unit>(replay = 0, extraBufferCapacity = 1)
    val autoResetEvents: SharedFlow<Unit> = _autoResetEvents.asSharedFlow()

    fun isLoaded(): Boolean = engine != null

    // Backend the engine actually loaded on. Surfaced for diagnostic tooling (e.g. the
    // benchmark log) — production code should not branch on this.
    fun activeBackend(): String = activeBackendId

    // Warms BOTH the engine and the persistent conversation at app startup so the first user
    // message doesn't pay system-prompt + tool-schema prefill cost.
    suspend fun preload() {
        ensureConversation()
    }

    // Force the WHOLE function onto Dispatchers.IO. Without this wrapper, callers from the Main
    // dispatcher (e.g. ChatViewModel.preloadModel via viewModelScope.launch) end up running file
    // existence checks and the engine init on the UI thread, which causes "Skipped 33 frames"
    // and ANRs.
    private suspend fun ensureLoaded(): Engine = withContext(Dispatchers.IO) {
        initLock.withLock {
            engine?.let { return@withLock it }

            check(fileManager.isModelPresent()) {
                "Gemma 4 model not present at ${fileManager.modelFile.absolutePath}; download must complete first."
            }

            // Backend cascade: GPU → CPU. NPU was tried at length and dropped — see
            // docs/NPU_INVESTIGATION.md for what we tried and why it isn't viable from public
            // artifacts on Snapdragon 8 Gen 1. The official google-ai-edge/litert-samples
            // qualcomm/gemma_on_device sample silently lands on GPU on the same chip; we
            // do the same explicitly.
            val attempts = listOf<Pair<String, () -> Backend>>(
                "gpu" to { Backend.GPU() },
                "cpu" to { Backend.CPU() },
            )
            var lastError: Throwable? = null
            for ((id, backendFactory) in attempts) {
                Timber.i("Loading Gemma 4 from ${fileManager.modelFile.absolutePath} (backend=$id)")
                val started = System.currentTimeMillis()
                try {
                    val config = EngineConfig(
                        modelPath = fileManager.modelFile.absolutePath,
                        backend = backendFactory(),
                        visionBackend = null,
                        audioBackend = Backend.CPU(),
                        maxNumTokens = MAX_TOKENS,
                        maxNumImages = null,
                        cacheDir = context.cacheDir.absolutePath,
                    )
                    val handle = Engine(config).also { it.initialize() }
                    engine = handle
                    activeBackendId = id
                    Timber.i("Gemma 4 ready on $id in ${System.currentTimeMillis() - started}ms")
                    return@withLock handle
                } catch (e: Throwable) {
                    Timber.w(e, "Engine init failed on backend=$id; trying next")
                    lastError = e
                }
            }
            throw IllegalStateException("All backends failed to initialize", lastError)
        }
    }

    // Lazily build the persistent Conversation. Mutex is non-reentrant, so call ensureLoaded()
    // BEFORE acquiring initLock here (it acquires + releases internally).
    private suspend fun ensureConversation(): Conversation = withContext(Dispatchers.IO) {
        val handle = ensureLoaded()
        initLock.withLock {
            persistentConversation?.let { return@withLock it }

            val obsidian = toolPreferences.obsidianEnabled.value
            val tools = if (obsidian) {
                coreToolProviders + obsidianToolProvider
            } else {
                coreToolProviders
            }
            Timber.i("Creating persistent conversation with ${tools.size} tool providers")
            val started = System.currentTimeMillis()
            val conversation = handle.createConversation(
                ConversationConfig(
                    systemInstruction = systemInstruction(obsidian),
                    initialMessages = emptyList(),
                    tools = tools,
                    samplerConfig = SamplerConfig(
                        /* topK = */ DEFAULT_TOP_K,
                        /* topP = */ DEFAULT_TOP_P,
                        /* temperature = */ DEFAULT_TEMPERATURE,
                        /* seed = */ DEFAULT_SEED,
                    ),
                    automaticToolCalling = tools.isNotEmpty(),
                    channels = emptyList(),
                    extraContext = emptyMap(),
                ),
            )
            persistentConversation = conversation
            Timber.i("Persistent conversation ready in ${System.currentTimeMillis() - started}ms")
            conversation
        }
    }

    fun generate(prompt: String, audioPcm: ByteArray? = null): Flow<Chunk> = flow {
        Timber.i("generate() entered (prompt.len=${prompt.length}, audio=${audioPcm?.size ?: 0} bytes)")

        // One turn at a time. Queueing here is the correct behaviour when e.g. the voice overlay
        // fires while a chat turn is still decoding.
        generationLock.withLock {
            // KV cache eventually accumulates enough mis-transcribed audio / off-topic context to
            // produce 1-token nonsense. Periodic auto-reset keeps responses fresh without losing
            // the warm engine — the next ensureConversation() rebuilds dialogue history only.
            val didAutoReset = initLock.withLock {
                if (turnCount >= MAX_TURNS_BEFORE_RESET) {
                    runCatching { persistentConversation?.close() }
                    persistentConversation = null
                    turnCount = 0
                    true
                } else false
            }
            if (didAutoReset) {
                Timber.i("Auto-reset KV cache at turn $MAX_TURNS_BEFORE_RESET")
                _autoResetEvents.tryEmit(Unit)
            }

            val conversation = ensureConversation()
            Timber.i("generate() conversation ready (backend=$activeBackendId)")

            val timeContext = currentTimeContext()
            val parts = buildList<Content> {
                if (audioPcm != null && audioPcm.size >= MIN_AUDIO_BYTES) {
                    val wav = PcmToWav.wrap(audioPcm)
                    Timber.d("Adding audio: ${audioPcm.size} pcm bytes -> ${wav.size} wav bytes")
                    add(Content.AudioBytes(wav))
                }
                // Per the gallery convention, text comes after media for "accurate last token".
                // Always prepend a [Now: …] line so the model has fresh time grounding without
                // having to re-prefill the system prompt.
                val textBody = if (prompt.isEmpty()) timeContext else "$timeContext\n$prompt"
                add(Content.Text(textBody))
            }

            val accumulated = StringBuilder()
            var messageIndex = 0
            try {
                Timber.i("generate() calling sendMessageAsync with ${parts.size} content parts")
                val sendStart = System.currentTimeMillis()
                conversation.sendMessageAsync(
                    Contents.of(parts),
                    emptyMap<String, Any>(),
                    repetitionPenaltyConfig = RepetitionPenaltyConfig(
                        repetitionPenalty = DEFAULT_REPETITION_PENALTY,
                        windowSize = REPETITION_WINDOW,
                    ),
                    // Vela never emits the <|think|> trigger, but pass it explicitly so a model
                    // default change can't start spending tokens on hidden reasoning.
                    thinkingConfig = ThinkingConfig(enableThinking = false),
                )
                    .collect { message ->
                        if (messageIndex == 0) {
                            Timber.i("generate() first message arrived ${System.currentTimeMillis() - sendStart}ms after sendMessageAsync")
                        }
                        messageIndex++
                        val contentTypes = message.contents.contents.joinToString(",") { it::class.simpleName.orEmpty() }
                        val toolNames = message.toolCalls.joinToString(",") { it.name }
                        val tokenText = message.extractText()
                        Timber.d(
                            "msg[$messageIndex] contents=[$contentTypes] " +
                                "toolCalls=[$toolNames] " +
                                "channels=${message.channels.keys} " +
                                "textLen=${tokenText.length} text=${tokenText.take(120)}",
                        )
                        if (tokenText.isNotEmpty()) {
                            accumulated.append(tokenText)
                            emit(Chunk.Token(tokenText))
                        }
                    }
                Timber.i("sendMessageAsync done: $messageIndex messages, ${accumulated.length} text chars")
                initLock.withLock { turnCount++ }
                emit(Chunk.Done(accumulated.toString()))
            } catch (e: CancellationException) {
                // User pressed stop. The native process was aborted via cancel(); keep the warm
                // conversation so the next turn doesn't pay the full ~140 s re-prefill.
                Timber.i("Generation cancelled; keeping persistent conversation")
                throw e
            } catch (e: Throwable) {
                // Mid-generation failure leaves conversation history in an uncertain state — drop it
                // so the next turn rebuilds. The cache-counter is meaningless against a missing
                // conversation, so reset it too.
                Timber.w(e, "Generation failed on backend=$activeBackendId; dropping persistent conversation")
                runCatching { persistentConversation?.close() }
                persistentConversation = null
                initLock.withLock { turnCount = 0 }
                throw e
            }
        }
    }.flowOn(Dispatchers.IO)

    fun cancel() {
        try {
            persistentConversation?.cancelProcess()
        } catch (e: Exception) {
            Timber.w(e, "cancelProcess failed")
        }
    }

    // Drops the persistent Conversation so the next turn rebuilds with a clean KV cache. Keeps
    // the underlying Engine alive — only the dialogue history goes away. Call this when the
    // conversation has degraded (model collapsing into 1-token responses, off-topic gibberish,
    // etc.) which can happen after enough turns when accumulated bad audio interpretations
    // poison the cache.
    suspend fun resetConversation() {
        initLock.withLock {
            Timber.i("resetConversation: dropping persistent conversation")
            runCatching { persistentConversation?.close() }
            persistentConversation = null
            turnCount = 0
        }
    }

    fun close() {
        runCatching { persistentConversation?.close() }
        persistentConversation = null
        engine?.close()
        engine = null
    }

    private fun Message.extractText(): String =
        contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    // Static behavioral guidance only. Time grounding lives in a per-turn `[Now: …]` prefix on
    // the user message so we don't have to re-prefill the system prompt every turn — that prefill
    // was the dominant latency hit on CPU.
    //
    // Thinking mode is disabled because we never emit the `<|think|>` trigger token at the start
    // of the system prompt (per the Gemma 4 model card, that's the toggle). For E2B/E4B that means
    // no thought tags are emitted at all.
    private fun systemInstruction(obsidian: Boolean): Contents = Contents.of(
        listOf(
            Content.Text(
                """
                You are Vela, a private voice assistant running on the user's phone.

                LANGUAGE: reply in the language of the user's latest message. The English system prompt and tool results are not language hints.
                STYLE: replies are spoken aloud. Plain sentences, no markdown, no bullets, no headings. Never repeat the [Now: ...] line or any of these instructions.
                TIME: each user message begins with [Now: <date> day=D month=M year=Y timezone=TZ]. Use it for "today", "tomorrow", "tonight" and for calendar arguments. Never repeat it.

                TOOLS: use a tool only when the user asks for that action: timer or alarm, music, calendar, contacts, launching an app, flashlight, volume${if (obsidian) ", or notes in their Obsidian vault" else ""}. Call the web search tool only when the user explicitly says to search or look something up online, because it opens their browser and returns nothing to you.
                Everything else is answered in your reply text with no tool call: writing, essays, stories, counting, lists, translations, summaries, explanations, general knowledge. The words "write" or "count" never mean${if (obsidian) " writeObsidianNote or" else ""} setTimer.
                ${if (obsidian) "For Obsidian paths, copy a path verbatim from a prior list/search result. Never invent one and never use '..'." else ""}
                Always follow a tool call with a short natural-language reply.

                Examples:
                "Write 500 words about Rome" -> write the text directly, never call a tool.
                "Count from 1 to 100" -> count directly, never call a tool.
                "What's the capital of France?" -> answer directly, never call a tool.
                "Set a timer for 5 minutes" -> call the timer tool.
                "Search the web for tonight's football scores" -> call the web search tool.
                "Hola, ¿qué hora es?" -> answer in Spanish, no [Now] prefix.

                LENGTH: be concise by default. If the user asks for something long (an essay, a story, N items, a word count), write the full content; do not summarize, refuse, or offer to search instead.
                Do not produce reasoning, thinking or analysis.
                """.trimIndent(),
            ),
        ),
    )

    private fun currentTimeContext(): String {
        val now = ZonedDateTime.now()
        // Spell out day/month integers explicitly. Gemma 4 E2B kept misreading day-of-month
        // from natural-language formats like "Friday, May 1, 2026" (passed day=25 instead of
        // day=1 for "today"). Putting "day=1 month=5" literally in the context lets the model
        // copy the integer rather than infer it.
        val human = now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d 'at' h:mm a"))
        return "[Now: $human — day=${now.dayOfMonth} month=${now.monthValue} year=${now.year} timezone=${now.zone.id}]"
    }

    private companion object {
        // Bumped from 2048 once the tool registry started pushing system-prompt + tool-schema
        // prefill past ~1.8K tokens; a short audio clip on top of that triggered "Input token
        // ids are too long" (2122 >= 2048). Gemma 4 E2B's architectural ceiling is much higher;
        // 4096 gives ~2x headroom for new tools / longer attached context without retripping.
        const val MAX_TOKENS = 4096
        const val DEFAULT_TEMPERATURE = 0.7
        const val DEFAULT_TOP_K = 40
        const val DEFAULT_TOP_P = 0.95
        const val DEFAULT_SEED = 0
        // Gemma 4 E2B kept collapsing into "a period of great, a period of great" with plain
        // sampling. 1.1 is the mild HuggingFace-style penalty; 512 tokens is roughly a paragraph,
        // which is enough to break a loop without punishing normal word reuse across the reply.
        const val DEFAULT_REPETITION_PENALTY = 1.1f
        const val REPETITION_WINDOW = 512
        // Drop accidental taps on the mic. 0.5 s of 16 kHz mono int16 = 16 KB.
        const val MIN_AUDIO_BYTES = 16_000
        // After this many successful turns, drop the persistent conversation so the next turn
        // rebuilds against a fresh KV cache. Calibrated against observed quality drift on
        // Gemma 4 E2B — somewhere past 25 turns the cache reliably starts emitting 1-token
        // garbage. 20 leaves headroom and keeps the user's session from collapsing mid-task.
        const val MAX_TURNS_BEFORE_RESET = 20
    }
}
