package mx.orbe.launcher
import android.app.AlertDialog
import android.content.Context
import android.graphics.*
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.*
import android.widget.*
import org.json.JSONObject

fun Main.sf() = if (st.optBoolean("sub")) 2 else 1
fun Main.handles(o: JSONObject, from: View): List<PointF> {
    val d = desk ?: return emptyList(); val a = IntArray(2); val b = IntArray(2); d.getLocationInWindow(a); from.getLocationInWindow(b)
    val l = (a[0] - b[0] + o.getInt("x") * d.cw).toFloat(); val t = (a[1] - b[1] + o.getInt("y") * d.ch).toFloat()
    val r = l + o.getInt("w") * d.cw; val bt = t + o.getInt("h") * d.ch
    return listOf(PointF(l, (t + bt) / 2), PointF((l + r) / 2, t), PointF(r, (t + bt) / 2), PointF((l + r) / 2, bt))
}
class Frame(c: Context, private val m: Main, private val o: JSONObject) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7FA0FF.toInt(); strokeWidth = m.dp(3).toFloat() }
    override fun onDraw(c: Canvas) {
        val h = m.handles(o, this); if (h.isEmpty()) return
        p.style = Paint.Style.STROKE; c.drawRoundRect(h[0].x, h[1].y, h[2].x, h[3].y, 30f, 30f, p)
        p.style = Paint.Style.FILL; h.forEach { c.drawCircle(it.x, it.y, m.dp(10).toFloat(), p) }
    }
}
fun Main.popup(o: JSONObject) {
    val v = desk?.findViewWithTag<View>(o) ?: return
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(6), dp(6), dp(6)) }
    val pw = PopupWindow(box, dp(260), -2, true)
    pw.setBackgroundDrawable(card(dp(16).toFloat())); pw.elevation = dp(16).toFloat()
    fun row(t: String, f: () -> Unit) { box.addView(TextView(this).apply { text = t; textSize = 16f; setTextColor(Color.WHITE); setPadding(dp(18), dp(14), dp(18), dp(14)); setOnClickListener { pw.dismiss(); f() } }) }
    val id = o.optString("a"); val app = apps.find { it.id == id }
    if (o.has("wg")) row("⛶   Modificar tamaño") { resizing = o; root.addView(Frame(this, this, o).also { frame = it }) }
    row("▣   Margen") { val n = intArrayOf(0, 4, 8, 16, 24); menu("Margen", n.map { "$it" }.toTypedArray()) { o.put("m", n[it]); save(); render() } }
    row("✕   Eliminar") { if (o.has("wg")) host.deleteAppWidgetId(o.getInt("wg")); dropItem(page, o); save(); render() }
    val cn = if (o.has("wg")) wm.getAppWidgetInfo(o.getInt("wg"))?.provider else app?.cn
    if (cn != null) row("ⓘ   Información de la app") { la.startAppDetailsActivity(cn, android.os.Process.myUserHandle(), null, null) }
    row("◑   Color de fondo") { val c = intArrayOf(0, 0xCC000000.toInt(), 0x99FFFFFF.toInt(), 0xCC1B2A55.toInt(), 0xCC0F4A40.toInt(), 0xCC4A1F3D.toInt())
        menu("Color", arrayOf("Ninguno", "Negro", "Claro", "Azul", "Verde", "Ciruela")) { o.put("bg", c[it]); save(); render() } }
    gs().find { "f:" + it.getString("n") == id }?.let { g -> row("✎   Editar carpeta") { groupMenu(g) } }
    if (app != null) row("▤   Mover a carpeta") { move(app) }
    if (app != null) row("✐   Editar") { editApp(app) }
    if (o.has("a")) listOf("up" to "⇧   Deslizar arriba abre…", "down" to "⇩   Deslizar abajo abre…").forEach { (key, label) ->
        row(label) { menu(label, (listOf("Ninguno") + apps.map { it.name }).toTypedArray()) { o.put(key, if (it == 0) "" else apps[it - 1].id); save() } } }
    pw.showAsDropDown(v)
}
fun Main.decorate(v: View, o: JSONObject) {
    val m = dp(o.optInt("m")); v.setPadding(m, m, m, m)
    val r = dp(st.optInt("wradius", 16)).toFloat()
    if (o.optInt("bg") != 0) v.background = GradientDrawable().apply { setColor(o.getInt("bg")); cornerRadius = r }
    if (o.has("wg")) (v as ViewGroup).getChildAt(0)?.let { w ->
        w.outlineProvider = object : ViewOutlineProvider() { override fun getOutline(x: View, out: Outline) = out.setRoundRect(0, 0, x.width, x.height, r) }
        w.clipToOutline = true }
}
fun Context.gridDialog(st: JSONObject, done: () -> Unit) {
    val k = resources.displayMetrics.density; fun dp(v: Int) = (v * k).toInt()
    var c = st.getInt("cols"); var r = st.optInt("rows", 6)
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(dp(24), dp(16), dp(24), 0) }
    val view = object : View(this) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7F95CC.toInt() }
        override fun onDraw(cv: Canvas) { val w = width / c.toFloat(); val h = height / r.toFloat()
            for (x in 0 until c) for (y in 0 until r) cv.drawRoundRect(x * w + 4, y * h + 4, (x + 1) * w - 4, (y + 1) * h - 4, 12f, 12f, p) }
    }
    box.addView(view, dp(260), dp(260))
    fun stepper(name: String, get: () -> Int, set: (Int) -> Unit) {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        val t = TextView(this).apply { text = "$name: ${get()}"; textSize = 17f; gravity = Gravity.CENTER }
        listOf("−" to -1, "+" to 1).forEachIndexed { i, (s, d) ->
            if (i == 1) row.addView(t, dp(140), -2)
            row.addView(Button(this).apply { text = s; setOnClickListener { set((get() + d).coerceIn(3, 10)); t.text = "$name: ${get()}"; view.invalidate() } }, dp(64), -2) }
        box.addView(row)
    }
    stepper("Columnas", { c }, { c = it }); stepper("Filas", { r }, { r = it })
    val sub = CheckBox(this).apply { text = "Posición de subcuadrícula"; isChecked = st.optBoolean("sub") }
    box.addView(sub)
    AlertDialog.Builder(this).setTitle("Cuadrícula del escritorio").setView(box).setNegativeButton("Cancelar", null).setPositiveButton("Aceptar") { _, _ ->
        val was = st.optBoolean("sub"); val now = sub.isChecked
        if (was != now) st.optJSONArray("desk")?.let { d -> for (i in 0 until d.length()) { val a = d.getJSONArray(i); for (j in 0 until a.length()) { val o = a.getJSONObject(j)
            for (key in listOf("x", "y", "w", "h")) { val v = o.getInt(key); o.put(key, if (now) v * 2 else if (key == "w" || key == "h") maxOf(1, v / 2) else v / 2) } } } }
        st.put("cols", c).put("rows", r).put("sub", now); done() }.show().glass()
}
