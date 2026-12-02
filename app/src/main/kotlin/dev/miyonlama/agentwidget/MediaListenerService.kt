package dev.miyonlama.agentwidget

import android.service.notification.NotificationListenerService

class MediaListenerService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        MediaRuntime.listenerConnected(this)
    }

    override fun onListenerDisconnected() {
        MediaRuntime.listenerDisconnected(this)
        super.onListenerDisconnected()
    }

    override fun onDestroy() {
        MediaRuntime.listenerDisconnected(this)
        super.onDestroy()
    }
}
