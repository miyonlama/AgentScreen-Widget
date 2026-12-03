package dev.miyonlama.agentwidget

internal data class AgentPublicationSnapshot(
    val revision: String,
    val frame: Pair<Int, Int>,
    val media: MediaSnapshot?,
) {
    fun requireCurrent(current: AgentPublicationSnapshot, generationCurrent: Boolean) {
        agentRequire(this == current && generationCurrent, "conflict", "Widget changed during recovery; retry")
    }
}
