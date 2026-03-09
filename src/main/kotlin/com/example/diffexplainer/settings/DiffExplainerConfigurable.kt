package com.example.diffexplainer.settings

import com.intellij.openapi.options.Configurable
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import java.awt.event.ItemEvent
import javax.swing.*

class DiffExplainerConfigurable : Configurable {

    private var panel: JPanel? = null
    private val providerBox = JComboBox(AiProvider.entries.toTypedArray())
    private val apiKeyField = JPasswordField(40)
    private val apiUrlField = JBTextField(40)
    private val modelField = JBTextField(40)

    override fun getDisplayName(): String = "Diff Explainer"

    override fun createComponent(): JComponent {
        val s = DiffExplainerSettings.instance
        providerBox.selectedItem = s.provider
        apiKeyField.text = s.apiKey
        apiUrlField.text = s.apiUrl
        modelField.text = s.model

        // 切换厂商时自动填充默认 URL 和 Model，用户仍可手动修改
        providerBox.addItemListener { e ->
            if (e.stateChange == ItemEvent.SELECTED) {
                val p = e.item as AiProvider
                apiUrlField.text = p.defaultUrl
                modelField.text = p.defaultModel
            }
        }

        panel = FormBuilder.createFormBuilder()
            .addLabeledComponent(JBLabel("Provider:"), providerBox, 1, false)
            .addLabeledComponent(JBLabel("API Key:"), apiKeyField, 1, false)
            .addLabeledComponent(JBLabel("API URL:"), apiUrlField, 1, false)
            .addLabeledComponent(JBLabel("Model:"), modelField, 1, false)
            .addComponentFillVertically(JPanel(), 0)
            .panel

        return panel!!
    }

    override fun isModified(): Boolean {
        val s = DiffExplainerSettings.instance
        return providerBox.selectedItem != s.provider
            || String(apiKeyField.password) != s.apiKey
            || apiUrlField.text != s.apiUrl
            || modelField.text != s.model
    }

    override fun apply() {
        val s = DiffExplainerSettings.instance
        s.provider = providerBox.selectedItem as AiProvider
        s.apiKey = String(apiKeyField.password)
        s.apiUrl = apiUrlField.text
        s.model = modelField.text
    }

    override fun reset() {
        val s = DiffExplainerSettings.instance
        providerBox.selectedItem = s.provider
        apiKeyField.text = s.apiKey
        apiUrlField.text = s.apiUrl
        modelField.text = s.model
    }

    override fun disposeUIResources() {
        panel = null
    }
}
