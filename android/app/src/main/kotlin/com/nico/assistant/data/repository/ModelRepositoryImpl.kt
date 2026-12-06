package com.nico.assistant.data.repository

import com.nico.assistant.R
import com.nico.assistant.data.local.AppLanguage
import com.nico.assistant.data.local.wakeCommand
import com.nico.assistant.data.local.RouterModel
import com.nico.assistant.data.local.SpeechToText
import com.nico.assistant.data.local.ModelFileManager
import com.nico.assistant.domain.model.InferenceRequest
import com.nico.assistant.domain.model.InferenceResult
import com.nico.assistant.domain.repository.ModelRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ModelRepositoryImpl @Inject constructor(
    private val wrapper: RouterModel,
    private val fileManager: ModelFileManager,
    private val speech: SpeechToText,
    private val lang: AppLanguage,
) : ModelRepository {

    override fun runInference(request: InferenceRequest): Flow<InferenceResult> = flow {
        if (!fileManager.isModelPresent()) {
            emit(InferenceResult.Error("Model not downloaded yet."))
            return@flow
        }

        emit(InferenceResult.Loading)

        val started = System.currentTimeMillis()
        var tokenCount = 0
        try {
            val said = request.audioPcm?.let { pcm ->
                if (!speech.isAvailable()) {
                    emit(InferenceResult.Error(lang.text(R.string.stt_missing)))
                    return@flow
                }
                speech.transcribe(pcm).ifEmpty {
                    emit(InferenceResult.Error(lang.text(R.string.stt_nothing)))
                    return@flow
                }
            } ?: request.prompt
            // "Nico, ..." through the overlay or the chat box: the name is not part of the request.
            val prompt = wakeCommand(said)?.ifBlank { null } ?: said
            lang.follow(prompt)
            wrapper.generate(prompt).collect { chunk ->
                when (chunk) {
                    is RouterModel.Chunk.Token -> {
                        tokenCount++
                        emit(
                            InferenceResult.Streaming(
                                text = chunk.text,
                                tokensGenerated = tokenCount,
                            ),
                        )
                    }
                    is RouterModel.Chunk.Done -> {
                        val elapsed = System.currentTimeMillis() - started
                        Timber.i("Generation complete: $tokenCount chunks in ${elapsed}ms")
                        emit(
                            InferenceResult.Success(
                                text = chunk.totalText,
                                tokensGenerated = tokenCount,
                                inferenceTimeMs = elapsed,
                            ),
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Inference failed")
            emit(InferenceResult.Error(humanMessage(e), e))
        }
        // Pin upstream + the file check + collect lambda to IO so they never run on Main when the
        // ChatViewModel collects on viewModelScope (Main.immediate). buffer() decouples the
        // producer from UI-side recompositions so a slow recompose can't backpressure the model.
    }.flowOn(Dispatchers.IO)
        .buffer()

    // Native failures can carry multi-KB parser dumps; the UI shows a one-line banner.
    private fun humanMessage(e: Exception): String {
        val raw = e.message.orEmpty()
        return when {
            raw.contains("Failed to parse tool calls") ->
                "The model produced an unreadable tool call. Try again."
            raw.length > 200 -> "Inference failed. Check logcat for details."
            raw.isEmpty() -> "Inference failed"
            else -> raw
        }
    }
}
