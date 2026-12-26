package mx.orbe.launcher
import android.app.Notification
import android.service.notification.*

class Badges : NotificationListenerService() {
    companion object { var counts = mapOf<String, Int>(); var photos = mapOf<String, android.graphics.Bitmap>(); var changed: (() -> Unit)? = null }
    private fun update() {
        counts = (activeNotifications ?: emptyArray()).filter { !it.isOngoing && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }.groupingBy { it.packageName }.eachCount()
        photos = (activeNotifications ?: emptyArray()).filter { !it.isOngoing }.mapNotNull { n ->
            val d = runCatching { n.notification.getLargeIcon()?.loadDrawable(this) }.getOrNull() ?: return@mapNotNull null
            val b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888); d.setBounds(0, 0, 96, 96); d.draw(android.graphics.Canvas(b)); n.packageName to b
        }.toMap()
        changed?.invoke()
    }
    override fun onListenerConnected() = update()
    override fun onNotificationPosted(s: StatusBarNotification?) = update()
    override fun onNotificationRemoved(s: StatusBarNotification?) = update()
}
