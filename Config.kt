package mx.orbe.launcher
import android.app.*
import android.content.*
import android.content.pm.LauncherApps
import android.graphics.Color
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.*
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

class Config : Activity() {
    companion object {
        val gestures = arrayOf("Deslizar arriba", "Deslizar abajo", "Doble toque", "Doble toque y arriba", "Doble toque y abajo", "Pellizcar", "Pellizco inverso", "Dos dedos arriba", "Dos dedos abajo", "Girar a la derecha", "Girar a la izquierda", "Botón de inicio")
        val actions = arrayOf("Ninguno", "Cajón de aplicaciones", "Expandir notificaciones", "Bloquear pantalla", "Ajustes de Orbe", "Página principal", "Ajustes rápidos", "Aplicaciones recientes", "Alternar dock", "Abrir aplicación…", "Buscar")
    }
    private val prefs by lazy { getSharedPreferences("orbe", 0) }
    private lateinit var st: JSONObject
    private lateinit var body: LinearLayout
    private var page = ""
    private var tab = 0
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun save() { prefs.edit().putString("s", st.toString()).apply() }
    override fun onCreate(b: Bundle?) { super.onCreate(b); st = JSONObject(prefs.getString("s", "{}")!!); render() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { if (page != "") { page = ""; render() } else finish() }

    private fun text(t: String, size: Float, color: Int = Color.WHITE) = TextView(this).apply { text = t; textSize = size; setTextColor(color) }
    private fun row(title: String, sub: String, end: View? = null, click: () -> Unit = {}) {
        val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(20), dp(14), dp(20), dp(14)); tag = "$title $sub".lowercase(); setOnClickListener { click() } }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(text(title, 16f)); if (sub != "") col.addView(text(sub, 13f, 0xFF9AA3BB.toInt()))
        r.addView(col, LinearLayout.LayoutParams(0, -2, 1f)); if (end != null) r.addView(end)
        r.background = card(dp(18).toFloat(), 0xCC26304F.toInt(), 0xCC121829.toInt()); r.elevation = dp(6).toFloat()
        body.addView(r, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(12), dp(5), dp(12), dp(5)) })
    }
    private fun head(t: String) { body.addView(text(t, 13f, 0xFF8FA6F0.toInt()).apply { setPadding(dp(20), dp(18), dp(20), dp(4)) }) }
    private fun sw(title: String, sub: String, key: String, def: Boolean) {
        val s = Switch(this).apply { isChecked = st.optBoolean(key, def); setOnCheckedChangeListener { _, v -> st.put(key, v); save() } }
        row(title, sub, s) { s.toggle() }
    }
    private fun slider(title: String, key: String, lo: Int, hi: Int, def: Int) {
        val label = text("$title: ${st.optInt(key, def)}", 16f).apply { setPadding(dp(20), dp(12), dp(20), 0) }
        val bar = SeekBar(this).apply { min = lo; max = hi; progress = st.optInt(key, def); setPadding(dp(32), dp(12), dp(32), dp(12)) }
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, v: Int, user: Boolean) { label.text = "$title: $v"; if (user) { st.put(key, v); save() } }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        body.addView(label); body.addView(bar)
    }
    private fun pick(title: String, items: Array<String>, f: (Int) -> Unit) { AlertDialog.Builder(this).setTitle(title).setItems(items) { _, i -> f(i) }.show().glass() }
    private fun shape() { val n = arrayOf("Círculo", "Squircle", "Cuadrado", "Gota", "Hoja"); row("Forma de los iconos", n[st.optInt("shape", 1)]) { pick("Forma", n) { st.put("shape", it); save(); render() } } }

    private fun render() {
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = aurora(); fitsSystemWindows = true }
        val title = if (page == "") "Orbe Launcher" else "←  $page"
        root.addView(text(title, 22f).apply { setPadding(dp(20), dp(18), dp(20), dp(12)); setOnClickListener { if (page != "") onBackPressed() } })
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        if (page == "" && tab == 0) {
            val q = EditText(this).apply { hint = "Buscar"; isSingleLine = true; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY) }
            q.addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) { for (i in 0 until body.childCount) { val v = body.getChildAt(i); v.visibility = if ((v.tag as String).contains(s.toString().lowercase())) View.VISIBLE else View.GONE } }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            root.addView(q)
        }
        root.addView(ScrollView(this).apply { addView(body) }, LinearLayout.LayoutParams(-1, 0, 1f))
        if (page == "") {
            if (tab == 0) main() else { shape(); slider("Tamaño de los iconos", "size", 40, 90, 56); slider("Opacidad del cajón", "dalpha", 0, 100, 90); sw("Etiquetas", "", "labels", true) }
            val nav = LinearLayout(this)
            listOf("Ajustes", "Estilo").forEachIndexed { i, n -> nav.addView(text(n, 15f, if (i == tab) 0xFF8FA6F0.toInt() else Color.GRAY).apply { gravity = Gravity.CENTER; setPadding(0, dp(18), 0, dp(18)); setOnClickListener { tab = i; render() } }, LinearLayout.LayoutParams(0, -2, 1f)) }
            root.addView(nav)
        } else sub()
        setContentView(root)
    }
    private fun ch(title: String, key: String, n: Array<String>, def: Int = 0) { row(title, n[st.optInt(key, def)]) { pick(title, n) { st.put(key, it); save(); render() } } }
    override fun onKeyDown(k: Int, e: KeyEvent): Boolean { if (k == KeyEvent.KEYCODE_VOLUME_DOWN) { e.startTracking(); return true }; return super.onKeyDown(k, e) }
    override fun onKeyLongPress(k: Int, e: KeyEvent): Boolean { if (k == KeyEvent.KEYCODE_VOLUME_DOWN) { page = "Labs"; render(); return true }; return false }
    private fun main() {
        listOf("Pantalla de inicio" to "Cuadrícula, iconos, dock y páginas", "Cajón de aplicaciones" to "Diseño, búsqueda y apps ocultas", "Apariencia" to "Iconos, barra de notificaciones y animaciones", "Gestos y entradas" to "Los 11 gestos del escritorio", "Tarjetas y feed" to "Panel a la izquierda", "Carpetas" to "Ventana, columnas, forma y color", "Buscar e integraciones" to "Contactos, accesos y web", "Copia de seguridad y restaurar" to "Archivo, portapapeles y restablecer")
            .forEach { (t, s) -> row(t, s) { page = t; render() } }
        row("Elegir como launcher", "Ajustes de Android") { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        row("Labs", "Mantén presionado bajar volumen")
    }
    private fun sub() {
        when (page) {
            "Pantalla de inicio" -> {
                head("Diseño"); row("Cuadrícula del escritorio", "${st.getInt("cols")} × ${st.optInt("rows", 6)}" + if (st.optBoolean("sub")) " · subcuadrícula" else "") { gridDialog(st) { save(); render() } }
                slider("Radio de esquina del widget", "wradius", 0, 32, 16)
                val fx = arrayOf("Deslizar", "Cubo", "Zoom"); row("Efecto de desplazamiento", fx[st.optInt("fx")]) { pick("Efecto", fx) { st.put("fx", it); save(); render() } }
                slider("Tamaño de los iconos", "size", 40, 90, 56); slider("Margen", "margin", 0, 60, 16); sw("Etiquetas", "", "labels", true); sw("Mostrar dock", "", "showDock", true); ch("Fondo del dock", "dstyle", arrayOf("Cristal", "Ninguno", "Sólido")); sw("Búsqueda sobre el dock", "", "dsb", false); slider("Iconos por página del dock", "dockn", 3, 8, 5)
                head("Buscar"); sw("Barra de búsqueda", "En el escritorio", "search", false); slider("Redondez de la barra", "sradius", 0, 28, 28); slider("Opacidad de la barra", "salpha", 0, 100, 60)
                row("Texto de la barra", st.optString("stext", "Buscar")) { val e = EditText(this); AlertDialog.Builder(this).setView(e).setPositiveButton("Guardar") { _, _ -> st.put("stext", e.text.toString()); save(); render() }.show() }
                head("Desplazamiento"); sw("Desplazamiento infinito", "De la última página a la primera", "loop", false); sw("Indicador de páginas", "", "dots", true)
                head("Avanzado"); sw("Bloquear escritorio", "Impide cambios", "lock", false); sw("Superposición de widgets", "Permite encimarlos", "overlap", false)
            }
            "Cajón de aplicaciones" -> {
                slider("Columnas del cajón", "dcols", 3, 10, st.optInt("cols", 5)); slider("Opacidad del fondo", "dalpha", 0, 100, 90)
                sw("Barra de búsqueda en el cajón", "", "dsearch", false); sw("Mostrar teclado al abrir", "Requiere la barra de búsqueda", "kb", false)
                ch("Vista", "dview", arrayOf("Cuadrícula", "Lista", "Horizontal")); sw("Barra de desplazamiento rápido", "", "fast", false); sw("Más usadas primero", "", "freq", false)
                slider("Espaciado vertical", "dpad", 4, 48, 24)
                row("Ocultar aplicaciones", "Elige cuáles no aparecen") { hide() }
            }
            "Apariencia" -> {
                row("Paquete de iconos", st.optString("packName", "Del sistema")) { val l = iconPacks()
                    pick("Paquete de iconos", (listOf("Del sistema") + l.map { it.second }).toTypedArray()) { i ->
                        st.put("pack", if (i == 0) "" else l[i - 1].first).put("packName", if (i == 0) "Del sistema" else l[i - 1].second); save(); render() } }
                shape(); val tn = arrayOf("Azul noche", "Esmeralda", "Ciruela", "Negro puro", "Colores del fondo", "Según la hora")
                row("Tema de menús", tn[st.optInt("theme", 0)]) { pick("Tema", tn) { st.put("theme", it); skin = if (it > 3) 0 else it; save(); render() } }
                sw("Insignias de notificación", "Contador sobre los iconos", "badges", true)
                sw("Insignias con foto", "Muestra la imagen de la notificación", "bphoto", false)
                row("Permitir insignias", "Acceso a notificaciones de Android") { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) }
                sw("Rotación de pantalla", "", "rotate", true); sw("Animaciones", "", "anim", true)
                head("Barra de notificaciones"); sw("Mostrar barra", "", "bar", true); sw("Iconos oscuros", "Para fondos claros", "dark", false)
                row("Fondo de pantalla", "Elegir fondo") { startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo")) }
            }
            "Gestos y entradas" -> {
                val g = st.getJSONArray("g")
                gestures.forEachIndexed { n, t -> val ga = st.optJSONObject("ga") ?: JSONObject().also { st.put("ga", it) }
                    row(t, if (g.optInt(n) == 9) "Abrir " + runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(ga.optString("$n").substringBefore('/'), 0)) }.getOrDefault("app") else actions[g.optInt(n)]) { pick(t, actions) { c ->
                        g.put(n, c); save(); render()
                        if (c == 9) { val l = getSystemService(LauncherApps::class.java).getActivityList(null, Process.myUserHandle()).sortedBy { it.label.toString().lowercase() }
                            pick("Aplicación", l.map { it.label.toString() }.toTypedArray()) { ga.put("$n", l[it].componentName.flattenToString()); save(); render() } } } } }
            }
            "Tarjetas y feed" -> {
                sw("Página del feed", "Desliza a la derecha en la primera pantalla", "feed", true)
                val n = arrayOf("Nunca", "Siempre", "Solo mañana", "Solo tarde", "Solo noche")
                listOf("date" to "Fecha y hora", "battery" to "Batería", "alarm" to "Próxima alarma", "agenda" to "Agenda", "note" to "Nota").forEach { (k, t) -> ch(t, "c_$k", n, 1) }
                row("Permitir calendario", "Para la tarjeta de agenda") { requestPermissions(arrayOf(android.Manifest.permission.READ_CALENDAR), 3) }
            }
            "Carpetas" -> {
                ch("Ventana", "fmode", arrayOf("Flotante", "Pantalla completa")); slider("Columnas", "fcols", 3, 6, 4)
                ch("Forma de la vista previa", "fshape", arrayOf("Redondeada", "Círculo", "Cuadrada")); ch("Fondo", "fcolor", arrayOf("Azul", "Claro", "Negro", "Transparente"))
            }
            "Buscar e integraciones" -> {
                row("Cómo buscar", "Asigna el gesto Buscar o activa la barra de búsqueda")
                sw("Buscar contactos", "", "contacts", true)
                row("Permitir contactos", "Permiso de Android") { requestPermissions(arrayOf(android.Manifest.permission.READ_CONTACTS), 3) }
                row("Accesos de apps", "Aparecen si Orbe es tu launcher predeterminado")
            }
            "Labs" -> {
                sw("Superposición", "Widgets e iconos unos sobre otros", "overlap", false)
                slider("Duración de animaciones %", "speed", 30, 200, 100)
                row("Depuración", "Versión 0.9 · Android ${android.os.Build.VERSION.SDK_INT}")
            }
            else -> {
                row("Exportar a un archivo", "Guarda ajustes y posiciones") { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "orbe.json"), 1) }
                row("Respaldo automático", if (prefs.getString("auto", null) == null) "Elige un archivo (puede ser en Drive)" else "Activado · toca para cambiarlo") { startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE, "orbe-auto.json"), 4) }
                row("Desactivar respaldo automático", "") { prefs.edit().remove("auto").apply(); render() }
                row("Restaurar desde archivo", "Los widgets se vuelven a añadir a mano") { startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 2) }
                row("Restaurar del portapapeles", "Respaldo de la versión 0.1") { restore(getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text.toString()) }
                row("Restablecer valores", "Empezar de cero") { AlertDialog.Builder(this).setMessage("¿Borrar tu diseño y ajustes?").setPositiveButton("Borrar") { _, _ -> prefs.edit().remove("s").apply(); finish() }.setNegativeButton("Cancelar", null).show() }
            }
        }
    }
    private fun hide() {
        val l = getSystemService(LauncherApps::class.java).getActivityList(null, Process.myUserHandle()).sortedBy { it.label.toString().lowercase() }
        val h = st.getJSONArray("hidden"); val set = (0 until h.length()).map { h.getString(it) }.toMutableSet()
        val ids = l.map { it.componentName.flattenToString() }
        AlertDialog.Builder(this).setTitle("Ocultar").setMultiChoiceItems(l.map { it.label.toString() }.toTypedArray<CharSequence>(), BooleanArray(l.size) { ids[it] in set }) { _, i, on -> if (on) set.add(ids[i]) else set.remove(ids[i]); st.put("hidden", JSONArray(set.toList())); save() }.setPositiveButton("Listo", null).show()
    }
    private fun restore(s: String) {
        try {
            val n = JSONObject(s); n.getJSONArray("pages"); n.getJSONArray("g"); n.getJSONArray("dock"); n.getJSONArray("hidden")
            n.put("wid", JSONArray(List(n.getJSONArray("pages").length()) { JSONArray() })); n.remove("dockw"); st = n; save(); Toast.makeText(this, "Restaurado", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) { Toast.makeText(this, "Respaldo no válido", Toast.LENGTH_SHORT).show() }
    }
    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        val u = d?.data ?: return
        if (r != RESULT_OK) return
        if (q == 4) {
            runCatching { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                contentResolver.openOutputStream(u, "wt")?.use { it.write(st.toString().toByteArray()) }; prefs.edit().putString("auto", u.toString()).apply() }
                .onFailure { Toast.makeText(this, "Ese lugar no permite respaldo automático", Toast.LENGTH_LONG).show() }
            render()
        } else if (q == 1) contentResolver.openOutputStream(u)?.use { it.write(st.toString().toByteArray()) }
        else contentResolver.openInputStream(u)?.use { restore(it.readBytes().decodeToString()) }
    }
}
