package mx.orbe.launcher
import android.app.Notification
import android.service.notification.*

class Badges : NotificationListenerService() {
    companion object { var counts = mapOf<String, Int>(); var changed: (() -> Unit)? = null }
    private fun update() {
        counts = (activeNotifications ?: emptyArray()).filter { !it.isOngoing && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }.groupingBy { it.packageName }.eachCount()
        changed?.invoke()
    }
    override fun onListenerConnected() = update()
    override fun onNotificationPosted(s: StatusBarNotification?) = update()
    override fun onNotificationRemoved(s: StatusBarNotification?) = update()
}
