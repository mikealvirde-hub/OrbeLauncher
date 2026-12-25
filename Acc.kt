package mx.orbe.launcher
import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
class Acc : AccessibilityService() {
    companion object { var me: Acc? = null }
    override fun onServiceConnected() { me = this }
    override fun onUnbind(i: android.content.Intent?): Boolean { me = null; return false }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}
}
