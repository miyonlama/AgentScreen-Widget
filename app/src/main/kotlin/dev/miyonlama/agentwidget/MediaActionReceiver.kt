package dev.miyonlama.agentwidget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

class MediaActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WidgetActionViews.TRANSPORT_ACTION) return
        val request = ActionRequest.parse(intent.dataString ?: return) ?: return
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                withTimeoutOrNull(2_000) {
                    val installed = AppWidgetManager.getInstance(context)
                        .getAppWidgetIds(ComponentName(context, AgentWidgetProvider::class.java)).toSet()
                    val record = MediaActionStore(File(context.filesDir, "media-actions")).current(request.widgetId)
                    val root = WidgetInstances.readRoot(WidgetConfig.filesDir(context), request.widgetId)
                    val action = MediaActionPolicy.authorize(request, record, installed,
                        MediaFields.enabled(WidgetConfig.readData(root)), MediaRuntime.current(context).snapshot)
                    if (action != null && record?.sessionId != null) {
                        MediaRuntime.perform(context, record.epoch, record.sessionId, action)
                    }
                }
            } finally {
                try { MediaRuntime.refreshWidgets(context, intArrayOf(request.widgetId), filesChanged = false) }
                finally { pending.finish() }
            }
        }
    }
}
