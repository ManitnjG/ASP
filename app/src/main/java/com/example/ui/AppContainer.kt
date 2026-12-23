package com.example.ui

import android.content.Context
import com.example.core.agent.AgentOrchestrator
import com.example.core.database.FreefallDatabase
import com.example.core.database.FreefallRepository
import com.example.core.datastore.PreferencesManager
import com.example.core.protocol.FreefallEventBus
import com.example.core.screen.ScreenCaptureHub
import com.example.core.security.AndroidKeyVault
import com.example.core.security.KeyVault
import com.example.core.voice.VoicePipelineManager

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val keyVault: KeyVault = AndroidKeyVault()
    val database: FreefallDatabase = FreefallDatabase.getInstance(appContext)
    val repository: FreefallRepository = FreefallRepository(database.freefallDao(), keyVault)
    val preferences: PreferencesManager = PreferencesManager(appContext)
    val eventBus: FreefallEventBus = FreefallEventBus().also { ScreenCaptureHub.eventBus = it }
    val voiceManager: VoicePipelineManager = VoicePipelineManager(appContext, eventBus)
    val orchestrator: AgentOrchestrator = AgentOrchestrator(repository, eventBus)
}
