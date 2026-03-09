package com.example.diffexplainer

import com.example.diffexplainer.ai.ClaudeApiClient
import com.example.diffexplainer.settings.DiffExplainerSettings
import com.intellij.diff.contents.DocumentContent
import com.intellij.diff.requests.ContentDiffRequest
import com.intellij.diff.tools.util.base.DiffViewerBase
import com.intellij.ide.DataManager
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.actionSystem.CommonDataKeys
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.actionSystem.DataKey
import com.intellij.openapi.actionSystem.PlatformDataKeys
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.wm.ToolWindowManager
import javax.swing.JComponent
import javax.swing.SwingUtilities

class ExplainDiffAction : AnAction("Explain Diff") {

    override fun actionPerformed(e: AnActionEvent) {
        val project = e.project ?: return
        val diffText = extractDiffText(e)

        val toolWindowManager = ToolWindowManager.getInstance(project)
        val toolWindow = toolWindowManager.getToolWindow("Diff Explainer") ?: return

        // activate() waits until the tool window content is fully created before running the callback,
        // fixing the timing issue where getPanel() would return null on first open.
        toolWindow.activate {
            val panel = DiffExplainerToolWindowFactory.getPanel(toolWindow) ?: return@activate

            // Guard: if diff extraction failed, show error instead of wasting an API call
            if (diffText == null) {
                val contextComp = e.dataContext.getData(PlatformDataKeys.CONTEXT_COMPONENT)
                val hierarchy = buildString {
                    var c: java.awt.Component? = contextComp
                    var depth = 0
                    while (c != null && depth < 8) {
                        appendLine("[$depth] ${c.javaClass.simpleName}")
                        c = c.parent; depth++
                    }
                }
                panel.showError("Could not extract diff content.\n\nComponent hierarchy:\n$hierarchy")
                return@activate
            }

            panel.showLoading()

            val apiKey = DiffExplainerSettings.instance.apiKey
            if (apiKey.isBlank()) {
                panel.showError("API key not configured. Go to Preferences > Tools > Diff Explainer to set your Anthropic API key.")
                return@activate
            }

            ApplicationManager.getApplication().executeOnPooledThread {
                try {
                    val settings = DiffExplainerSettings.instance
                    val result = ClaudeApiClient.explain(
                        diffContent = diffText,
                        apiKey = apiKey,
                        apiUrl = settings.apiUrl,
                        model = settings.model,
                        provider = settings.provider
                    )
                    ApplicationManager.getApplication().invokeLater {
                        panel.showResult(result)
                    }
                } catch (ex: Exception) {
                    ApplicationManager.getApplication().invokeLater {
                        panel.showError("Error calling AI: ${ex.message}")
                    }
                }
            }
        }
    }

    override fun update(e: AnActionEvent) {
        e.presentation.isEnabledAndVisible = e.project != null
    }

    private fun extractDiffText(e: AnActionEvent): String? {
        // Primary: find DiffViewerBase and extract its content
        val viewer = findDiffViewer(e)
        if (viewer != null) return extractFromViewer(viewer)

        // Fallback: find editors directly from nearby UI components
        val contextComp = e.dataContext.getData(PlatformDataKeys.CONTEXT_COMPONENT) ?: return null
        return extractFromNearbyEditors(contextComp)
    }

    /**
     * Fallback: go up several levels in the component tree to reach the diff panel, then DFS
     * down looking for components that have an Editor registered via DataManager.
     * This bypasses the DiffViewerBase lookup entirely.
     */
    private fun extractFromNearbyEditors(contextComp: java.awt.Component): String? {
        // Go up ~10 levels to reach the DiffViewer panel that contains both editors
        var searchRoot: java.awt.Component? = contextComp
        for (i in 0 until 10) {
            searchRoot = searchRoot?.parent ?: break
        }
        searchRoot ?: return null

        val texts = mutableListOf<String>()
        collectEditorDocuments(searchRoot, texts)

        return when {
            texts.size >= 2 -> computeUnifiedDiff(texts[0], texts[1])
            texts.size == 1 -> texts[0].takeIf { it.isNotBlank() }
            else -> null
        }
    }

    private fun collectEditorDocuments(comp: java.awt.Component, results: MutableList<String>) {
        if (results.size >= 2) return
        if (comp is JComponent) {
            val editor = DataManager.getInstance().getDataContext(comp).getData(CommonDataKeys.EDITOR)
            if (editor != null) {
                val text = editor.document.text
                if (text.isNotBlank() && results.none { it == text }) {
                    results.add(text)
                }
                return // don't recurse into editor's children — they'd return the same editor
            }
        }
        if (comp is java.awt.Container) {
            for (child in comp.components) {
                collectEditorDocuments(child, results)
            }
        }
    }

