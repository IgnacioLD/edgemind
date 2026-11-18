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
import com.google.ai.edge.litertlm.OpenApiTool
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ToolProvider
import com.google.ai.edge.litertlm.tool
import com.vela.assistant.data.tool.ToolDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

// The router: FunctionGemma 270M fine-tuned on Vela's tools. It turns one utterance into one tool
// call and never writes prose; the sentence the user hears comes from the tool (ToolDispatcher).
//
// Every utterance gets a fresh Conversation, so there is no dialogue memory and no cache to go
// stale. The tool declarations come from assets/tools.json, the same file the training data is
// generated from: what the model sees on the phone is what it saw in training.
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

    private val tools: Map<String, List<ToolProvider>> by lazy {
        val json = JSONObject(context.assets.open("tools.json").bufferedReader().use { it.readText() })
        fun group(key: String): List<ToolProvider> = json.getJSONArray(key).let { array ->
            List(array.length()) {
                val declaration = array.getJSONObject(it)
                // The Kotlin API reads "name" at the top level; the model's own chat template reads
                // the OpenAI shape, function.name. The entry carries both.
                declaration.put("name", declaration.getJSONObject("function").getString("name"))
                tool(Declaration(declaration.toString()))
            }
        }
        val core = group("core")
        mapOf("core" to core, "obsidian" to core + group("obsidian"))
    }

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
    fun generate(prompt: String): Flow<Chunk> = flow {
        generationLock.withLock {
            val handle = ensureLoaded()
            val started = System.currentTimeMillis()
            val toolset = if (toolPreferences.obsidianEnabled.value) "obsidian" else "core"
            val conversation = handle.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of(listOf(Content.Text(DEVELOPER_PROMPT))),
                    tools = tools.getValue(toolset),
                    // Greedy: routing is classification, sampling only adds wrong answers.
                    samplerConfig = SamplerConfig(1, 1.0, 0.0, 0),
                    // We dispatch the call ourselves, so the model never gets a second turn to
                    // talk about the result.
                    automaticToolCalling = false,
                ),
            )
            active = conversation
            val reply = try {
                conversation.sendMessage(prompt)
            } finally {
                active = null
                conversation.close()
            }
            val call = reply.toolCalls.firstOrNull()
            Timber.i("Routed in ${System.currentTimeMillis() - started}ms: ${call?.name} ${call?.arguments} text=${reply.contents}")
            // No call at all is treated like any other request Vela has no tool for.
            val spoken = if (call != null) {
                dispatcher.run(call.name, call.arguments)
            } else {
                dispatcher.run("answer_web", mapOf("query" to prompt))
            }
            emit(Chunk.Token(spoken))
            emit(Chunk.Done(spoken))
        }
    }.flowOn(Dispatchers.IO)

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

    // Declares a tool to the runtime without handing it the implementation.
    private class Declaration(private val json: String) : OpenApiTool {
        override fun getToolDescriptionJsonString(): String = json

        override fun execute(paramsJsonString: String): String = error("automatic tool calling is off")
    }

    private companion object {
        // Declarations take about 1,100 tokens (1,200 with the note tools); a call is under 60.
        const val MAX_TOKENS = 2048
        // Must match finetune/gen/build.py: the model was trained with exactly this text.
        const val DEVELOPER_PROMPT = "You are a model that can do function calling with the following functions"
    }
}
