package dev.miyonlama.agentwidget

import dev.miyonlama.agentwidget.ui.AppDestination

object EntryRouter {

    fun destination(entry: EntryMode, installed: IntArray, rememberedId: Int?): AppDestination = when (entry) {
        EntryMode.LauncherConfig, EntryMode.MediaSetup, EntryMode.AgentPin -> AppDestination.Browse
        EntryMode.Normal -> if (installed.any { it > 0 }) AppDestination.MyWidgets else AppDestination.Browse
    }

    fun validSetupId(requested: Int, installed: IntArray): Int? =
        requested.takeIf { it > 0 && it in installed }
}
