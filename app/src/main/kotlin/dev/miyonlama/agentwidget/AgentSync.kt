package dev.miyonlama.agentwidget

import android.content.Context
import android.content.Intent

object AgentSync {
    const val ACTION_STATE_CHANGED = "dev.miyonlama.agentwidget.STATE_CHANGED"

    fun notify(context: Context) {
        context.sendBroadcast(Intent(ACTION_STATE_CHANGED).setPackage(context.packageName))
    }
}
