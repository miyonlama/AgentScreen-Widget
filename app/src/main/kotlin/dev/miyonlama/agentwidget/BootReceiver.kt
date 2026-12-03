package dev.miyonlama.agentwidget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        MediaRuntime.resync(context)
        val refresh = Intent(AgentActions.ACTION_REFRESH).setPackage(context.packageName)
        context.sendBroadcast(refresh)
    }
}
