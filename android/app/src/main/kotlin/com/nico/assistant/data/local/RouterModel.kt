// SPDX-License-Identifier: GPL-3.0-or-later
package com.nico.assistant.data.local

import android.content.Context
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.nico.assistant.data.tool.ToolDispatcher
import com.nico.assistant.data.tool.missing
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

// The router: FunctionGemma 270M fine-tuned on Nico's tools. It turns one utterance into one tool
// call and never writes prose; the sentence the user hears comes from the tool (ToolDispatcher).
//
// Every utterance gets a fresh Conversation, so there is no cache to go stale. The only memory is
// the previous request, sent as a context line when the next one comes soon after (routerInput).
// The prompt carries no tool declarations: the fine-tune memorised the tool set, which keeps a
// request near 50 prompt tokens instead of 1,100 (3 s of prefill on a Galaxy S22).
//
// CPU only: 270M bundles emit <pad> on the GPU backend.
@Singleton
class RouterModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fileManager: ModelFileManager,
    private val dispatcher: ToolDispatcher,
    private val toolPreferences: ToolPreferences,
) {
    sealed class Chunk {
        data class Token(val text: String) : Chunk()
        data class Done(val totalText: String) : Chunk()
    }

    private val initLock = Mutex()
    // One turn at a time across the chat screen, the voice overlay and the benchmark.
    private val generationLock = Mutex()
    private var engine: Engine? = null
    @Volatile private var active: Conversation? = null
    // Guarded by generationLock.
    private var previous: String? = null
    private var previousAt = 0L
    private var previousAsked = false

    fun isLoaded(): Boolean = engine != null

    fun activeBackend(): String = if (isLoaded()) "cpu" else "uninit"

    suspend fun preload() {
        ensureLoaded()
    }

    // The whole function runs on IO: callers arrive from Main and engine init reads 290 MB.
    private suspend fun ensureLoaded(): Engine = withContext(Dispatchers.IO) {
        initLock.withLock {
            engine?.let { return@withLock it }
            check(fileManager.isModelPresent()) {
                "Router model not present at ${fileManager.modelFile.absolutePath}; download must complete first."
            }
            val started = System.currentTimeMillis()
            val handle = Engine(
                EngineConfig(
                    modelPath = fileManager.modelFile.absolutePath,
                    backend = Backend.CPU(),
                    maxNumTokens = MAX_TOKENS,
                    cacheDir = context.cacheDir.absolutePath,
                ),
            ).also { it.initialize() }
            Timber.i("Router ready in ${System.currentTimeMillis() - started}ms")
            engine = handle
            handle
        }
    }

    // Emits the spoken reply once, as Token then Done (the contract the chat UI and TTS consume).
    // withContext = false for requests that are not part of a conversation (the benchmark).
    fun generate(prompt: String, withContext: Boolean = true): Flow<Chunk> = flow {
        generationLock.withLock {
            val handle = ensureLoaded()
            val now = SystemClock.elapsedRealtime()
            val alone = routerInput(null, 0, prompt, now)
            val withPrevious = if (withContext) routerInput(previous, previousAt, prompt, now) else alone
            val hasPrevious = withPrevious != alone
            var call = if (hasPrevious && previousAsked) null else route(handle, alone)
            if (hasPrevious && needsContext(previousAsked, call)) call = route(handle, withPrevious)
            if (withContext) {
                previous = prompt
                previousAt = now
                previousAsked = call != null && call.name != "answer_web" && missing(call.name, call.args) != null
            }
            val spoken = when {
                // Anything that is not a call is treated like a request Nico has no tool for.
                // answer_web and calculate take no arguments from the model: the question is the utterance.
                call == null || call.name == "answer_web" -> dispatcher.run("answer_web", mapOf("query" to prompt))
                call.name == "calculate" -> dispatcher.run("calculate", mapOf("query" to prompt))
                else -> dispatcher.run(call.name, call.args)
            }
            emit(Chunk.Token(spoken))
            emit(Chunk.Done(spoken))
        }
    }.flowOn(Dispatchers.IO)

    private fun route(handle: Engine, input: String): RouterCall? {
        val started = System.currentTimeMillis()
        // No tools are declared, so the runtime renders just the developer and user turns: the
        // prompt the model was trained on. (A raw Session would wrap our text in a second user turn.)
        val conversation = handle.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(
                    listOf(Content.Text(routerInstruction(toolPreferences.obsidianEnabled.value))),
                ),
                // Greedy: routing is classification, sampling only adds wrong answers.
                samplerConfig = SamplerConfig(1, 1.0, 0.0, 0),
                automaticToolCalling = false,
            ),
        )
        active = conversation
        val message = try {
            conversation.sendMessage(input)
        } finally {
            active = null
            conversation.close()
        }
        val reply = message.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
        // The runtime may hand the call back parsed or as text, depending on the bundle.
        val call = message.toolCalls.firstOrNull()?.let { RouterCall(it.name, it.arguments) } ?: parseRouterCall(reply)
        Timber.i("Routed ${input.replace('\n', '|')} in ${System.currentTimeMillis() - started}ms: $call text=$reply")
        return call
    }

    fun cancel() {
        try {
            active?.cancelProcess()
        } catch (e: Exception) {
            Timber.w(e, "cancelProcess failed")
        }
    }

    fun close() {
        engine?.close()
        engine = null
    }

    private companion object {
        // A prompt is about 50 tokens and a call under 60; the cap also bounds a runaway reply.
        const val MAX_TOKENS = 512
    }
}
