package mx.orbe.launcher
import android.Manifest
import android.app.AlarmManager
import android.content.ContentUris
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.BatteryManager
import android.os.Process
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.view.*
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

fun Main.may(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
fun Main.chip(t: String, f: () -> Unit) = TextView(this).apply {
    text = t; textSize = 15f; setTextColor(Color.WHITE); background = card(dp(20).toFloat()); elevation = dp(4).toFloat()
    setPadding(dp(18), dp(12), dp(18), dp(12)); setOnClickListener { runCatching { f() } }
}
fun Main.results(q: String, row: LinearLayout) {
    row.removeAllViews()
    if (q.isBlank()) return
    fun add(t: String, f: () -> Unit) { row.addView(chip(t, f), LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(5), dp(6), dp(5), dp(10)) }) }
    fun view(u: String) { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
    if (st.optBoolean("contacts", true) && may(Manifest.permission.READ_CONTACTS)) {
        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(q))
        contentResolver.query(uri, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY), null, null, null)?.use { c ->
            var n = 0
            while (n++ < 4 && c.moveToNext()) { val id = c.getLong(0)
                add("👤 " + c.getString(1)) { startActivity(Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id))) } }
        }
    }
    if (la.hasShortcutHostPermission()) runCatching {
        val sq = LauncherApps.ShortcutQuery().setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
        la.getShortcuts(sq, Process.myUserHandle()).orEmpty().filter { it.shortLabel?.contains(q, true) == true }.take(4)
            .forEach { s -> add("↗ ${s.shortLabel}") { la.startShortcut(s, null, null) } }
    }
    calc(q)?.let { r -> add(r) {} }
    val e = Uri.encode(q)
    add("Google") { view("https://www.google.com/search?q=$e") }
    add("Play Store") { view("market://search?q=$e") }
    add("YouTube") { view("https://www.youtube.com/results?search_query=$e") }
    add("Maps") { view("geo:0,0?q=$e") }
    add("WhatsApp") { startActivity(Intent(Intent.ACTION_SEND).setType("text/plain").setPackage("com.whatsapp").putExtra(Intent.EXTRA_TEXT, q)) }
}
fun Main.showFeed() {
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(24), dp(20), dp(24)) }
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    val now = if (hour < 12) 2 else if (hour < 19) 3 else 4
    fun tile(key: String, t: String, f: () -> Unit = {}) {
        val w = st.optInt("c_$key", 1)
        if (w == 1 || w == now) box.addView(chip(t, f).apply { textSize = 18f; setPadding(dp(24), dp(22), dp(24), dp(22)) }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
    }
    val fmt = SimpleDateFormat("EEEE d 'de' MMMM, HH:mm", Locale("es", "MX"))
    tile("date", fmt.format(Date()))
    tile("battery", "Batería ${getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)}%")
    val alarm = getSystemService(AlarmManager::class.java).nextAlarmClock
    tile("alarm", "Próxima alarma: " + (alarm?.let { fmt.format(Date(it.triggerTime)) } ?: "ninguna"))
    var agenda = "Activa el permiso de calendario en Ajustes"
    if (may(Manifest.permission.READ_CALENDAR)) {
        val b = CalendarContract.Instances.CONTENT_URI.buildUpon(); val t = System.currentTimeMillis()
        ContentUris.appendId(b, t); ContentUris.appendId(b, t + 7 * 86400000L)
        val list = mutableListOf<String>()
        contentResolver.query(b.build(), arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN), null, null, "begin ASC")?.use { c ->
            while (list.size < 4 && c.moveToNext()) list += "${c.getString(0)}\n${fmt.format(Date(c.getLong(1)))}" }
        agenda = if (list.isEmpty()) "Sin eventos en 7 días" else list.joinToString("\n\n")
    }
    tile("agenda", agenda)
    tile("note", st.optString("note", "Toca para escribir una nota")) { ask("Nota") { st.put("note", it); save(); render(); showFeed() } }
    val sv = ScrollView(this).apply { addView(box); background = card(0f); isClickable = true }
    root.getChildAt(0).visibility = View.INVISIBLE
    root.addView(sv); drawer = sv; grid = null; feed = true
    sv.translationX = -root.width.toFloat(); sv.animate().translationX(0f).setDuration(ms()).start()
}
