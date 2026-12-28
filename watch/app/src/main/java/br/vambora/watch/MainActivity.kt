package br.vambora.watch

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private lateinit var box: LinearLayout
    private lateinit var scroll: ScrollView
    private var info: TextView? = null
    private var screen = "home"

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

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val side = (resources.displayMetrics.widthPixels * .12).toInt()
        box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(side, side * 3 / 2, side, side * 2) }
        scroll = ScrollView(this).apply { setBackgroundColor(Color.BLACK); isFocusableInTouchMode = true; addView(box) }
        setContentView(scroll); scroll.requestFocus()
        home()
        if (front.all(::has) && has(back)) ready() else askFront.launch(front.toTypedArray())
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) {
            launch { SessionService.live.collect { l -> if (l.mode.isNotEmpty() && screen != "live") session() else if (l.mode.isEmpty() && screen == "live") home() } }
            while (true) { tick(); delay(1000) }
        } }
    }
    private fun ready() {
        Sync.schedule(this)
        lifecycleScope.launch { try { PassiveService.register(this@MainActivity) } catch (e: Exception) { Prefs.of(this@MainActivity).edit().putString("status", "Coleta não iniciou: ${e.message}").apply() } }
    }

    private fun clear(s: String) { screen = s; box.removeAllViews(); info = null; scroll.scrollTo(0, 0) }
    private fun text(t: String, size: Float = 15f) = TextView(this).apply { text = t; textSize = size; setTextColor(Color.WHITE); gravity = Gravity.CENTER; setPadding(0, 0, 0, 12) }.also { box.addView(it) }
    private fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; isAllCaps = false; textSize = 15f; setOnClickListener { f() } }.also { box.addView(it, LinearLayout.LayoutParams(-1, -2)) }

    private fun home() {
        clear("home"); info = text("")
        btn("Treino") { types() }
        if (Samsung.available) { btn("Modo noite") { SessionService.start(this, SessionService.NIGHT, "Noite") }; btn("Composição corporal") { weight() }; btn("Oxigênio (SpO2)") { spo2() } }
        btn("Enviar agora") { Prefs.of(this).edit().putString("status", "Enviando…").apply(); Sync.now(this) }
    }
    private fun types() { clear("types"); text("Qual treino?"); SessionService.TYPES.forEach { (k, v) -> btn(v.first) { SessionService.start(this, SessionService.WORKOUT, v.first, k) } }; btn("Voltar") { home() } }
    private fun session() { clear("live"); info = text("", 20f); btn("Encerrar") { SessionService.stop(this) } }

    private fun tick() {
        val l = SessionService.live.value; val v = info ?: return
        if (screen == "live") { val s = (System.currentTimeMillis() - l.since) / 1000; v.text = "${l.msg}\n%d:%02d:%02d\n".format(s / 3600, s / 60 % 60, s % 60) + (if (l.hr > 0) "${l.hr} bpm" else "Lendo…") + if (l.kcal > 0) "\n${l.kcal} kcal" else "" }
        else if (screen == "home") { val d = Db.get(this).readableDatabase.rawQuery("SELECT v FROM d WHERE date=? AND k='steps'", arrayOf(LocalDate.now().toString())).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            v.text = "$d passos\n" + (Prefs.of(this).getString("status", null) ?: "Coletando") }
    }

    private fun weight() {
        val p = Prefs.of(this); var w = p.getFloat("weight", 80f)
        clear("weight"); text("Seu peso hoje"); val t = text("%.1f kg".format(w), 26f)
        fun step(x: Float) { w = (w + x).coerceIn(35f, 200f); t.text = "%.1f kg".format(w) }
        btn("+ 1") { step(1f) }; btn("+ 0,1") { step(.1f) }; btn("− 0,1") { step(-.1f) }; btn("− 1") { step(-1f) }
        btn("Medir") { p.edit().putFloat("weight", w).apply(); bia(w) }; btn("Voltar") { home() }
        text("Não use com marca-passo ou outro implante eletrônico, nem na gravidez.", 13f)
    }
    private fun bia(w: Float) = measure("Encoste o dedo médio e o anelar nos dois botões, sem tocar o outro braço") { say ->
        val r = Samsung.bia(this, w) { say("Medindo: $it%") }; val db = Db.get(this); val now = System.currentTimeMillis(); r.forEach { (k, v) -> db.put(k, now, v) }
        "Gordura: %.1f%%\nMúsculo: %.1f kg".format(r["fatPct"], r["muscleKg"])
    }
    private fun spo2() = measure("Braço apoiado na mesa, na altura do coração, sem mexer por 30 s") { val v = Samsung.spo2(this); Db.get(this).put("spo2", System.currentTimeMillis(), v.toDouble()); "SpO2: $v%" }

    private fun measure(how: String, f: suspend ((String) -> Unit) -> String) {
        clear("measure"); val t = text(how); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lifecycleScope.launch {
            t.text = try { f { m -> runOnUiThread { t.text = "$how\n\n$m" } }.also { Sync.now(this@MainActivity) } } catch (e: Exception) { if (e is kotlinx.coroutines.TimeoutCancellationException) "Não deu tempo. Ajuste o relógio e tente de novo." else e.message ?: "Não consegui medir" }
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); btn("Voltar") { home() }
        }
    }
}
