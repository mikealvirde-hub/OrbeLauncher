package mx.orbe.launcher
import android.app.Dialog
import android.appwidget.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.*
import android.widget.*
import org.json.*
import kotlin.math.*

class Desk(c: Context, val cols: Int, val rows: Int) : ViewGroup(c) {
    val cw get() = width / cols
    val ch get() = height / rows
    override fun onMeasure(w: Int, h: Int) {
        val wd = MeasureSpec.getSize(w); val ht = MeasureSpec.getSize(h); setMeasuredDimension(wd, ht)
        for (i in 0 until childCount) { val v = getChildAt(i); val o = v.tag as JSONObject
            v.measure(MeasureSpec.makeMeasureSpec(wd / cols * min(o.getInt("w"), cols), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(ht / rows * min(o.getInt("h"), rows), MeasureSpec.EXACTLY)) }
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        for (i in 0 until childCount) { val v = getChildAt(i); val o = v.tag as JSONObject
            val x = o.getInt("x").coerceIn(0, max(0, cols - o.getInt("w"))) * cw; val y = o.getInt("y").coerceIn(0, max(0, rows - o.getInt("h"))) * ch
            v.layout(x, y, x + v.measuredWidth, y + v.measuredHeight) }
    }
}

class Hold(c: Context, private val down: () -> Unit, private val long: () -> Unit) : FrameLayout(c) {
    private var sx = 0f; private var sy = 0f
    private val r = Runnable { long() }
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { sx = e.x; sy = e.y; down(); postDelayed(r, 500) }
            MotionEvent.ACTION_MOVE -> if (hypot(e.x - sx, e.y - sy) > ViewConfiguration.get(context).scaledTouchSlop) removeCallbacks(r)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(r)
        }
        super.dispatchTouchEvent(e)
        return true
    }
}

