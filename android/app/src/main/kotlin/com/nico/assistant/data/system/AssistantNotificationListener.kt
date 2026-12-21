package com.nico.assistant.data.system

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

// A registered, user-grantable listener: MediaSessionManager.getActiveSessions(component) requires
// the caller to be an enabled notification listener (or the system assistant), and reading
// notifications aloud needs the bound instance.
class AssistantNotificationListener : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) = Unit
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = Unit

    override fun onListenerConnected() {
        connected = this
    }

    override fun onListenerDisconnected() {
        connected = null
    }

    companion object {
        // The bound listener while the system keeps it connected.
        @Volatile var connected: AssistantNotificationListener? = null
            private set

        fun isEnabled(context: Context): Boolean {
            val listeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
            val component = ComponentName(context, AssistantNotificationListener::class.java)
            return listeners.split(":").any { entry ->
                ComponentName.unflattenFromString(entry) == component
            }
        }
    }
}
