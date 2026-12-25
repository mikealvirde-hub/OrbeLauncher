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
    private val gestures = arrayOf("Deslizar arriba", "Deslizar abajo", "Doble toque", "Doble toque y arriba", "Doble toque y abajo", "Pellizcar", "Separar", "Dos dedos arriba", "Dos dedos abajo", "Girar horario", "Girar antihorario")
    private val actions = arrayOf("Nada", "Abrir cajón", "Notificaciones", "Bloquear pantalla", "Ajustes", "Pantalla principal")
    private val shapes = arrayOf("Círculo", "Squircle", "Cuadrado", "Gota")
    private val def = """{"pages":[[]],"wid":[[]],"dock":[],"hidden":[],"cols":5,"size":56,"shape":1,"labels":true,"showDock":true,"search":false,"bar":true,"g":[1,2,3,1,4,4,5,1,2,4,1]}"""

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun save() = prefs.edit().putString("s", st.toString()).apply()
    private fun list(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private fun pages() = st.getJSONArray("pages")

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        st = JSONObject(prefs.getString("s", def)!!)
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
    override fun onStop() { super.onStop(); host.stopListening() }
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
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val f = s.toFloat()
        val r = floatArrayOf(.5f, .32f, .08f, .5f)[st.getInt("shape")] * f
        val radii = FloatArray(8) { r }; if (st.getInt("shape") == 3) { radii[4] = f * .08f; radii[5] = f * .08f }
        c.clipPath(Path().apply { addRoundRect(0f, 0f, f, f, radii, Path.Direction.CW) })
        if (d is AdaptiveIconDrawable) listOfNotNull(d.background, d.foreground).forEach { it.setBounds(-s / 4, -s / 4, s * 5 / 4, s * 5 / 4); it.draw(c) }
        else { d.setBounds(0, 0, s, s); d.draw(c) }
        return bmp
    }
    private fun open(a: App) = la.startMainActivity(a.cn, Process.myUserHandle(), null, null)

    private fun cell(a: App, label: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(0, dp(10), 0, dp(10))
        addView(ImageView(context).apply { setImageBitmap(a.icon); elevation = dp(4).toFloat() }, dp(st.getInt("size")), dp(st.getInt("size")))
        if (label) addView(TextView(context).apply { text = a.name; textSize = 12f; gravity = Gravity.CENTER; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setTextColor(Color.WHITE); setShadowLayer(6f, 0f, 2f, Color.BLACK) })
        setOnClickListener { open(a) }
        setOnLongClickListener { appMenu(a); true }
    }
    private fun glass() = GradientDrawable().apply { setColor(0x8010141F.toInt()); cornerRadius = dp(28).toFloat() }

    private fun render() {
        root.removeAllViews(); drawer = null
        window.insetsController?.let { it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (st.getBoolean("bar")) it.show(WindowInsets.Type.statusBars()) else it.hide(WindowInsets.Type.statusBars()) }
        page = page.coerceIn(0, pages().length() - 1)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(12)) }
        if (st.getBoolean("search")) col.addView(TextView(this).apply { text = "Buscar"; setTextColor(Color.LTGRAY); background = glass(); setPadding(dp(22), dp(14), dp(22), dp(14)); setOnClickListener { showDrawer() } })
        val w = st.getJSONArray("wid").getJSONArray(page)
        for (i in 0 until w.length()) { val id = w.getInt(i); wm.getAppWidgetInfo(id)?.let { col.addView(host.createView(this, id, it), -1, dp(150)) } }
        val g = GridLayout(this).apply { columnCount = st.getInt("cols") }
        list(pages().getJSONArray(page)).mapNotNull { id -> apps.find { it.id == id } }.forEach {
            g.addView(cell(it, st.getBoolean("labels")), GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).apply { width = 0 })
        }
        col.addView(g, -1, 0); (g.layoutParams as LinearLayout.LayoutParams).weight = 1f
        if (pages().length() > 1) col.addView(TextView(this).apply { text = (0 until pages().length()).joinToString("  ") { if (it == page) "●" else "○" }; gravity = Gravity.CENTER; setTextColor(Color.WHITE) })
        if (st.getBoolean("showDock")) col.addView(LinearLayout(this).apply { background = glass(); minimumHeight = dp(80)
            list(st.getJSONArray("dock")).mapNotNull { id -> apps.find { it.id == id } }.forEach { addView(cell(it, false), LinearLayout.LayoutParams(0, -2, 1f)) } })
        root.addView(col)
    }

    private fun showDrawer() {
        val hidden = list(st.getJSONArray("hidden")); var shown = apps.filter { it.id !in hidden }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(0xE60C0F18.toInt()); setPadding(dp(16), dp(12), dp(16), 0); isClickable = true }
        val q = EditText(this).apply { hint = "Buscar apps"; isSingleLine = true; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
        val gv = GridView(this).apply { numColumns = st.getInt("cols") }
        val ad = object : BaseAdapter() {
            override fun getCount() = shown.size
            override fun getItem(i: Int) = shown[i]
            override fun getItemId(i: Int) = i.toLong()
            override fun getView(i: Int, v: View?, p: ViewGroup?) = cell(shown[i], true)
        }
        gv.adapter = ad
        q.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { shown = apps.filter { it.id !in hidden && it.name.contains(s ?: "", true) }; ad.notifyDataSetChanged() }
            override fun afterTextChanged(s: Editable?) {}
        })
        box.addView(q); box.addView(gv); root.addView(box)
        box.translationY = root.height.toFloat(); box.animate().translationY(0f).setDuration(180).start()
        drawer = box; grid = gv
    }

    private fun run(i: Int) {
        when (st.getJSONArray("g").getInt(i)) {
            1 -> showDrawer()
            2 -> global(4)
            3 -> global(8)
            4 -> settings()
            5 -> { page = 0; render() }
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
                else if (abs(dx) > dp(70) && abs(dx) > abs(dy)) { cancel(e); page += if (dx < 0) 1 else -1; render()
                    root.getChildAt(0).apply { translationX = if (dx < 0) root.width.toFloat() else -root.width.toFloat(); animate().translationX(0f).setDuration(180).start() }; return true }
                else if (abs(dy) > dp(60)) { cancel(e); run(if (dbl) (if (dy < 0) 3 else 4) else (if (dy < 0) 0 else 1)); return true }
            }
        }
        return if (multi) true else super.dispatchTouchEvent(e)
    }

    private fun menu(title: String, items: Array<String>, f: (Int) -> Unit) { AlertDialog.Builder(this).setTitle(title).setItems(items) { _, i -> f(i) }.show() }
    private fun toggle(key: String, id: String) { val l = list(st.getJSONArray(key)).toMutableList(); if (!l.remove(id)) l.add(id); st.put(key, JSONArray(l)); save(); render() }
    private fun appMenu(a: App) = menu(a.name, arrayOf("Poner o quitar en esta pantalla", "Poner o quitar en el dock", "Ocultar del cajón", "Información")) { i ->
        when (i) {
            0 -> { val l = list(pages().getJSONArray(page)).toMutableList(); if (!l.remove(a.id)) l.add(a.id); pages().put(page, JSONArray(l)); save(); render() }
            1 -> toggle("dock", a.id)
            2 -> toggle("hidden", a.id)
            3 -> la.startAppDetailsActivity(a.cn, Process.myUserHandle(), null, null)
        }
    }
    private fun editMenu() = menu("Editar inicio", arrayOf("Añadir pantalla", "Eliminar esta pantalla", "Añadir widget", "Quitar widgets", "Fondo de pantalla", "Ajustes")) { i ->
        val wid = st.getJSONArray("wid")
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

    private fun settings() {
        fun flip(k: String) { st.put(k, !st.getBoolean(k)) }
        fun done() { save(); load() }
        menu("Ajustes de Orbe", arrayOf("Columnas", "Tamaño de iconos", "Forma de iconos", "Mostrar u ocultar etiquetas", "Mostrar u ocultar dock", "Mostrar u ocultar búsqueda", "Mostrar u ocultar barra de estado", "Gestos", "Mostrar apps ocultas", "Copiar respaldo", "Restaurar del portapapeles", "Restablecer", "Elegir como launcher")) { i ->
            val clip = getSystemService(ClipboardManager::class.java)
            when (i) {
                0 -> menu("Columnas", arrayOf("3", "4", "5", "6", "7", "8")) { st.put("cols", it + 3); done() }
                1 -> menu("Tamaño", arrayOf("44", "56", "68", "80")) { st.put("size", 44 + it * 12); done() }
                2 -> menu("Forma", shapes) { st.put("shape", it); done() }
                3 -> { flip("labels"); done() }
                4 -> { flip("showDock"); done() }
                5 -> { flip("search"); done() }
                6 -> { flip("bar"); done() }
                7 -> menu("Gestos", gestures) { n -> menu(gestures[n], actions) { st.getJSONArray("g").put(n, it); save() } }
                8 -> { st.put("hidden", JSONArray()); done() }
                9 -> clip.setPrimaryClip(ClipData.newPlainText("orbe", st.toString()))
                10 -> try { val n = JSONObject(clip.primaryClip!!.getItemAt(0).text.toString()); n.getJSONArray("pages"); n.getJSONArray("g"); st = n; done() } catch (x: Exception) { Toast.makeText(this, "Respaldo no válido", Toast.LENGTH_SHORT).show() }
                11 -> { st = JSONObject(def); done() }
                12 -> startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            }
        }
    }
}
