package com.nico.assistant.domain.usecase

import com.nico.assistant.domain.model.Conversation
import com.nico.assistant.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

/**
 * Use case for retrieving all conversations
 */
class GetConversationsUseCase @Inject constructor(
    private val repository: ConversationRepository
) {
    operator fun invoke(): Flow<List<Conversation>> {
        return repository.getAllConversations()
    }
}
