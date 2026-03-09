package com.example.diffexplainer

import com.example.diffexplainer.ai.DiffExplanation
import com.intellij.ui.JBColor
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Font
import javax.swing.*
import javax.swing.border.CompoundBorder
import javax.swing.border.EmptyBorder
import javax.swing.border.TitledBorder

class DiffExplainerPanel : JPanel(BorderLayout()) {

    private val cardLayout = CardLayout()
    private val cards = JPanel(cardLayout)

    // Must be declared before resultPanel — Kotlin initializes properties in declaration order
    private val summaryArea = JBTextArea().apply { configure() }
    private val keyChangesArea = JBTextArea().apply { configure() }
    private val riskAnalysisArea = JBTextArea().apply { configure() }

    private val placeholderPanel = buildPlaceholderPanel()
    private val loadingPanel = buildLoadingPanel()
    private val errorPanel: JPanel
    private val errorLabel = JBLabel("").apply { foreground = JBColor.RED }
    private val resultPanel = buildResultPanel()

    init {
        errorPanel = JPanel(BorderLayout()).apply {
            border = EmptyBorder(16, 16, 16, 16)
            add(errorLabel, BorderLayout.NORTH)
        }

        cards.add(placeholderPanel, CARD_PLACEHOLDER)
        cards.add(loadingPanel, CARD_LOADING)
        cards.add(errorPanel, CARD_ERROR)
        cards.add(resultPanel, CARD_RESULT)

        add(cards, BorderLayout.CENTER)
        cardLayout.show(cards, CARD_PLACEHOLDER)
    }

    fun showLoading() {
        summaryArea.text = ""
        keyChangesArea.text = ""
        riskAnalysisArea.text = ""
        cardLayout.show(cards, CARD_LOADING)
        cards.revalidate()
        cards.repaint()
    }

    fun showResult(explanation: DiffExplanation) {
        summaryArea.text = explanation.summary
        keyChangesArea.text = explanation.keyChanges.joinToString("\n") { "• $it" }
        riskAnalysisArea.text = explanation.riskAnalysis.joinToString("\n") { "• $it" }
        summaryArea.caretPosition = 0
        keyChangesArea.caretPosition = 0
        riskAnalysisArea.caretPosition = 0
        cardLayout.show(cards, CARD_RESULT)
        cards.revalidate()
        cards.repaint()
    }

    fun showError(message: String) {
        errorLabel.text = "<html>${message.replace("\n", "<br>")}</html>"
        cardLayout.show(cards, CARD_ERROR)
        cards.revalidate()
        cards.repaint()
    }

    // ---- builder helpers ----

    private fun buildPlaceholderPanel(): JPanel {
        val label = JBLabel("<html><center>Open a diff and click<br><b>Explain Diff</b> in the toolbar</center></html>")
        label.horizontalAlignment = SwingConstants.CENTER
        return JPanel(BorderLayout()).apply {
            border = EmptyBorder(32, 16, 32, 16)
            add(label, BorderLayout.CENTER)
        }
    }

    private fun buildLoadingPanel(): JPanel {
        val label = JBLabel("Analyzing diff with AI...").apply {
            horizontalAlignment = SwingConstants.CENTER
        }
        return JPanel(BorderLayout()).apply {
            border = EmptyBorder(32, 16, 32, 16)
            add(label, BorderLayout.CENTER)
        }
    }

    private fun buildResultPanel(): JPanel {
        val panel = JPanel()
        panel.layout = BoxLayout(panel, BoxLayout.Y_AXIS)
        panel.border = EmptyBorder(8, 8, 8, 8)

        panel.add(buildSection("Summary", summaryArea, null))
        panel.add(Box.createVerticalStrut(8))
        panel.add(buildSection("Key Changes", keyChangesArea, null))
        panel.add(Box.createVerticalStrut(8))
        panel.add(buildSection("Risk Analysis", riskAnalysisArea, JBColor(Color(255, 243, 243), Color(80, 40, 40))))

        val scrollPane = JBScrollPane(panel)
        scrollPane.border = null
        val wrapper = JPanel(BorderLayout())
        wrapper.add(scrollPane, BorderLayout.CENTER)
        return wrapper
    }

    private fun buildSection(title: String, textArea: JBTextArea, background: Color?): JPanel {
        val titledBorder = TitledBorder(title).apply {
            titleFont = titleFont?.deriveFont(Font.BOLD)
        }
        val panel = JPanel(BorderLayout()).apply {
            border = CompoundBorder(titledBorder, EmptyBorder(4, 4, 4, 4))
            if (background != null) this.background = background
        }
        textArea.isOpaque = background != null
        if (background != null) textArea.background = background
        val scroll = JBScrollPane(textArea).apply {
            border = null
            preferredSize = java.awt.Dimension(0, 120)
            minimumSize = java.awt.Dimension(0, 80)
        }
        panel.add(scroll, BorderLayout.CENTER)
        return panel
    }

    private fun JBTextArea.configure() {
        isEditable = false
        lineWrap = true
        wrapStyleWord = true
        border = JBUI.Borders.empty(4)
        font = font.deriveFont(13f)
    }

    companion object {
        private const val CARD_PLACEHOLDER = "placeholder"
        private const val CARD_LOADING = "loading"
        private const val CARD_ERROR = "error"
        private const val CARD_RESULT = "result"
    }
}
