package mx.orbe.launcher
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.*
import android.graphics.drawable.Drawable
import android.os.Process
import org.json.JSONObject
import java.io.File
import java.util.Calendar

fun Main.obj(k: String) = st.optJSONObject(k) ?: JSONObject().also { st.put(k, it) }
fun Main.iconFile(id: String) = File(filesDir, "icon_${id.hashCode()}.png")
fun Main.square(d: Drawable, s: Int): Bitmap = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, s, s); d.draw(Canvas(it)) }
fun Main.applySkin() {
    var k = st.optInt("theme", 0)
    if (k == 5) { val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY); k = if (h in 7..18) 0 else 3 }
    if (k == 4) {
        val c = WallpaperManager.getInstance(this).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)?.primaryColor?.toArgb() ?: 0xFF263052.toInt()
        fun dark(f: Float) = Color.argb(240, (Color.red(c) * f).toInt(), (Color.green(c) * f).toInt(), (Color.blue(c) * f).toInt())
        themes[4] = dark(.45f) to dark(.15f)
    }
    skin = k
}
fun Main.editApp(a: App) = sheet(a.name, listOf(
    "Renombrar" to { ask("Nuevo nombre") { obj("names").put(a.id, it); save(); load() } },
    "Cambiar icono" to { iconFor = a.id; startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 7) },
    "Restaurar" to { obj("names").remove(a.id); iconFile(a.id).delete(); save(); load() },
    "Accesos de la app" to { shortcuts(a) },
    "Actividades" to { activities(a) }))
fun Main.shortcuts(a: App) {
    if (!la.hasShortcutHostPermission()) return
    val q = LauncherApps.ShortcutQuery().setPackage(a.cn.packageName).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
    val l = la.getShortcuts(q, Process.myUserHandle()).orEmpty()
    menu("Accesos", l.map { "${it.shortLabel}" }.toTypedArray()) { runCatching { la.startShortcut(l[it], null, null) } }
}
fun Main.activities(a: App) {
    val l = runCatching { packageManager.getPackageInfo(a.cn.packageName, PackageManager.GET_ACTIVITIES).activities?.filter { it.exported && it.permission == null } }.getOrNull().orEmpty()
    menu("Actividades", l.map { it.name.substringAfterLast('.') }.toTypedArray()) {
        runCatching { startActivity(Intent().setComponent(ComponentName(a.cn.packageName, l[it].name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}
fun calc(q: String): String? {
    val s = q.replace(" ", "").replace(",", ".").lowercase()
    Regex("""^(-?\d+(?:\.\d+)?)(km|mi|kg|lb|c|f|cm|in)$""").find(s)?.let { m ->
        val n = m.groupValues[1].toDouble()
        val (v, u) = when (m.groupValues[2]) { "km" -> n * .621371 to "mi"; "mi" -> n * 1.609344 to "km"; "kg" -> n * 2.204623 to "lb"; "lb" -> n * .453592 to "kg"
            "c" -> n * 9 / 5 + 32 to "°F"; "f" -> (n - 32) * 5 / 9 to "°C"; "cm" -> n / 2.54 to "in"; else -> n * 2.54 to "cm" }
        return "= %.2f %s".format(v, u)
    }
    if (!s.matches(Regex("""[\d.+\-*/()]+""")) || !s.any { it in "+-*/" }) return null
    var i = 0
    fun expr(): Double {
        fun factor(): Double {
            if (s[i] == '-') { i++; return -factor() }
            if (s[i] == '(') { i++; val v = expr(); i++; return v }
            val from = i; while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(from, i).toDouble()
        }
        fun term(): Double { var v = factor(); while (i < s.length && s[i] in "*/") { if (s[i++] == '*') v *= factor() else v /= factor() }; return v }
        var v = term(); while (i < s.length && s[i] in "+-") { if (s[i++] == '+') v += term() else v -= term() }; return v
    }
    return runCatching { "= " + expr().toString().removeSuffix(".0") }.getOrNull()
}
