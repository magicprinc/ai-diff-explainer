package com.example.diffexplainer.settings

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@State(
    name = "DiffExplainerSettings",
    storages = [Storage("DiffExplainerSettings.xml")]
)
class DiffExplainerSettings : PersistentStateComponent<DiffExplainerSettings.State> {

    data class State(
        var provider: String = AiProvider.ANTHROPIC.name,
        var apiKey: String = "",
        var apiUrl: String = AiProvider.ANTHROPIC.defaultUrl,
        var model: String = AiProvider.ANTHROPIC.defaultModel
    )

    private var state = State()

    var provider: AiProvider
        get() = AiProvider.fromKey(state.provider)
        set(value) { state.provider = value.name }

    var apiKey: String
        get() = state.apiKey
        set(value) { state.apiKey = value }

    var apiUrl: String
        get() = state.apiUrl.ifBlank { provider.defaultUrl }
        set(value) { state.apiUrl = value }

    var model: String
        get() = state.model.ifBlank { provider.defaultModel }
        set(value) { state.model = value }

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = state
    }

    companion object {
        val instance: DiffExplainerSettings
            get() = ApplicationManager.getApplication().getService(DiffExplainerSettings::class.java)
    }
}