fun Main.cols() = st.getInt("cols") * sf()
fun Main.rows() = st.optInt("rows", 6) * sf()
fun Main.items(p: Int): List<JSONObject> { val a = pages().getJSONArray(p); return (0 until a.length()).map { a.getJSONObject(it) } }
fun Main.free(p: Int, w: Int, h: Int, nx: Int, ny: Int, skip: JSONObject?): Pair<Int, Int>? {
    val all = items(p).filter { it !== skip }
    return (0..rows() - h).flatMap { y -> (0..cols() - w).map { x -> x to y } }
        .filter { (x, y) -> all.none { x < it.getInt("x") + it.getInt("w") && x + w > it.getInt("x") && y < it.getInt("y") + it.getInt("h") && y + h > it.getInt("y") } }
        .minByOrNull { (x, y) -> (x - nx) * (x - nx) + (y - ny) * (y - ny) }
}
fun Main.addItem(o: JSONObject, bw: Int, bh: Int): Boolean {
    val w = bw * sf(); val h = bh * sf()
    var p = page; var f = free(p, w, h, 0, 0, null)
    if (f == null) { pages().put(JSONArray()); p = pages().length() - 1; page = p; f = free(p, w, h, 0, 0, null) }
    val c = f ?: return false
    pages().getJSONArray(p).put(o.put("x", c.first).put("y", c.second).put("w", w).put("h", h)); return true
}
fun Main.dropItem(p: Int, o: JSONObject) { val a = pages().getJSONArray(p); for (i in a.length() - 1 downTo 0) if (a.getJSONObject(i) === o) a.remove(i) }
fun Main.ensureDesk() {
    if (st.has("desk")) return
    val old = st.getJSONArray("pages"); val desk = JSONArray(); st.put("desk", desk)
    for (p in 0 until old.length()) {
        desk.put(JSONArray()); page = p
        st.optJSONArray("wid")?.optJSONArray(p)?.let { w -> for (i in 0 until w.length()) addItem(JSONObject().put("wg", w.getInt(i)), st.getInt("cols"), 2) }
        val l = old.getJSONArray(p); for (i in 0 until l.length()) addItem(JSONObject().put("a", l.getString(i)), 1, 1)
    }
    page = 0; save()
}
fun Main.toggleDesk(id: String) {
    val o = items(page).find { it.optString("a") == id }
    if (o != null) dropItem(page, o) else addItem(JSONObject().put("a", id), 1, 1)
}
fun Main.buildDesk(): View {
    val d = Desk(this, cols(), rows()); desk = d
    for (o in items(page)) {
        val v: View = if (o.has("wg")) {
            val id = o.getInt("wg"); val info = wm.getAppWidgetInfo(id) ?: continue
            val box = Hold(this, { onWidget = true }, { d.findViewWithTag<View>(o)?.let { startDrag(it, o) } })
            val hv = host.createView(applicationContext, id, info); box.addView(hv)
            box.post { val k = resources.displayMetrics.density; val w = ((box.width - box.paddingLeft * 2) / k).toInt(); val h = ((box.height - box.paddingTop * 2) / k).toInt(); if (w > 0) hv.updateAppWidgetSize(Bundle(), w, h, w, h) }
            box
        } else item(o.getString("a"), st.getBoolean("labels"))?.also { x -> x.setPadding(0, 0, 0, 0); x.setOnLongClickListener { startDrag(x, o); true } } ?: continue
        v.tag = o; decorate(v, o); d.addView(v)
    }
    return d
}
fun Main.startDrag(v: View, o: JSONObject) {
    if (st.optBoolean("lock")) { Toast.makeText(this, "Escritorio bloqueado", Toast.LENGTH_SHORT).show(); return }
    drag = v; dragItem = o; fresh = true
    v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); v.animate().scaleX(1.12f).scaleY(1.12f).setDuration(100).start(); v.elevation = dp(16).toFloat()
}
fun Main.handleDrag(e: MotionEvent): Boolean {
    val d = desk ?: return false
    resizing?.let { o ->
        val f = frame ?: return false
        if (e.actionMasked == MotionEvent.ACTION_DOWN) {
            val w = IntArray(2); f.getLocationInWindow(w)
            val h = handles(o, f).map { hypot(e.x - w[0] - it.x, e.y - w[1] - it.y) }
            edge = h.indices.minByOrNull { h[it] }?.takeIf { h[it] < dp(48) } ?: -1
            if (edge < 0) { resizing = null; frame = null; save(); render() }
            x0 = e.x; y0 = e.y; base = intArrayOf(o.getInt("x"), o.getInt("y"), o.getInt("w"), o.getInt("h"))
        } else if (edge >= 0 && e.actionMasked == MotionEvent.ACTION_MOVE) {
            val dx = ((e.x - x0) / d.cw).roundToInt(); val dy = ((e.y - y0) / d.ch).roundToInt()
            var (x, y, w, h) = base
            when (edge) {
                0 -> { val n = dx.coerceIn(-x, w - 1); x += n; w -= n }
                1 -> { val n = dy.coerceIn(-y, h - 1); y += n; h -= n }
                2 -> w = (w + dx).coerceIn(1, cols() - x)
                else -> h = (h + dy).coerceIn(1, rows() - y)
            }
            if (st.optBoolean("overlap") || items(page).none { it !== o && x < it.getInt("x") + it.getInt("w") && x + w > it.getInt("x") && y < it.getInt("y") + it.getInt("h") && y + h > it.getInt("y") }) {
                o.put("x", x).put("y", y).put("w", w).put("h", h); d.requestLayout(); f.invalidate() }
        }
        return true
    }
    val v = drag ?: return false; val o = dragItem ?: return false
    if (fresh) { fresh = false; cancel(e) }
    val dx = e.x - x0; val dy = e.y - y0
    if (e.actionMasked == MotionEvent.ACTION_MOVE) { v.translationX = dx; v.translationY = dy }
    if (e.actionMasked != MotionEvent.ACTION_UP && e.actionMasked != MotionEvent.ACTION_CANCEL) return true
    drag = null
    if (hypot(dx, dy) < dp(16)) { render(); itemMenu(o); return true }
    val w = o.getInt("w"); val h = o.getInt("h"); val app = o.optString("a")
    if (app != "" && st.getBoolean("showDock") && e.y > root.height - dp(100)) { dropItem(page, o); val k = st.getJSONArray("dock"); k.put(app); save(); render(); return true }
    var p = page
    if (e.x < dp(32) && p > 0) p-- else if (e.x > root.width - dp(32)) { p++; if (p == pages().length()) pages().put(JSONArray()) }
    val nx = ((v.left + dx) / d.cw).roundToInt(); val ny = ((v.top + dy) / d.ch).roundToInt()
    val target = items(p).find { it !== o && it.has("a") && it.getInt("x") == nx && it.getInt("y") == ny }
    if (app != "" && !app.startsWith("f:") && target != null) {
        val t = target.getString("a"); leave(app)
        if (t.startsWith("f:")) gs().find { "f:" + it.getString("n") == t }?.getJSONArray("a")?.put(app)
        else { var n = 1; while (gs().any { it.getString("n") == "Carpeta $n" }) n++
            leave(t); groups().put(JSONObject().put("n", "Carpeta $n").put("a", JSONArray().put(t).put(app)).put("tab", false)); target.put("a", "f:Carpeta $n") }
        dropItem(page, o)
    } else (if (st.optBoolean("overlap")) nx.coerceIn(0, maxOf(0, cols() - w)) to ny.coerceIn(0, maxOf(0, rows() - h)) else free(p, w, h, nx, ny, o))?.let { (x, y) -> dropItem(page, o); pages().getJSONArray(p).put(o.put("x", x).put("y", y)); page = p }
    save(); render(); return true
}
fun Main.sheet(title: String, opts: List<Pair<String, () -> Unit>>) {
    val d = Dialog(this); d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val box = GridLayout(this).apply { columnCount = 2; setPadding(dp(24), dp(20), dp(24), dp(24)) }
    box.addView(TextView(this).apply { text = title; textSize = 19f; setTextColor(Color.WHITE); setPadding(dp(8), 0, 0, dp(12)) }, GridLayout.LayoutParams(GridLayout.spec(0), GridLayout.spec(0, 2)))
    opts.forEach { (name, f) -> box.addView(TextView(this).apply {
        text = name; textSize = 15f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); background = card(dp(18).toFloat()); elevation = dp(6).toFloat()
        setOnClickListener { d.dismiss(); f() } }, GridLayout.LayoutParams().apply { width = dp(150); height = dp(72); setMargins(dp(6), dp(6), dp(6), dp(6)) }) }
    d.setContentView(box); d.show(); d.glass(); d.window?.setGravity(Gravity.BOTTOM)
}
fun Main.itemMenu(o: JSONObject) { desk?.post { popup(o) } }
fun Main.editMenu() = sheet("Editar inicio", listOf(
    "▦  Widgets" to { toDock = false; widgetPicker() },
    "▁  Widget en el dock" to { toDock = true; widgetPicker() },
    "🖼  Fondo" to { startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo")) },
    "＋  Nueva pantalla" to { pages().put(JSONArray()); page = pages().length() - 1; save(); render() },
    "－  Quitar pantalla" to { if (pages().length() > 1) { items(page).filter { it.has("wg") }.forEach { host.deleteAppWidgetId(it.getInt("wg")) }; pages().remove(page); save(); render() } },
    "⚙  Ajustes" to { settings() }))
fun Main.span(i: AppWidgetProviderInfo): Pair<Int, Int> {
    val k = resources.displayMetrics.density
    var w = ceil(i.minWidth / k / 110).toInt(); var h = ceil(i.minHeight / k / 110).toInt()
    if (Build.VERSION.SDK_INT >= 31 && i.targetCellWidth > 0) { w = i.targetCellWidth; h = i.targetCellHeight }
    return w.coerceIn(1, st.getInt("cols")) to h.coerceIn(1, st.optInt("rows", 6))
}
fun Main.widgetPicker() {
    val d = Dialog(this); d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(32), dp(24), dp(32), dp(24)) }
    fun label(t: String, s: Float) = TextView(this).apply { text = t; textSize = s; setTextColor(Color.WHITE); setPadding(0, dp(8), 0, dp(8)) }
    wm.installedProviders.groupBy { it.provider.packageName }.map { (pkg, l) ->
        (try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }) to l }
        .sortedBy { it.first.lowercase() }.forEach { (name, list) ->
            val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
            box.addView(label("$name  (${list.size})  ▾", 18f).apply { setOnClickListener {
                if (inner.childCount == 0) list.forEach { info ->
                    val (w, h) = span(info)
                    inner.addView(ImageView(this@widgetPicker).apply { adjustViewBounds = true; maxHeight = dp(180)
                        setImageDrawable(info.loadPreviewImage(this@widgetPicker, 0) ?: info.loadIcon(this@widgetPicker, 0))
                        setOnClickListener { d.dismiss(); pending = host.allocateAppWidgetId()
                            if (wm.bindAppWidgetIdIfAllowed(pending, info.provider)) configure()
                            else startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider), 1) } }, -1, -2)
                    inner.addView(label("${info.loadLabel(packageManager)}  ·  $w × $h", 14f))
                }
                inner.visibility = if (inner.visibility == View.GONE) View.VISIBLE else View.GONE } })
            box.addView(inner)
        }
    d.setContentView(ScrollView(this).apply { addView(box) }); d.show(); d.glass(); d.window?.setLayout(-1, -1)
}
fun Main.configure() { if (wm.getAppWidgetInfo(pending)?.configure != null) host.startAppWidgetConfigureActivityForResult(this, pending, 0, 2, null) else place() }
fun Main.place() {
    val i = wm.getAppWidgetInfo(pending) ?: return
    if (toDock) { toDock = false; st.put("dockw", pending); save(); render(); return }
    val (w, h) = span(i); addItem(JSONObject().put("wg", pending), w, h); save(); render()
}
