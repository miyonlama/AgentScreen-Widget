package dev.miyonlama.agentwidget

enum class EntryMode { Normal, LauncherConfig, MediaSetup, AgentPin }

enum class FlowOverlay { None, Launcher, MediaLauncher, MediaAccess, Conflict, Discard }

object FlowDecisions {

    fun mayFinishPin(configuringId: Int?, activeSession: String?, activeRevision: String?,
        submittedSession: String?, submittedRevision: String?): Boolean = configuringId == null &&
        (activeSession == null || activeSession == submittedSession && activeRevision == submittedRevision)

    fun saveConflictRequiresReload(expectedRevision: String, savedRevision: String?): Boolean =
        savedRevision != expectedRevision

    fun interceptBack(editorOpen: Boolean, busy: Boolean): Boolean = editorOpen || busy

    fun overlayFor(entry: EntryMode): FlowOverlay = when (entry) {
        EntryMode.MediaSetup -> FlowOverlay.MediaAccess
        EntryMode.Normal, EntryMode.LauncherConfig, EntryMode.AgentPin -> FlowOverlay.None
    }

    fun resultLabel(mediaAccess: Boolean): String =
        if (mediaAccess) "Media connected" else "Media access not granted"

    fun statusText(mediaAccess: Boolean): String =
        if (mediaAccess) "Playing · Tap to adjust" else "Permission required · Tap to set up"
}
