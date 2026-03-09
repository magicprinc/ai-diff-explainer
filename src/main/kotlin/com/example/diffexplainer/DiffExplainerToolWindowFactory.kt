package com.example.diffexplainer

import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.ui.content.ContentFactory

class DiffExplainerToolWindowFactory : ToolWindowFactory, DumbAware {

    override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
        val panel = DiffExplainerPanel()
        val content = ContentFactory.getInstance().createContent(panel, "", false)
        toolWindow.contentManager.addContent(content)
        // Store panel reference so ExplainDiffAction can retrieve it
        toolWindow.contentManager.setSelectedContent(content)
        content.putUserData(PANEL_KEY, panel)
    }

    companion object {
        val PANEL_KEY = com.intellij.openapi.util.Key.create<DiffExplainerPanel>("DiffExplainerPanel")

        fun getPanel(toolWindow: ToolWindow): DiffExplainerPanel? {
            return toolWindow.contentManager.selectedContent?.getUserData(PANEL_KEY)
                ?: toolWindow.contentManager.contents.firstOrNull()?.getUserData(PANEL_KEY)
        }
    }
}