    /**
     * Locates the DiffViewerBase using multiple strategies, cheapest first.
     *
     * Root cause for History diffs: ActionToolbar may use a different target component than the
     * real DiffViewer panel, so e.dataContext does not traverse through the DiffViewer's
     * DataProvider. We work around this by:
     *   - Rebuilding a fresh DataContext from the actual UI component (bypasses target override)
     *   - Trying FileEditorManager's selected editor (History diffs open as editor tabs)
     *   - Walking UP the ancestor chain and probing each sibling subtree; the toolbar and
     *     DiffViewer content are typically siblings, so the first sibling found inside the
     *     DiffViewer panel resolves the viewer via upward DataContext traversal.
     */
    private fun findDiffViewer(e: AnActionEvent): DiffViewerBase? {
        val key = DataKey.create<DiffViewerBase>("DiffViewer")

        // Strategy 1: action event's data context
        e.dataContext.getData(key)?.let { return it }

        val contextComp = e.dataContext.getData(PlatformDataKeys.CONTEXT_COMPONENT)

        // Strategy 2: fresh DataContext from the actual context component
        // (e.dataContext may be built from the toolbar's configured target, not the real hierarchy)
        if (contextComp is JComponent) {
            DataManager.getInstance().getDataContext(contextComp).getData(key)?.let { return it }
        }

        // Strategy 3: focused editor's component
        e.getData(CommonDataKeys.EDITOR)?.contentComponent
            ?.let { DataManager.getInstance().getDataContext(it).getData(key) }
            ?.let { return it }

        // Strategy 4: selected FileEditor component (History diffs open as editor tabs)
        e.project?.let { FileEditorManager.getInstance(it).selectedEditor?.component }
            ?.let { DataManager.getInstance().getDataContext(it).getData(key) }
            ?.let { return it }

        // Strategy 5: walk up the ancestor chain, probe sibling subtrees at each level.
        // The diff toolbar and diff content panel are siblings under DiffViewerBase's panel.
        // getDataContext(sibling) traverses UP and finds DiffViewerBase once we're at that level.
        if (contextComp != null) {
            findViewerViaSiblings(contextComp, key)?.let { return it }
        }

        return null
    }

    private fun findViewerViaSiblings(start: java.awt.Component, key: DataKey<DiffViewerBase>): DiffViewerBase? {
        var current: java.awt.Component? = start
        for (level in 0 until 15) {
            val parent = current?.parent ?: break
            if (parent is java.awt.Container) {
                for (sibling in parent.components) {
                    if (sibling !== current && sibling is JComponent) {
                        val viewer = DataManager.getInstance().getDataContext(sibling).getData(key)
                        if (viewer != null) return viewer
                    }
                }
            }
            current = parent
        }
        return null
    }

    private fun extractFromViewer(viewer: DiffViewerBase): String? {
        val request = viewer.request

        // Try ContentDiffRequest first; fall back to reflection for history/custom viewers
        // whose request class doesn't extend ContentDiffRequest in our compile classpath.
        val contentList = when {
            request is ContentDiffRequest -> request.contents
            else -> try {
                @Suppress("UNCHECKED_CAST")
                request.javaClass.getMethod("getContents").invoke(request) as? List<*>
            } catch (_: Exception) { null }
        } ?: return null

        val texts = contentList.mapNotNull { (it as? DocumentContent)?.document?.text }
        if (texts.isEmpty()) return null

        // If we have both sides, compute a unified diff so the AI sees +/- markers
        return if (texts.size >= 2) {
            computeUnifiedDiff(texts[0], texts[1])
        } else {
            texts[0].takeIf { it.isNotBlank() }
        }
    }

    /** Generates a simple unified diff between two texts using LCS. */
    private fun computeUnifiedDiff(before: String, after: String): String? {
        val a = before.lines()
        val b = after.lines()

        // Build LCS DP table
        val m = a.size; val n = b.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in 1..m) for (j in 1..n) {
            dp[i][j] = if (a[i - 1] == b[j - 1]) dp[i - 1][j - 1] + 1
                        else maxOf(dp[i - 1][j], dp[i][j - 1])
        }

        // Backtrack to produce edit script
        data class Edit(val kind: Char, val line: String) // ' ', '-', '+'
        val edits = ArrayDeque<Edit>()
        var i = m; var j = n
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && a[i - 1] == b[j - 1] -> { edits.addFirst(Edit(' ', a[i - 1])); i--; j-- }
                j > 0 && (i == 0 || dp[i][j - 1] >= dp[i - 1][j]) -> { edits.addFirst(Edit('+', b[j - 1])); j-- }
                else -> { edits.addFirst(Edit('-', a[i - 1])); i-- }
            }
        }

        // Emit only hunks (changed lines + 3 lines of context)
        val ctx = 3
        val changed = edits.indices.filter { edits[it].kind != ' ' }.toSet()
        val show = changed.flatMap { idx -> (idx - ctx)..(idx + ctx) }.toSet()

        if (show.isEmpty()) return null  // no actual changes

        val sb = StringBuilder()
        sb.appendLine("--- a")
        sb.appendLine("+++ b")
        var lastPrinted = -2
        for (idx in edits.indices) {
            if (idx !in show) continue
            if (idx > lastPrinted + 1) sb.appendLine("@@ ... @@")
            val e = edits[idx]
            sb.appendLine("${e.kind}${e.line}")
            lastPrinted = idx
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }
}
