package com.nico.assistant.di

import com.nico.assistant.data.repository.ConversationRepositoryImpl
import com.nico.assistant.data.repository.ModelAvailabilityRepositoryImpl
import com.nico.assistant.data.repository.ModelRepositoryImpl
import com.nico.assistant.domain.repository.ConversationRepository
import com.nico.assistant.domain.repository.ModelAvailabilityRepository
import com.nico.assistant.domain.repository.ModelRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindConversationRepository(
        impl: ConversationRepositoryImpl,
    ): ConversationRepository

    @Binds
    @Singleton
    abstract fun bindModelRepository(
        impl: ModelRepositoryImpl,
    ): ModelRepository

    @Binds
    @Singleton
    abstract fun bindModelAvailabilityRepository(
        impl: ModelAvailabilityRepositoryImpl,
    ): ModelAvailabilityRepository
}
