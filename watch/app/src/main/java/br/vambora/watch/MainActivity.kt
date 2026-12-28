package br.vambora.watch

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.health.services.client.HealthServices
import androidx.health.services.client.MeasureCallback
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DeltaDataType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.ambient.AmbientLifecycleObserver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs

class MainActivity : ComponentActivity() {
    private enum class Screen { HOME, TODAY, TYPES, WORKOUT, NIGHT, WEIGHT, MEASURE, RESULT }

    private lateinit var ui: Ui
    private lateinit var root: FrameLayout
    private var screen = Screen.HOME
    /** Atualiza a tela aberta. Roda a cada segundo e quando chega um batimento. */
    private var refresh: () -> Unit = {}
    private var rotary: ((Float) -> Unit)? = null
    private var measuring: Job? = null
    private var today = JSONObject()
    private var ambient = false
    private val allowed = MutableStateFlow(false)
    private val br = Locale.forLanguageTag("pt-BR")

    private val front = buildList {
        add(Manifest.permission.ACTIVITY_RECOGNITION); add(Manifest.permission.POST_NOTIFICATIONS)
        if (Build.VERSION.SDK_INT >= 36) { add("android.permission.health.READ_HEART_RATE"); add("android.permission.health.READ_OXYGEN_SATURATION"); add("android.permission.health.READ_SKIN_TEMPERATURE")
            if (Samsung.available) add("com.samsung.android.hardware.sensormanager.permission.READ_ADDITIONAL_HEALTH_DATA") }
        else add(Manifest.permission.BODY_SENSORS)
    }
    private val back = if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND" else Manifest.permission.BODY_SENSORS_BACKGROUND
    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    // O Android só aceita pedir "o tempo todo" depois da permissão normal.
    private val askBack = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ready() }
    private val askFront = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { if (has(back)) ready() else askBack.launch(back) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ui = Ui(this); root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }; setContentView(root)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() = goBack() })
        lifecycle.addObserver(AmbientLifecycleObserver(this, object : AmbientLifecycleObserver.AmbientLifecycleCallback {
            override fun onEnterAmbient(ambientDetails: AmbientLifecycleObserver.AmbientDetails) {
                // Só treino e noite ficam na tela apagada. Nas outras, volta para o mostrador.
                if (SessionService.live.value.mode.isEmpty() && screen != Screen.MEASURE) moveTaskToBack(true) else { ambient = true; if (screen == Screen.WORKOUT) dimWorkout() else refresh() }
            }
            override fun onUpdateAmbient() = refresh()
            override fun onExitAmbient() { ambient = false; if (screen == Screen.WORKOUT) workout() else refresh() }
        }))
        home()
        if (front.all(::has) && has(back)) ready() else askFront.launch(front.toTypedArray())
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { SessionService.live.collect { l ->
                when {
                    l.mode == SessionService.WORKOUT && screen != Screen.WORKOUT -> workout()
                    l.mode == SessionService.NIGHT && screen != Screen.NIGHT -> night()
                    l.mode.isEmpty() && (screen == Screen.WORKOUT || screen == Screen.NIGHT) -> home()
                    else -> if (!ambient) refresh()
                }
            } }
            launch { combine(SessionService.live, allowed) { l, ok -> ok && l.mode.isEmpty() }.distinctUntilChanged().collectLatest { if (it) heart() } }
            launch { while (true) { try { today = withContext(Dispatchers.IO) { Db.get(this@MainActivity).day(LocalDate.now()) } } catch (e: CancellationException) { throw e } catch (_: Exception) { }; delay(5000) } }
            while (true) { if (!ambient) refresh(); delay(1000) }
        } }
    }

    private fun ready() {
        allowed.value = has(front.last()) || has(Manifest.permission.BODY_SENSORS)
        Sync.schedule(this)
        lifecycleScope.launch { try { PassiveService.register(this@MainActivity) } catch (e: Exception) { status("Coleta não iniciou: ${e.message}") } }
    }
    private fun status(t: String) = Prefs.of(this).edit().putString("status", t).apply()

    /** Batimento ao vivo com o app aberto. No treino e à noite quem lê é o SessionService. */
    private suspend fun heart() {
        val client = HealthServices.getClient(this).measureClient
        val cb = object : MeasureCallback {
            override fun onAvailabilityChanged(dataType: DeltaDataType<*, *>, availability: Availability) = Unit
            override fun onDataReceived(data: DataPointContainer) {
                data.getData(DataType.HEART_RATE_BPM).map { it.value.toInt() }.filter { it > 0 }.forEach { bpmAt = System.currentTimeMillis(); beats.addLast(it); if (beats.size > 60) beats.removeFirst() }
                if (!ambient) refresh()
            }
        }
        try { client.registerMeasureCallback(DataType.HEART_RATE_BPM, cb); awaitCancellation() } finally { client.unregisterMeasureCallbackAsync(DataType.HEART_RATE_BPM, cb) }
    }
    private fun bpm() = if (System.currentTimeMillis() - bpmAt < 15_000) beats.lastOrNull() ?: 0 else 0

    // Navegação

    private fun show(s: Screen, v: View) {
        screen = s; refresh = {}; rotary = null
        if (s != Screen.MEASURE) { measuring?.cancel(); window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        root.removeAllViews(); root.addView(v, FrameLayout.LayoutParams(-1, -1)); v.alpha = 0f; v.animate().alpha(1f).setDuration(if (ambient) 0 else 180).start(); v.requestFocus()
    }
    private fun goBack() { when (screen) { Screen.HOME, Screen.WORKOUT, Screen.NIGHT -> moveTaskToBack(true); Screen.MEASURE, Screen.WEIGHT -> today(); else -> home() } }

    private var x0 = 0f; private var y0 = 0f
    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y }
            MotionEvent.ACTION_UP -> {
                val dx = e.x - x0; val dy = e.y - y0; val min = 110 * ui.k
                val go: (() -> Unit)? = if (dx > min && dx > 2 * abs(dy)) ::goBack else if (screen == Screen.HOME && -dy > min && -dy > 2 * abs(dx)) ::today else null
                if (go != null) { val c = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }; super.dispatchTouchEvent(c); c.recycle(); go(); return true }
            }
        }
        return super.dispatchTouchEvent(e)
    }
    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        val r = rotary
        if (r != null && e.action == MotionEvent.ACTION_SCROLL && e.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER)) { r(-e.getAxisValue(MotionEvent.AXIS_SCROLL)); return true }
        return super.dispatchGenericMotionEvent(e)
    }

    // Telas

    private fun num(v: Double, d: Int = 1) = String.format(br, "%.${d}f", v)
    private fun int(k: String) = if (today.has(k)) String.format(br, "%,d", today.optDouble(k).toLong()) else "–"
    private fun hours(min: Long) = "${min / 60}h${(min % 60).toString().padStart(2, '0')}"
    private fun clock() = LocalTime.now().let { "${it.hour}:${it.minute.toString().padStart(2, '0')}" }

    private fun home() {
        val s = ui.Stage(); val ring = s.ring(C.coral, C.coralTrack)
        val time = s.line("", 38, 28, C.gray); val steps = s.put(ui.text("", 28, C.coralText, 600, -.4f), 100, 72, 280, 56); ui.tap(steps) { today() }
        val n = s.line("", 128, 152, Color.WHITE, 600, -7f, 144); val heart = s.put(ui.Heart(), 180, 279, 32, 32); val lab = s.put(ui.text("BPM", 27, C.gray, 500, 0f, Gravity.CENTER_VERTICAL or Gravity.LEFT), 222, 278, 120, 34)
        s.pill("Treinar", 340, 236, C.coralDark, C.coralText) { types() }
        show(Screen.HOME, s)
        refresh = {
            val b = bpm(); time.text = clock(); steps.text = "${int("steps").replace("–", "0")} passos"; ring.value = (today.optDouble("steps", 0.0) / 8000).toFloat()
            n.text = if (b > 0) "$b" else "--"; lab.text = if (b > 0) "BPM" else if (allowed.value) "Lendo…" else "Sem permissão"; heart.beat(b)
        }
        refresh()
    }

    private fun today() {
        val l = ui.RoundList("Hoje") { home() }
        val card = ui.Stage().apply { background = ui.round(C.card, 44) }; val left = Gravity.CENTER_VERTICAL or Gravity.LEFT
        card.put(ui.text("Batimento", 24, C.coralText, 500, 0f, left), 30, 18, 200, 30); val b = card.put(ui.text("", 50, Color.WHITE, 600, -2f, left), 30, 50, 220, 58); val spark = card.put(ui.Spark(), 236, 40, 126, 52)
        l.add(card, 390, 124)
        val cells = ArrayList<Pair<TextView, () -> CharSequence>>()
        fun cell(name: String, color: Int, v: () -> CharSequence) = ui.Stage().apply { background = ui.round(C.card, 40)
            put(ui.text(name, 24, color, 500, 0f, left), 26, 18, 170, 30); cells += put(ui.text("", 44, Color.WHITE, 600, -1.5f, left).apply { isSingleLine = true }, 26, 50, 176, 52) to v }
        fun two(a: View, z: View) = l.add(LinearLayout(this).apply { addView(a, LinearLayout.LayoutParams(ui.px(205), -1)); addView(z, LinearLayout.LayoutParams(ui.px(205), -1).apply { leftMargin = ui.px(10) }) }, 420, 118)
        two(cell("Passos", C.coralText) { int("steps") }, cell("Distância", C.coralText) { if (today.has("dist")) ui.unit(num(today.optDouble("dist") / 1000), " km", .54f) else "–" })
        two(cell("Sono", C.purple) { today.optJSONObject("sleep")?.let { hours(it.optLong("min")) } ?: "–" }, cell("Repouso", C.coralText) { today.optJSONObject("hr")?.takeIf { it.has("rest") }?.let { ui.unit("${it.optInt("rest")}", " BPM", .54f) } ?: "–" })
        two(cell("Calorias", C.amber) { int("kcal") }, cell("Andares", C.amber) { int("floors") })
        if (Samsung.available) {
            l.row("Medir o corpo", Icons.body, C.green) { weight() }
            l.row("Oxigênio", Icons.DROP, C.blue) { oxygen() }
            l.row("Modo noite", Icons.MOON, C.purple) { SessionService.start(this, SessionService.NIGHT, "Noite") }
        }
        l.row("Enviar agora", Icons.SYNC, C.gray) { status("Enviando…"); Sync.now(this) }
        val st = l.add(ui.text("", 25, C.gray, 500), 330, 64)
        show(Screen.TODAY, l)
        refresh = {
            val v = bpm(); b.text = if (v > 0) ui.unit("$v", " BPM", .48f) else "--"; spark.data = beats.toList(); cells.forEach { (t, f) -> t.text = f() }
            st.text = Prefs.of(this).getString("status", null) ?: "Coletando"
        }
        refresh()
    }

    private fun types() {
        val l = ui.RoundList("Treinar") { home() }
        SessionService.TYPES.forEach { (k, v) -> l.row(v.first, Icons.types.getValue(k), C.coral) { SessionService.start(this, SessionService.WORKOUT, v.first, k) } }
        show(Screen.TYPES, l)
    }

    private fun elapsed(l: Live): String { val s = (System.currentTimeMillis() - l.since) / 1000; val m = "%02d".format(s % 60); return if (s < 3600) "${s / 60}:$m" else "${s / 3600}:${"%02d".format(s / 60 % 60)}:$m" }
    private fun zone(hr: Int) = Calc.zone(hr, Config(this).maxHr)

    private fun workout() {
        val s = ui.Stage(); val time = s.line("", 44, 46, Color.WHITE, 500, -1f, 51); val n = s.line("", 104, 150, Color.WHITE, 600, -6f, 146); val heart = s.put(ui.Heart(), 386, 152, 44, 44)
        val zones = s.put(ui.Zones(), 96, 258, 288, 14); val name = s.line("", 281, 27, C.gray, 500, 0f, 30); val kcal = s.line("", 315, 27, C.gray, 500, 0f, 30)
        var sure = 0L; lateinit var end: TextView
        // Dois toques, pra não encerrar sem querer no meio da série.
        end = s.pill("Encerrar", 366, 236, C.redDark, C.red) { val now = System.currentTimeMillis(); if (now - sure < 3000) SessionService.stop(this) else { sure = now; end.text = "Confirmar?" } }
        show(Screen.WORKOUT, s)
        refresh = {
            val l = SessionService.live.value; val z = if (l.hr > 0) zone(l.hr) else -1
            time.text = elapsed(l); n.text = if (l.hr > 0) "${l.hr}" else "--"; heart.beat(l.hr); zones.zone = z
            name.text = if (z >= 0) ZONES[z] else if (l.msg.startsWith("Não") || l.msg.startsWith("Sensor")) l.msg else "Lendo batimento…"; name.setTextColor(if (z >= 0) C.zones[z] else C.gray); kcal.text = "${l.kcal} kcal"
            if (System.currentTimeMillis() - sure > 3000) end.text = "Encerrar"
        }
        refresh()
    }
    /** Braço abaixado: atualiza uma vez por minuto, com pouco pixel aceso. */
    private fun dimWorkout() {
        val s = ui.Stage(); val t = s.line("", 92, 34, C.gray, 400); val n = s.line("", 152, 150, C.dim, 300, -6f, 150); val z = s.line("", 318, 28, C.gray, 400)
        show(Screen.WORKOUT, s)
        refresh = { val l = SessionService.live.value; t.text = "${(System.currentTimeMillis() - l.since) / 60_000} min"; n.text = if (l.hr > 0) "${l.hr}" else "--"; z.text = if (l.hr > 0) "Zona ${zone(l.hr) + 1}" else "" }
        refresh()
    }

    private fun night() {
        val s = ui.Stage(); val top = s.line("", 72, 26, C.purpleSoft, 500, 0f, 32); val time = s.line("", 116, 136, C.purple, 300, -6f, 140)
        val (hr, skin) = s.pair("--", "BPM", "--", "Pele", 268, C.purple, C.purpleSoft, C.purpleLine)
        val end = s.pill("Acordei", 362, 216, C.purpleDark, C.purple) { SessionService.stop(this) }
        show(Screen.NIGHT, s)
        refresh = {
            val l = SessionService.live.value; top.text = if (l.msg.isEmpty() || l.msg == "Noite") "Modo noite, ${hours((System.currentTimeMillis() - l.since) / 60_000)}" else l.msg
            time.text = clock(); hr.text = if (l.hr > 0) "${l.hr}" else "--"; skin.text = if (l.skin > 0) "${num(l.skin.toDouble())}°" else "--"; end.visibility = if (ambient) View.INVISIBLE else View.VISIBLE
        }
        refresh()
    }

    private fun weight() {
        val p = Prefs.of(this); var w = p.getFloat("weight", 80f); val s = ui.Stage()
        s.line("Seu peso", 48, 28, C.green, 500); val n = s.line("", 100, 92, Color.WHITE, 600, -4f, 104)
        fun step(d: Float) { w = (Math.round((w + d) * 10) / 10f).coerceIn(35f, 200f); n.text = ui.unit(num(w.toDouble()), " kg", .38f) }
        step(0f); rotary = null
        hold(s.put(ui.text("−", 48, Color.WHITE, 500).apply { background = ui.round(C.card, 40); contentDescription = "Menos 100 gramas" }, 134, 212, 100, 76)) { step(-.1f) }
        hold(s.put(ui.text("+", 48, Color.WHITE, 500).apply { background = ui.round(C.card, 40); contentDescription = "Mais 100 gramas" }, 246, 212, 100, 76)) { step(.1f) }
        s.put(ui.text("Não use com marca-passo ou outro implante, nem na gravidez", 21, C.gray, 500), 74, 298, 332, 56)
        s.pill("Medir", 366, 216, C.greenDark, C.green) { p.edit().putFloat("weight", w).apply(); body(w) }
        show(Screen.WEIGHT, s); rotary = { d -> step(if (d > 0) .1f else -.1f) }
    }
    /** Um toque dá um passo; segurar repete cada vez mais rápido. */
    @SuppressLint("ClickableViewAccessibility")
    private fun hold(v: View, f: () -> Unit) {
        var j: Job? = null
        v.setOnClickListener { f() }
        v.setOnTouchListener { x, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { x.alpha = .6f; f(); j = lifecycleScope.launch { delay(400); var t = 110L; while (true) { f(); delay(t); t = (t * 9 / 10).coerceAtLeast(18) } } }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { x.alpha = 1f; j?.cancel() }
            }
            true
        }
    }

    private fun body(w: Float) {
        val s = ui.Stage(); val ring = s.ring(C.green, C.greenTrack); val left = Gravity.CENTER_VERTICAL or Gravity.LEFT
        for (y in listOf(166, 314)) { s.put(View(this).apply { background = ui.round(C.greenDark, 30) }, 378, y - 30, 60, 60); s.put(View(this).apply { background = ui.round(C.green, 14) }, 394, y - 14, 28, 28) }
        val n = s.put(ui.text(ui.unit("0", "%", .48f), 100, Color.WHITE, 600, -5f, left), 66, 138, 300, 108)
        s.put(ui.text("Um dedo em cada botão, sem tocar o outro braço", 27, C.gray, 500, 0f, Gravity.TOP or Gravity.LEFT), 70, 254, 290, 110)
        measure(s) {
            val r = Samsung.bia(this, w) { p -> runOnUiThread { ring.value = p / 100f; n.text = ui.unit("$p", "%", .48f) } }
            val db = Db.get(this); val now = System.currentTimeMillis(); val last = db.last("fatPct", now - 12 * 3_600_000L); r.forEach { (k, v) -> db.put(k, now, v) }
            val fat = r.getValue("fatPct"); val o = ui.Stage(); o.line("Gordura", 52, 27, C.green, 500, 0f, 32); o.line(ui.unit(num(fat), "%", .44f), 88, 118, Color.WHITE, 600, -6f, 122)
            val d = last?.let { Math.round((fat - it.second) * 10) / 10.0 }; val days = last?.let { ((now - it.first) / 86_400_000.0).let(Math::round).coerceAtLeast(1) }
            o.line(when { d == null -> "Primeira medida"; d == 0.0 -> "Igual à última"; else -> "${num(abs(d))} a ${if (d < 0) "menos" else "mais"} em $days ${if (days == 1L) "dia" else "dias"}" }, 218, 26, if (d != null && d > 0) C.amber else C.green, 500, 0f, 32)
            o.pair(num(r.getValue("muscleKg")), "kg músculo", num(r.getValue("water")), "L de água", 264); o.pill("Pronto", 362, 216, C.greenDark, C.green) { today() }; o
        }
    }
    private fun oxygen() {
        val s = ui.Stage(); s.ring(C.blue, C.blueTrack).spin(); s.line("Oxigênio", 150, 44, Color.WHITE, 600, -1f, 54); s.put(ui.text("Braço apoiado, na altura do coração, sem mexer", 27, C.gray, 500), 80, 218, 320, 110)
        measure(s) {
            val v = Samsung.spo2(this); Db.get(this).put("spo2", System.currentTimeMillis(), v.toDouble())
            ui.Stage().apply { line("Oxigênio", 82, 27, C.blue, 500, 0f, 32); line(ui.unit("$v", "%", .44f), 130, 140, Color.WHITE, 600, -6f, 146); pill("Pronto", 340, 216, C.blueDark, C.blue) { today() } }
        }
    }
    private fun measure(s: View, f: suspend () -> View) {
        show(Screen.MEASURE, s); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        measuring = lifecycleScope.launch {
            val r = try { f().also { Sync.now(this@MainActivity) } } catch (e: TimeoutCancellationException) { fail("Não deu tempo. Ajuste o relógio e tente de novo.") } catch (e: CancellationException) { throw e } catch (e: Exception) { fail(e.message ?: "Não consegui medir") }
            show(Screen.RESULT, r)
        }
    }
    private fun fail(m: String) = ui.Stage().apply { put(ui.text(m, 32, Color.WHITE, 500, -.4f), 70, 110, 340, 200); pill("Voltar", 340, 216, C.card, Color.WHITE) { today() } }

    companion object {
        private val ZONES = listOf("Zona 1, leve", "Zona 2, moderado", "Zona 3, ritmo", "Zona 4, forte", "Zona 5, máximo")
        private val beats = ArrayDeque<Int>()
        private var bpmAt = 0L
    }
}
