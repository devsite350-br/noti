package dev.noti.app.service

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import dev.noti.app.notiApp
import dev.noti.app.util.Retention
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class NotiListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // One notification at a time, in arrival order, so duplicate checks see each other's writes.
    private val lock = Mutex()
    private lateinit var recorder: NotificationRecorder
    private lateinit var retention: Retention

    override fun onCreate() {
        super.onCreate()
        val app = notiApp
        recorder = NotificationRecorder(app.database.notificationDao(), app.appInfo, app.images, app.prefs, packageName)
        retention = app.retention
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // Catch anything that arrived while we were not running and is still in the shade.
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        scope.launch {
            lock.withLock { active.forEach { save(it) } }
            cleanUp()
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        scope.launch {
            lock.withLock { save(sbn) }
            cleanUp()
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        // Ask the system to bind us again (HyperOS sometimes drops the connection).
        runCatching { requestRebind(ComponentName(this, NotiListenerService::class.java)) }
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun save(sbn: StatusBarNotification) {
        try {
            recorder.record(sbn)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to save notification from ${sbn.packageName}", e)
        }
    }

    /** Auto-delete old notifications, at most once every few hours. */
    private suspend fun cleanUp() {
        try {
            retention.runIfDue()
        } catch (e: Exception) {
            Log.w(TAG, "Auto-delete failed", e)
        }
    }

    companion object {
        private const val TAG = "NotiListener"
    }
}
