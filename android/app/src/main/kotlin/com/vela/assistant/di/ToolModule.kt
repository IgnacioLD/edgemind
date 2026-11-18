package com.vela.assistant.di

import com.google.ai.edge.litertlm.ToolProvider
import com.google.ai.edge.litertlm.tool
import com.vela.assistant.data.tool.CalendarTools
import com.vela.assistant.data.tool.ContactsTools
import com.vela.assistant.data.tool.DeviceTools
import com.vela.assistant.data.tool.MusicTools
import com.vela.assistant.data.tool.ObsidianTools
import com.vela.assistant.data.tool.SystemTools
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

// Tools are split in two on purpose. Gemma 4 E2B misroutes badly when ~20 tool schemas are exposed
// at once (a plain "write a paragraph" request triggered calendar events and Obsidian writes), so
// the core set is always on and Obsidian is appended only when the user opts in (ToolPreferences).
@Module
@InstallIn(SingletonComponent::class)
object ToolModule {

    @Provides @Singleton
    fun provideCoreToolProviders(
        system: SystemTools,
        calendar: CalendarTools,
        contacts: ContactsTools,
        music: MusicTools,
        device: DeviceTools,
    ): List<ToolProvider> = listOf(
        tool(system),
        tool(calendar),
        tool(contacts),
        tool(music),
        tool(device),
    )

    @Provides @Singleton
    fun provideObsidianToolProvider(tools: ObsidianTools): ToolProvider = tool(tools)
}
