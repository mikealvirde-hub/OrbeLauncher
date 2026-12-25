package mx.orbe.launcher
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.ClipboardManager
import android.content.pm.*
import android.graphics.*
import android.graphics.drawable.*
import android.os.*
import android.provider.Settings
import android.text.*
import android.view.*
import android.widget.*
import org.json.*
import java.util.concurrent.Executors
import kotlin.math.*

class App(val id: String, val name: String, val cn: ComponentName, val icon: Bitmap)

class Main : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("orbe", 0) }
    private lateinit var st: JSONObject
    private lateinit var root: FrameLayout
    private lateinit var la: LauncherApps
    private lateinit var host: AppWidgetHost
    private lateinit var wm: AppWidgetManager
    private var apps = listOf<App>()
    private var page = 0
    private var drawer: View? = null
    private var grid: GridView? = null
    private var pending = 0
    private val shapes = arrayOf("Círculo", "Squircle", "Cuadrado", "Gota")
    private val def = """{"pages":[[]],"wid":[[]],"dock":[],"hidden":[],"cols":5,"size":56,"shape":1,"labels":true,"showDock":true,"search":false,"bar":true,"g":[1,2,3,1,4,4,5,1,2,4,1]}"""

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun save() = prefs.edit().putString("s", st.toString()).apply()
    private fun list(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private fun pages() = st.getJSONArray("pages")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        st = JSONObject(prefs.getString("s", def)!!)
        if (!st.has("v3")) { st.put("v3", true).put("dcols", 7).put("size", 68).put("dpad", 24); save() }
        la = getSystemService(LauncherApps::class.java)
        wm = AppWidgetManager.getInstance(this)
        host = AppWidgetHost(this, 7)
        root = FrameLayout(this)
        root.setOnApplyWindowInsetsListener { v, i -> val s = i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime()); v.setPadding(s.left, s.top, s.right, s.bottom); i }
        var last = 0L
        root.setOnClickListener { val n = SystemClock.uptimeMillis(); if (n - last < 300) { run(2); last = 0 } else last = n; tap = n }
        root.setOnLongClickListener { editMenu(); true }
        setContentView(root)
        la.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageAdded(p: String, u: UserHandle) = load()
            override fun onPackageRemoved(p: String, u: UserHandle) = load()
            override fun onPackageChanged(p: String, u: UserHandle) = load()
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = load()
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = load()
        })
        load()
    }
    override fun onStart() { super.onStart(); host.startListening() }
    override fun onStop() { super.onStop(); folder?.dismiss(); host.stopListening() }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); page = 0; render() }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); render() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (drawer != null) render() }

    private fun load() {
        io.execute {
        val size = dp(st.getInt("size"))
        val l = la.getActivityList(null, Process.myUserHandle()).filter { it.componentName.packageName != packageName }
            .map { App(it.componentName.flattenToString(), it.label.toString(), it.componentName, shaped(it.getIcon(0), size)) }
            .sortedBy { it.name.lowercase() }
        runOnUiThread { apps = l; render() }
    }
    }
    private fun shaped(d: Drawable, s: Int): Bitmap {
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val f = s.toFloat(); val k = st.getInt("shape")
        val box = RectF(f * .05f, f * .03f, f * .95f, f * .93f)
        val r = floatArrayOf(.5f, .34f, .1f, .5f)[k] * box.width()
        val radii = FloatArray(8) { r }; if (k == 3) { radii[4] = f * .08f; radii[5] = f * .08f }
        val path = Path().apply { addRoundRect(box, radii, Path.Direction.CW) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3F5F9.toInt(); setShadowLayer(f * .05f, 0f, f * .035f, 0xA0000000.toInt()) }
        c.drawPath(path, p)
        c.save(); c.clipPath(path)
        val x = box.left.toInt(); val y = box.top.toInt(); val w = box.width().toInt()
        if (d is AdaptiveIconDrawable) listOfNotNull(d.background, d.foreground).forEach { it.setBounds(x - w / 4, y - w / 4, x + w * 5 / 4, y + w * 5 / 4); it.draw(c) }
        else { d.setBounds(x + w / 8, y + w / 8, x + w * 7 / 8, y + w * 7 / 8); d.draw(c) }
        c.restore()
        p.clearShadowLayer(); p.style = Paint.Style.STROKE; p.strokeWidth = f * .015f
        p.color = Color.WHITE; p.shader = LinearGradient(0f, 0f, 0f, f, 0x99FFFFFF.toInt(), 0x11FFFFFF, Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        return bmp
    }
    private fun open(a: App) = la.startMainActivity(a.cn, Process.myUserHandle(), null, null)

    private fun tile(icon: Bitmap, name: String, label: Boolean, click: () -> Unit, long: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10))
        addView(ImageView(context).apply { setImageBitmap(icon) }, dp(st.getInt("size")), dp(st.getInt("size")))
        if (label) addView(TextView(context).apply { text = name; textSize = 13f; typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(Color.WHITE); setPadding(dp(4), dp(4), dp(4), 0); setShadowLayer(6f, 0f, 2f, Color.BLACK) })
        setOnClickListener { click() }
        setOnLongClickListener { long(); true }
    }
    private fun cell(a: App, label: Boolean): View = tile(a.icon, a.name, label, { open(a) }, { appMenu(a) })

    private var folder: Dialog? = null
    private var tab: String? = null
    private fun groups() = st.optJSONArray("groups") ?: JSONArray().also { st.put("groups", it) }
    private fun gs() = (0 until groups().length()).map { groups().getJSONObject(it) }
    private fun members(g: JSONObject) = list(g.getJSONArray("a"))
    private fun item(id: String, label: Boolean): View? =
        if (id.startsWith("f:")) gs().find { "f:" + it.getString("n") == id }?.let { folderCell(it, label) }
        else apps.find { it.id == id }?.let { cell(it, label) }
    private fun folderCell(g: JSONObject, label: Boolean): View {
        val s = dp(st.getInt("size")); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = 0xB01B2238.toInt() }
        c.drawRoundRect(0f, 0f, s.toFloat(), s.toFloat(), s * .3f, s * .3f, p)
        p.color = Color.BLACK
        val m = members(g).mapNotNull { id -> apps.find { it.id == id } }.take(9)
        m.forEachIndexed { i, a -> val x = s * (.08f + .29f * (i % 3)); val y = s * (.08f + .29f * (i / 3)); c.drawBitmap(a.icon, null, RectF(x, y, x + s * .26f, y + s * .26f), p) }
        return tile(bmp, g.getString("n"), label, { openFolder(g) }, { groupMenu(g) })
    }
    private fun openFolder(g: JSONObject) {
        val d = Dialog(this); d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(28), dp(32), dp(28), dp(32)) }
        box.addView(TextView(this).apply { text = g.getString("n"); textSize = 20f; gravity = Gravity.CENTER; setTextColor(Color.WHITE) })
        val gl = GridLayout(this).apply { columnCount = 4 }
        members(g).mapNotNull { id -> apps.find { it.id == id } }.forEach { gl.addView(cell(it, true), GridLayout.LayoutParams().apply { width = dp(96) }) }
        box.addView(ScrollView(this).apply { addView(gl) })
        d.setContentView(box); d.show(); d.glass(); folder = d
    }
    private fun refresh() { val open = drawer != null; folder?.dismiss(); save(); render(); if (open) showDrawer() }
    private fun ask(title: String, f: (String) -> Unit) {
        val e = EditText(this).apply { isSingleLine = true; setTextColor(Color.WHITE) }
        AlertDialog.Builder(this).setTitle(title).setView(e).setPositiveButton("Guardar") { _, _ ->
            val n = e.text.toString().trim(); if (n != "" && gs().none { it.getString("n") == n }) f(n) }.show().glass()
    }
    private fun leave(id: String) { gs().forEach { g -> g.put("a", JSONArray(members(g).filter { it != id })) } }
    private fun move(a: App) {
        val names = gs().map { it.getString("n") } + "+ Nueva carpeta"
        menu("Mover a", names.toTypedArray()) { i ->
            if (i < names.size - 1) { leave(a.id); groups().getJSONObject(i).getJSONArray("a").put(a.id); refresh() }
            else ask("Nombre de la carpeta") { n -> leave(a.id); groups().put(JSONObject().put("n", n).put("a", JSONArray().put(a.id)).put("tab", false)); refresh() }
        }
    }
    private fun groupMenu(g: JSONObject): Unit = menu(g.getString("n"), arrayOf(if (g.optBoolean("tab")) "Convertir en carpeta" else "Convertir en pestaña", "Renombrar", "Poner o quitar en esta pantalla", "Eliminar")) { i ->
        val id = "f:" + g.getString("n")
        fun drop(new: String?) { val all = (0 until pages().length()).map { pages().getJSONArray(it) } + st.getJSONArray("dock")
            all.forEach { a -> for (j in a.length() - 1 downTo 0) if (a.getString(j) == id) { if (new == null) a.remove(j) else a.put(j, new) } } }
        when (i) {
            0 -> { g.put("tab", !g.optBoolean("tab")); tab = null; refresh() }
            1 -> ask("Nuevo nombre") { n -> drop("f:$n"); g.put("n", n); tab = null; refresh() }
            2 -> { val l = list(pages().getJSONArray(page)).toMutableList(); if (!l.remove(id)) l.add(id); pages().put(page, JSONArray(l)); refresh() }
            3 -> { drop(null); groups().remove(gs().indexOfFirst { it.getString("n") == g.getString("n") }); tab = null; refresh() }
        }
    }
    private fun glass() = GradientDrawable().apply { setColor(0x8010141F.toInt()); cornerRadius = dp(28).toFloat() }

    private fun render() {
        root.removeAllViews(); drawer = null
        requestedOrientation = if (st.optBoolean("rotate", true)) -1 else 1
        window.insetsController?.setSystemBarsAppearance(if (st.optBoolean("dark")) WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS else 0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
        window.insetsController?.let { it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (st.getBoolean("bar")) it.show(WindowInsets.Type.statusBars()) else it.hide(WindowInsets.Type.statusBars()) }
        page = page.coerceIn(0, pages().length() - 1)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val m = dp(st.optInt("margin", 16)); setPadding(m, dp(16), m, dp(12)) }
        if (st.getBoolean("search")) col.addView(TextView(this).apply { text = "Buscar"; setTextColor(Color.LTGRAY); background = glass(); setPadding(dp(22), dp(14), dp(22), dp(14)); setOnClickListener { showDrawer() } })
        val w = st.getJSONArray("wid").getJSONArray(page)
        for (i in 0 until w.length()) { val id = w.getInt(i); wm.getAppWidgetInfo(id)?.let { col.addView(host.createView(this, id, it), -1, dp(150)) } }
        val g = GridLayout(this).apply { columnCount = st.getInt("cols") }
        list(pages().getJSONArray(page)).mapNotNull { item(it, st.getBoolean("labels")) }.forEach {
            g.addView(it, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply { width = 0 })
        }
        col.addView(g, -1, 0); (g.layoutParams as LinearLayout.LayoutParams).weight = 1f
        if (st.optBoolean("dots", true) && pages().length() > 1) col.addView(TextView(this).apply { text = (0 until pages().length()).joinToString("  ") { if (it == page) "●" else "○" }; gravity = Gravity.CENTER; setTextColor(Color.WHITE) })
        if (st.getBoolean("showDock")) col.addView(LinearLayout(this).apply { background = glass(); minimumHeight = dp(80)
            list(st.getJSONArray("dock")).mapNotNull { item(it, false) }.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) } })
        root.addView(col)
    }

    private fun showDrawer() {
        val hidden = list(st.getJSONArray("hidden")); fun entries(q: String): List<String> {
            val ok = apps.filter { it.id !in hidden && it.name.contains(q, true) }.map { it.id }
            if (q != "") return ok
            val t = gs().find { it.getString("n") == tab }
            if (t != null) return ok.filter { it in members(t) }
            val used = gs().flatMap { members(it) }.toSet()
            return gs().filter { !it.optBoolean("tab") }.map { "f:" + it.getString("n") } + ok.filter { it !in used }
        }
        var shown = entries("")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = card(0f, 0xFF1A2342.toInt(), 0xFF090C15.toInt()).apply { alpha = st.optInt("dalpha", 90) * 255 / 100 }; setPadding(dp(16), dp(12), dp(16), 0); isClickable = true }
        val q = EditText(this).apply { hint = "Buscar apps"; isSingleLine = true; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        val gv = GridView(this).apply { numColumns = st.optInt("dcols", st.getInt("cols")) }
        val ad = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(i: Int) = shown[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: ViewGroup?): View { val x = item(shown[i], true) ?: View(this@Main); val y = dp(st.optInt("dpad", 24)); x.setPadding(0, y, 0, y); return x }
        }
        gv.adapter = ad
        q.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { shown = entries(s?.toString() ?: ""); ad.notifyDataSetChanged() }
            override fun afterTextChanged(s: Editable?) {}
        })
        if (st.optBoolean("dsearch")) box.addView(q)
        val tabs = gs().filter { it.optBoolean("tab") }
        if (tabs.isNotEmpty()) {
            val row = LinearLayout(this)
            (listOf<JSONObject?>(null) + tabs).forEach { g ->
                val n = g?.getString("n")
                row.addView(TextView(this).apply { text = n ?: "Todas"; setTextColor(Color.WHITE); setPadding(dp(20), dp(10), dp(20), dp(10))
                    if (n == tab) { background = card(dp(24).toFloat(), 0xFF5B74E0.toInt(), 0xFF35428C.toInt()); elevation = dp(8).toFloat() }
                    setOnClickListener { tab = n; render(); showDrawer() }
                    setOnLongClickListener { g?.let { groupMenu(it) }; true } }, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(6), dp(8), dp(6), dp(8)) })
            }
            box.addView(HorizontalScrollView(this).apply { addView(row) })
        }
        box.addView(gv); root.addView(box)
        box.translationY = root.height.toFloat(); box.animate().translationY(0f).setDuration(ms()).start()
        if (st.optBoolean("dsearch") && st.optBoolean("kb")) q.post { q.requestFocus(); q.windowInsetsController?.show(WindowInsets.Type.ime()) }
        drawer = box; grid = gv
    }

    private fun run(i: Int) {
        when (st.getJSONArray("g").getInt(i)) {
            1 -> showDrawer()
            2 -> global(4)
            3 -> global(8)
            4 -> settings()
            5 -> { page = 0; render() }
            6 -> global(5)
            7 -> global(3)
            8 -> { st.put("showDock", !st.getBoolean("showDock")); save(); render() }
        }
    }
    private fun global(a: Int) { Acc.me?.performGlobalAction(a) ?: startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

    private var x0 = 0f; private var y0 = 0f; private var tap = 0L; private var dbl = false; private var multi = false
    private var two = FloatArray(3); private var now = FloatArray(3)
    private fun geo(e: MotionEvent): FloatArray { val x = e.getX(1) - e.getX(0); val y = e.getY(1) - e.getY(0)
        return floatArrayOf(hypot(x, y), Math.toDegrees(atan2(y, x).toDouble()).toFloat(), (e.getY(0) + e.getY(1)) / 2) }
    private fun cancel(e: MotionEvent) { val c = MotionEvent.obtain(e); c.action = MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(c); c.recycle() }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; multi = false; dbl = SystemClock.uptimeMillis() - tap < 300 }
            MotionEvent.ACTION_POINTER_DOWN -> if (drawer == null && e.pointerCount == 2) { multi = true; two = geo(e); now = two; cancel(e) }
            MotionEvent.ACTION_MOVE -> if (multi && e.pointerCount >= 2) now = geo(e)
            MotionEvent.ACTION_UP -> {
                val dx = e.x - x0; val dy = e.y - y0
                if (multi) {
                    val r = (now[1] - two[1] + 540) % 360 - 180; val z = now[0] - two[0]; val y = now[2] - two[2]
                    if (abs(r) > 25) run(if (r > 0) 9 else 10) else if (abs(z) > dp(60)) run(if (z < 0) 5 else 6) else if (abs(y) > dp(50)) run(if (y < 0) 7 else 8)
                    return true
                }
                if (drawer != null) { if (dy > dp(100) && abs(dy) > abs(dx) && grid?.canScrollVertically(-1) == false) { cancel(e); render(); return true } }
                else if (abs(dx) > dp(70) && abs(dx) > abs(dy)) { cancel(e); page += if (dx < 0) 1 else -1; if (st.optBoolean("loop")) page = (page + pages().length()) % pages().length(); render()
                    root.getChildAt(0).apply { translationX = if (dx < 0) root.width.toFloat() else -root.width.toFloat(); animate().translationX(0f).setDuration(ms()).start() }; return true }
                else if (abs(dy) > dp(60)) { cancel(e); run(if (dbl) (if (dy < 0) 3 else 4) else (if (dy < 0) 0 else 1)); return true }
            }
        }
        return if (multi) true else super.dispatchTouchEvent(e)
    }

    private fun menu(title: String, items: Array<String>, f: (Int) -> Unit) { AlertDialog.Builder(this).setTitle(title).setItems(items) { _, i -> f(i) }.show().glass() }
    private fun toggle(key: String, id: String) { val l = list(st.getJSONArray(key)).toMutableList(); if (!l.remove(id)) l.add(id); st.put(key, JSONArray(l)); save(); render() }
    private fun appMenu(a: App): Unit = menu(a.name, arrayOf("Poner o quitar en esta pantalla", "Poner o quitar en el dock", "Ocultar del cajón", "Información", "Mover a carpeta", "Quitar de carpeta")) { i ->
        if (i < 2 && st.optBoolean("lock")) return@menu
        when (i) {
            0 -> { val l = list(pages().getJSONArray(page)).toMutableList(); if (!l.remove(a.id)) l.add(a.id); pages().put(page, JSONArray(l)); save(); render() }
            1 -> toggle("dock", a.id)
            2 -> toggle("hidden", a.id)
            3 -> la.startAppDetailsActivity(a.cn, Process.myUserHandle(), null, null)
            4 -> move(a)
            5 -> { leave(a.id); refresh() }
        }
    }
    private fun editMenu(): Unit = menu("Editar inicio", arrayOf("Añadir pantalla", "Eliminar esta pantalla", "Añadir widget", "Quitar widgets", "Fondo de pantalla", "Ajustes")) { i ->
        val wid = st.getJSONArray("wid")
        if (i < 4 && st.optBoolean("lock")) return@menu
        when (i) {
            0 -> { pages().put(JSONArray()); wid.put(JSONArray()); page = pages().length() - 1 }
            1 -> if (pages().length() > 1) { clearWidgets(); pages().remove(page); wid.remove(page) }
            2 -> pickWidget()
            3 -> clearWidgets()
            4 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo"))
            5 -> settings()
        }
        save(); if (i < 4) render()
    }
    private fun clearWidgets() { val w = st.getJSONArray("wid").getJSONArray(page); for (i in 0 until w.length()) host.deleteAppWidgetId(w.getInt(i)); st.getJSONArray("wid").put(page, JSONArray()) }
    private fun pickWidget() {
        val l = wm.installedProviders
        menu("Widgets", l.map { it.loadLabel(packageManager) }.toTypedArray()) { i ->
            pending = host.allocateAppWidgetId()
            if (wm.bindAppWidgetIdIfAllowed(pending, l[i].provider)) configure()
            else startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, l[i].provider), 1)
        }
    }
    private fun configure() { if (wm.getAppWidgetInfo(pending)?.configure != null) host.startAppWidgetConfigureActivityForResult(this, pending, 0, 2, null) else place() }
    private fun place() { st.getJSONArray("wid").getJSONArray(page).put(pending); save(); render() }
    override fun onActivityResult(q: Int, r: Int, d: Intent?) { if (r != RESULT_OK) host.deleteAppWidgetId(pending) else if (q == 1) configure() else place() }

    private fun settings() { save(); startActivity(Intent(this, Config::class.java)) }
    override fun onResume() {
        super.onResume()
        val n = prefs.getString("s", def)!!
        if (n != st.toString()) { st = JSONObject(n); load() }
    }
    private fun ms() = if (st.optBoolean("anim", true)) 180L else 0L
}
