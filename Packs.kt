package mx.orbe.launcher
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

fun Context.iconPacks(): List<Pair<String, String>> = listOf("org.adw.launcher.THEMES", "com.novalauncher.THEME")
    .flatMap { packageManager.queryIntentActivities(Intent(it), 0) }
    .map { it.activityInfo.packageName to it.activityInfo.applicationInfo.loadLabel(packageManager).toString() }
    .distinctBy { it.first }

fun Context.packIcons(pkg: String): (ComponentName) -> Drawable? {
    val none: (ComponentName) -> Drawable? = { null }
    if (pkg == "") return none
    return try {
        val res = packageManager.getResourcesForApplication(pkg)
        val map = HashMap<String, String>()
        val id = res.getIdentifier("appfilter", "xml", pkg)
        val p: XmlPullParser = if (id != 0) res.getXml(id) else XmlPullParserFactory.newInstance().newPullParser().apply { setInput(res.assets.open("appfilter.xml"), "utf-8") }
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType == XmlPullParser.START_TAG && p.name == "item") {
                val c = p.getAttributeValue(null, "component"); val d = p.getAttributeValue(null, "drawable")
                if (c != null && d != null) map[c] = d
            }
        }
        val find: (ComponentName) -> Drawable? = { cn ->
            val r = map["ComponentInfo{${cn.packageName}/${cn.className}}"]?.let { res.getIdentifier(it, "drawable", pkg) } ?: 0
            if (r != 0) res.getDrawable(r, null) else null
        }
        find
    } catch (e: Exception) { none }
}
