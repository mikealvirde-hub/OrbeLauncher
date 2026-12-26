package mx.orbe.launcher
import android.app.*
import android.appwidget.*
import android.content.*
import android.content.ClipboardManager
import android.content.pm.*
import android.graphics.drawable.BitmapDrawable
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
    val io = Executors.newSingleThreadExecutor()
    val prefs by lazy { getSharedPreferences("orbe", 0) }
    lateinit var st: JSONObject
    lateinit var root: FrameLayout
    lateinit var la: LauncherApps
    lateinit var host: AppWidgetHost
    lateinit var wm: AppWidgetManager
    var apps = listOf<App>()
    var page = 0
    var drawer: View? = null
    var grid: GridView? = null
    var pending = 0
    var desk: Desk? = null
    var drag: View? = null
    var dragItem: JSONObject? = null
    var resizing: JSONObject? = null
    var fresh = false
    var onWidget = false
    var base = intArrayOf(0, 0, 1, 1)
    var frame: View? = null
    var edge = -1
    var touched: JSONObject? = null
    var dockPage = 0
    var feed = false
    var searching = false
    var iconFor = ""
    var toDock = false
    var dpage = 0
    var turn: ((Int) -> Unit)? = null
    var backed = ""
    val shapes = arrayOf("Círculo", "Squircle", "Cuadrado", "Gota")
    val def = """{"pages":[[]],"wid":[[]],"dock":[],"hidden":[],"cols":5,"size":56,"shape":1,"labels":true,"showDock":true,"search":false,"bar":true,"g":[1,2,3,1,4,4,5,1,2,4,1]}"""

    fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    fun save() = prefs.edit().putString("s", st.toString()).apply()
    fun list(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    fun pages() = st.getJSONArray("desk")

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
    override fun onStop() { super.onStop(); folder?.dismiss(); backup(); host.stopListening() }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); if (hasWindowFocus() && drawer == null && page == 0) run(11) else { page = 0; render() } }
    override fun onConfigurationChanged(c: android.content.res.Configuration) { super.onConfigurationChanged(c); render() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (drawer != null) render() }

    fun load() {
        io.execute {
        val size = dp(st.getInt("size"))
        val pack = packIcons(st.optString("pack"))
            val l = la.getActivityList(null, Process.myUserHandle()).filter { it.componentName.packageName != packageName }
            .map { App(it.componentName.flattenToString(), obj("names").optString(it.componentName.flattenToString(), it.label.toString()), it.componentName, BitmapFactory.decodeFile(iconFile(it.componentName.flattenToString()).path)?.let { b -> square(BitmapDrawable(resources, b), size).let { q -> shaped(BitmapDrawable(resources, q), size) } } ?: pack(it.componentName)?.let { d -> Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, size, size); d.draw(Canvas(b)) } } ?: shaped(it.getIcon(0), size)) }
            .sortedBy { it.name.lowercase() }
        runOnUiThread { apps = l; render() }
    }
    }
    fun shaped(d: Drawable, s: Int): Bitmap {
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val f = s.toFloat(); val k = st.getInt("shape")
        val box = RectF(f * .05f, f * .03f, f * .95f, f * .93f)
        val r = floatArrayOf(.5f, .34f, .1f, .5f, .5f)[k] * box.width()
        val radii = FloatArray(8) { r }; if (k == 3) { radii[4] = f * .08f; radii[5] = f * .08f }; if (k == 4) for (j in intArrayOf(2, 3, 6, 7)) radii[j] = f * .08f
        val path = Path().apply { addRoundRect(box, radii, Path.Direction.CW) }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3F5F9.toInt(); setShadowLayer(f * .05f, 0f, f * .035f, 0xA0000000.toInt()) }
        c.drawPath(path, p)
        c.save(); c.clipPath(path)
        val x = box.left.toInt(); val y = box.top.toInt(); val w = box.width().toInt()
        if (d is AdaptiveIconDrawable) listOfNotNull(d.background, d.foreground).forEach { it.setBounds(x - w / 4, y - w / 4, x + w * 5 / 4, y + w * 5 / 4); it.draw(c) }
        else {
            val t = Bitmap.createBitmap(w, w, Bitmap.Config.ARGB_8888); d.setBounds(0, 0, w, w); d.draw(Canvas(t))
            val i = if (Color.alpha(t.getPixel(w / 8, w / 8)) > 200) 0 else w / 8
            d.setBounds(x + i, y + i, x + w - i, y + w - i); d.draw(c) }
        c.restore()
        p.clearShadowLayer(); p.style = Paint.Style.STROKE; p.strokeWidth = f * .015f
        p.color = Color.WHITE; p.shader = LinearGradient(0f, 0f, 0f, f, 0x99FFFFFF.toInt(), 0x11FFFFFF, Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        return bmp
    }
    fun open(a: App) { obj("use").put(a.id, obj("use").optInt(a.id) + 1); save(); la.startMainActivity(a.cn, Process.myUserHandle(), null, null) }

    fun tile(icon: Bitmap, name: String, label: Boolean, click: () -> Unit, long: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10))
        addView(ImageView(context).apply { setImageBitmap(icon) }, dp(st.getInt("size")), dp(st.getInt("size")))
        if (label) addView(TextView(context).apply { text = name; textSize = 13f; typeface = Typeface.create("sans-serif-condensed", Typeface.NORMAL); gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(Color.WHITE); setPadding(dp(4), dp(4), dp(4), 0); setShadowLayer(6f, 0f, 2f, Color.BLACK) })
        setOnClickListener { click() }
        setOnLongClickListener { long(); true }
    }
    fun badge(b: Bitmap, n: Int): Bitmap {
        val x = b.copy(Bitmap.Config.ARGB_8888, true); val c = Canvas(x); val r = x.width * .17f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFF5A36.toInt() }
        c.drawCircle(x.width - r, r, r, p); p.color = Color.WHITE; p.textSize = r * 1.3f; p.textAlign = Paint.Align.CENTER
        c.drawText(if (n > 9) "9+" else n.toString(), x.width - r, r * 1.45f, p); return x
    }
    fun photo(b: Bitmap, pic: Bitmap): Bitmap {
        val x = b.copy(Bitmap.Config.ARGB_8888, true); val c = Canvas(x); val r = x.width * .22f
        val box = RectF(x.width - r * 2, 0f, x.width.toFloat(), r * 2)
        c.save(); c.clipPath(Path().apply { addOval(box, Path.Direction.CW) }); c.drawBitmap(pic, null, box, Paint(Paint.FILTER_BITMAP_FLAG)); c.restore(); return x
    }
    fun cell(a: App, label: Boolean): View = tile(Badges.photos[a.cn.packageName]?.takeIf { st.optBoolean("badges", true) && st.optBoolean("bphoto") }?.let { photo(a.icon, it) } ?: Badges.counts[a.cn.packageName]?.takeIf { st.optBoolean("badges", true) }?.let { badge(a.icon, it) } ?: a.icon, a.name, label, { open(a) }, { appMenu(a) })

    var folder: Dialog? = null
    var tab: String? = null
    fun groups() = st.optJSONArray("groups") ?: JSONArray().also { st.put("groups", it) }
    fun gs() = (0 until groups().length()).map { groups().getJSONObject(it) }
    fun members(g: JSONObject) = list(g.getJSONArray("a"))
    fun item(id: String, label: Boolean): View? =
        if (id.startsWith("f:")) gs().find { "f:" + it.getString("n") == id }?.let { folderCell(it, label) }
        else apps.find { it.id == id }?.let { cell(it, label) }
    fun folderCell(g: JSONObject, label: Boolean): View {
        val s = dp(st.getInt("size")); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = intArrayOf(0xB01B2238.toInt(), 0x80FFFFFF.toInt(), 0xE6000000.toInt(), 0)[st.optInt("fcolor")] }
        c.drawRoundRect(0f, 0f, s.toFloat(), s.toFloat(), s * floatArrayOf(.3f, .5f, .1f)[st.optInt("fshape")], s * floatArrayOf(.3f, .5f, .1f)[st.optInt("fshape")], p)
        p.color = Color.BLACK
        val m = members(g).mapNotNull { id -> apps.find { it.id == id } }.take(9)
        m.forEachIndexed { i, a -> val x = s * (.08f + .29f * (i % 3)); val y = s * (.08f + .29f * (i / 3)); c.drawBitmap(a.icon, null, RectF(x, y, x + s * .26f, y + s * .26f), p) }
        return tile(bmp, g.getString("n"), label, { openFolder(g) }, { groupMenu(g) })
    }
    fun openFolder(g: JSONObject) {
        val d = Dialog(this); d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(28), dp(32), dp(28), dp(32)) }
        box.addView(TextView(this).apply { text = g.getString("n"); textSize = 20f; gravity = Gravity.CENTER; setTextColor(Color.WHITE) })
        val gl = GridLayout(this).apply { columnCount = st.optInt("fcols", 4) }
        members(g).mapNotNull { id -> apps.find { it.id == id } }.forEach { gl.addView(cell(it, true), GridLayout.LayoutParams().apply { width = dp(96) }) }
        box.addView(ScrollView(this).apply { addView(gl) })
        d.setContentView(box); d.show(); d.glass(); if (st.optInt("fmode") == 1) d.window?.setLayout(-1, -1); folder = d
    }
    fun refresh() { val open = drawer != null; folder?.dismiss(); save(); render(); if (open) showDrawer() }
    fun ask(title: String, f: (String) -> Unit) {
        val e = EditText(this).apply { isSingleLine = true; setTextColor(Color.WHITE) }
        AlertDialog.Builder(this).setTitle(title).setView(e).setPositiveButton("Guardar") { _, _ ->
            val n = e.text.toString().trim(); if (n != "" && gs().none { it.getString("n") == n }) f(n) }.show().glass()
    }
    fun leave(id: String) { gs().forEach { g -> g.put("a", JSONArray(members(g).filter { it != id })) } }
    fun move(a: App) {
        val names = gs().map { it.getString("n") } + "+ Nueva carpeta"
        menu("Mover a", names.toTypedArray()) { i ->
            if (i < names.size - 1) { leave(a.id); groups().getJSONObject(i).getJSONArray("a").put(a.id); refresh() }
            else ask("Nombre de la carpeta") { n -> leave(a.id); groups().put(JSONObject().put("n", n).put("a", JSONArray().put(a.id)).put("tab", false)); refresh() }
        }
    }
    fun groupMenu(g: JSONObject): Unit = menu(g.getString("n"), arrayOf(if (g.optBoolean("tab")) "Convertir en carpeta" else "Convertir en pestaña", "Renombrar", "Poner o quitar en esta pantalla", "Eliminar")) { i ->
        val id = "f:" + g.getString("n")
        fun drop(new: String?) { for (p in 0 until pages().length()) items(p).filter { it.optString("a") == id }.forEach { if (new == null) dropItem(p, it) else it.put("a", new) }
            val a = st.getJSONArray("dock"); for (j in a.length() - 1 downTo 0) if (a.getString(j) == id) { if (new == null) a.remove(j) else a.put(j, new) } }
        when (i) {
            0 -> { g.put("tab", !g.optBoolean("tab")); tab = null; refresh() }
            1 -> ask("Nuevo nombre") { n -> drop("f:$n"); g.put("n", n); tab = null; refresh() }
            2 -> { toggleDesk(id); refresh() }
            3 -> { drop(null); groups().remove(gs().indexOfFirst { it.getString("n") == g.getString("n") }); tab = null; refresh() }
        }
    }
    fun glass() = GradientDrawable().apply { setColor(0x8010141F.toInt()); cornerRadius = dp(28).toFloat() }

    fun render() {
        root.removeAllViews(); drawer = null; desk = null; feed = false; resizing = null; frame = null; ensureDesk(); applySkin()
        requestedOrientation = if (st.optBoolean("rotate", true)) -1 else 1
        window.insetsController?.setSystemBarsAppearance(if (st.optBoolean("dark")) WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS else 0, WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS)
        window.insetsController?.let { it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (st.getBoolean("bar")) it.show(WindowInsets.Type.statusBars()) else it.hide(WindowInsets.Type.statusBars()) }
        page = page.coerceIn(0, pages().length() - 1)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; val m = dp(st.optInt("margin", 16)); setPadding(m, dp(16), m, dp(12)) }
        if (st.getBoolean("search")) col.addView(TextView(this).apply { text = st.optString("stext", "Buscar"); setTextColor(Color.LTGRAY); background = glass().apply { cornerRadius = dp(st.optInt("sradius", 28)).toFloat(); alpha = st.optInt("salpha", 60) * 255 / 100 }; setPadding(dp(22), dp(14), dp(22), dp(14)); setOnClickListener { searching = true; showDrawer() } })
        col.addView(buildDesk(), LinearLayout.LayoutParams(-1, 0, 1f))
        if (st.optBoolean("dots", true) && pages().length() > 1) col.addView(TextView(this).apply { text = (0 until pages().length()).joinToString("  ") { if (it == page) "●" else "○" }; gravity = Gravity.CENTER; setTextColor(Color.WHITE) })
        if (st.optBoolean("dsb")) col.addView(TextView(this).apply { text = st.optString("stext", "Buscar"); setTextColor(Color.LTGRAY); background = glass(); setPadding(dp(22), dp(12), dp(22), dp(12)); setOnClickListener { searching = true; showDrawer() } }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        if (st.getBoolean("showDock") && st.has("dockw")) wm.getAppWidgetInfo(st.getInt("dockw"))?.let { info ->
            val box = Hold(this, { onWidget = true }, { sheet("Widget del dock", listOf("✕  Quitar" to { host.deleteAppWidgetId(st.getInt("dockw")); st.remove("dockw"); save(); render() })) })
            box.addView(host.createView(applicationContext, st.getInt("dockw"), info)); col.addView(box, -1, dp(90))
        }
        if (st.getBoolean("showDock")) col.addView(LinearLayout(this).apply { background = glass().apply { alpha = intArrayOf(255, 0, 255)[st.optInt("dstyle")]; if (st.optInt("dstyle") == 2) setColor(0xFF10141F.toInt()) }; minimumHeight = dp(80)
            list(st.getJSONArray("dock")).chunked(st.optInt("dockn", 5)).let { c -> dockPage = dockPage.coerceIn(0, maxOf(0, c.size - 1)); c.getOrNull(dockPage) ?: emptyList() }.mapNotNull { item(it, false) }.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f)) } })
        root.addView(col)
    }

    fun showDrawer() {
        val hidden = list(st.getJSONArray("hidden")); fun entries(q: String): List<String> {
            val ok = apps.filter { it.id !in hidden && it.name.contains(q, true) }.map { it.id }
            if (q != "") return ok
            val t = gs().find { it.getString("n") == tab }
            if (t != null) return ok.filter { it in members(t) }
            val used = gs().flatMap { members(it) }.toSet()
            val top = if (st.optBoolean("freq")) ok.filter { obj("use").optInt(it) > 0 }.sortedByDescending { obj("use").optInt(it) }.take(st.optInt("dcols", 7)) else emptyList()
            return top + gs().filter { !it.optBoolean("tab") }.map { "f:" + it.getString("n") } + ok.filter { it !in used }
        }
        fun slice(q: String): List<String> {
            val all = entries(q); if (st.optInt("dview") != 2) return all
            val sheets = all.chunked(st.optInt("dcols", 7) * 5); dpage = dpage.coerceIn(0, maxOf(0, sheets.size - 1))
            return sheets.getOrNull(dpage) ?: emptyList()
        }
        var shown = slice("")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = card(0f, 0xFF1A2342.toInt(), 0xFF090C15.toInt()).apply { alpha = st.optInt("dalpha", 90) * 255 / 100 }; setPadding(dp(16), dp(12), dp(16), 0); isClickable = true }
        val q = EditText(this).apply { hint = "Buscar apps"; isSingleLine = true; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        val gv = GridView(this).apply { numColumns = st.optInt("dcols", st.getInt("cols")) }
        val ad = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(i: Int) = shown[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: ViewGroup?): View { val x = item(shown[i], true) ?: View(this@Main); val list = st.optInt("dview") == 1; val y = dp(if (list) 6 else st.optInt("dpad", 24)); x.setPadding(if (list) dp(24) else 0, y, 0, y)
                if (list && x is LinearLayout) { x.orientation = LinearLayout.HORIZONTAL; x.gravity = Gravity.CENTER_VERTICAL }; return x }
        }
        gv.adapter = ad
        turn = { step -> dpage += step; shown = slice(q.text.toString()); ad.notifyDataSetChanged() }
        if (st.optInt("dview") == 1) gv.numColumns = 1
        gv.isFastScrollEnabled = st.optBoolean("fast")
        val found = LinearLayout(this)
        q.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { results(s?.toString() ?: "", found); dpage = 0; shown = slice(s?.toString() ?: ""); ad.notifyDataSetChanged() }
            override fun afterTextChanged(s: Editable?) {}
        })
        val find = searching || st.optBoolean("dsearch"); searching = false
        if (find) { box.addView(q); box.addView(HorizontalScrollView(this).apply { addView(found) }) }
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
        root.getChildAt(0).visibility = View.INVISIBLE
        box.translationY = root.height.toFloat(); box.animate().translationY(0f).setDuration(ms()).start()
        if (find && (st.optBoolean("kb") || !st.optBoolean("dsearch"))) q.post { q.requestFocus(); q.windowInsetsController?.show(WindowInsets.Type.ime()) }
        drawer = box; grid = gv
    }

    fun run(i: Int) {
        when (st.getJSONArray("g").optInt(i)) {
            1 -> showDrawer()
            2 -> global(4)
            3 -> global(8)
            4 -> settings()
            5 -> { page = 0; render() }
            10 -> { searching = true; showDrawer() }
            9 -> apps.find { it.id == st.optJSONObject("ga")?.optString("$i") }?.let { open(it) }
            6 -> global(5)
            7 -> global(3)
            8 -> { st.put("showDock", !st.getBoolean("showDock")); save(); render() }
        }
    }
    fun global(a: Int) { Acc.me?.performGlobalAction(a) ?: startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

    var x0 = 0f; var y0 = 0f; var tap = 0L; var dbl = false; var multi = false
    var two = FloatArray(3); var now = FloatArray(3)
    fun geo(e: MotionEvent): FloatArray { val x = e.getX(1) - e.getX(0); val y = e.getY(1) - e.getY(0)
        return floatArrayOf(hypot(x, y), Math.toDegrees(atan2(y, x).toDouble()).toFloat(), (e.getY(0) + e.getY(1)) / 2) }
    fun cancel(e: MotionEvent) { val c = MotionEvent.obtain(e); c.action = MotionEvent.ACTION_CANCEL; super.dispatchTouchEvent(c); c.recycle() }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        if (handleDrag(e)) return true
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { onWidget = false; touched = null
            desk?.let { d -> val a = IntArray(2); d.getLocationInWindow(a)
                val x = ((e.x - a[0]) / maxOf(1, d.cw)).toInt(); val y = ((e.y - a[1]) / maxOf(1, d.ch)).toInt()
                touched = items(page).find { it.has("a") && x >= it.getInt("x") && x < it.getInt("x") + it.getInt("w") && y >= it.getInt("y") && y < it.getInt("y") + it.getInt("h") } } }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; multi = false; dbl = SystemClock.uptimeMillis() - tap < 300 }
            MotionEvent.ACTION_POINTER_DOWN -> if (drawer == null && e.pointerCount == 2) { multi = true; two = geo(e); now = two; cancel(e) }
            MotionEvent.ACTION_MOVE -> if (multi && e.pointerCount >= 2) now = geo(e)
            MotionEvent.ACTION_UP -> {
                if (onWidget && drawer == null) return super.dispatchTouchEvent(e)
                val dx = e.x - x0; val dy = e.y - y0
                if (multi) {
                    val r = (now[1] - two[1] + 540) % 360 - 180; val z = now[0] - two[0]; val y = now[2] - two[2]
                    if (abs(r) > 25) run(if (r > 0) 9 else 10) else if (abs(z) > dp(60)) run(if (z < 0) 5 else 6) else if (abs(y) > dp(50)) run(if (y < 0) 7 else 8)
                    return true
                }
                if (drawer != null) { if (!feed && st.optInt("dview") == 2 && abs(dx) > dp(70) && abs(dx) > abs(dy)) { cancel(e); turn?.invoke(if (dx < 0) 1 else -1); return true }
                    if (feed && dx < -dp(70) && abs(dx) > abs(dy)) { cancel(e); render(); return true }
                    if (dy > dp(100) && abs(dy) > abs(dx) && grid?.canScrollVertically(-1) == false) { cancel(e); render(); return true } }
                else if (abs(dx) > dp(70) && abs(dx) > abs(dy) && st.getBoolean("showDock") && y0 > root.height - dp(110)) {
                    val n = st.getJSONArray("dock").length(); val per = st.optInt("dockn", 5); val total = maxOf(1, (n + per - 1) / per)
                    cancel(e); dockPage = (dockPage + (if (dx < 0) 1 else -1) + total) % total; render(); return true }
                else if (abs(dx) > dp(70) && abs(dx) > abs(dy)) { cancel(e); if (dx > 0 && page == 0 && st.optBoolean("feed", true)) { showFeed(); return true }; page += if (dx < 0) 1 else -1; if (st.optBoolean("loop")) page = (page + pages().length()) % pages().length(); render()
                    root.getChildAt(0).apply { val s = if (dx < 0) 1f else -1f
                        when (st.optInt("fx")) { 1 -> { rotationY = 70f * s; translationX = root.width * .6f * s }
                            2 -> { scaleX = .75f; scaleY = .75f; alpha = 0f }
                            else -> translationX = root.width * s }
                        animate().translationX(0f).rotationY(0f).scaleX(1f).scaleY(1f).alpha(1f).setDuration(ms()).start() }; return true }
                else if (abs(dy) > dp(60)) { cancel(e)
                    val own = touched?.optString(if (dy < 0) "up" else "down") ?: ""
                    if (own != "") { apps.find { it.id == own }?.let { open(it) }; return true }
                    run(if (dbl) (if (dy < 0) 3 else 4) else (if (dy < 0) 0 else 1)); return true }
            }
        }
        return if (multi) true else super.dispatchTouchEvent(e)
    }

    fun menu(title: String, items: Array<String>, f: (Int) -> Unit) { AlertDialog.Builder(this).setTitle(title).setItems(items) { _, i -> f(i) }.show().glass() }
    fun toggle(key: String, id: String) { val l = list(st.getJSONArray(key)).toMutableList(); if (!l.remove(id)) l.add(id); st.put(key, JSONArray(l)); save(); render() }
    fun appMenu(a: App): Unit = menu(a.name, arrayOf("Poner o quitar en esta pantalla", "Poner o quitar en el dock", "Ocultar del cajón", "Información", "Mover a carpeta", "Quitar de carpeta", "Editar")) { i ->
        if (i < 2 && st.optBoolean("lock")) return@menu
        when (i) {
            0 -> { toggleDesk(a.id); save(); render() }
            1 -> toggle("dock", a.id)
            2 -> toggle("hidden", a.id)
            3 -> la.startAppDetailsActivity(a.cn, Process.myUserHandle(), null, null)
            4 -> move(a)
            5 -> { leave(a.id); refresh() }
            6 -> editApp(a)
        }
    }
    override fun onActivityResult(q: Int, r: Int, d: Intent?) { if (q == 7) { d?.data?.let { u -> contentResolver.openInputStream(u)?.use { input -> iconFile(iconFor).outputStream().use { input.copyTo(it) } }; load() }; return }
        if (r != RESULT_OK) host.deleteAppWidgetId(pending) else if (q == 1) configure() else place() }

    fun settings() { save(); startActivity(Intent(this, Config::class.java)) }
    override fun onResume() {
        super.onResume()
        Badges.changed = { runOnUiThread { if (drawer == null && drag == null && resizing == null) render() } }
        val n = prefs.getString("s", def)!!
        if (n != st.toString()) { st = JSONObject(n); load() } else if (drawer == null) render()
    }
    fun backup() {
        val u = prefs.getString("auto", null) ?: return
        val text = st.toString(); if (text == backed) return
        io.execute { runCatching { contentResolver.openOutputStream(android.net.Uri.parse(u), "wt")?.use { it.write(text.toByteArray()) }; backed = text } }
    }
    fun ms() = if (st.optBoolean("anim", true)) 180L * st.optInt("speed", 100) / 100 else 0L
}
