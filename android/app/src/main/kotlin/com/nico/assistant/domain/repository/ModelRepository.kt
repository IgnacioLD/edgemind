package com.nico.assistant.domain.repository

import com.nico.assistant.domain.model.InferenceRequest
import com.nico.assistant.domain.model.InferenceResult
import kotlinx.coroutines.flow.Flow

interface ModelRepository {
    fun runInference(request: InferenceRequest): Flow<InferenceResult>
}
