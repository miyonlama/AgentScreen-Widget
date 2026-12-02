package dev.miyonlama.agentwidget

class EditorGuards {
    private var editor = 0
    private var preview = 0

    fun newEditor(): Int = ++editor
    fun newPreview(): Int = ++preview
    fun invalidateEditor() { editor++ }
    fun editorValid(token: Int): Boolean = token == editor
    fun previewValid(token: Int): Boolean = token == preview
}
