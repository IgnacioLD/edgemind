package com.nico.assistant.domain.usecase

import com.nico.assistant.domain.model.Conversation
import com.nico.assistant.domain.repository.ConversationRepository
import javax.inject.Inject

/**
 * Use case for creating a new conversation
 */
class CreateConversationUseCase @Inject constructor(
    private val repository: ConversationRepository
) {
    suspend operator fun invoke(title: String = "New Conversation"): Result<Conversation> {
        return repository.createConversation(title)
    }
}
