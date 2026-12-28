package br.vambora.watch

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.PathParser
import kotlin.math.abs
import kotlin.math.sqrt

object C {
    val coral = Color.parseColor("#FF6A55"); val coralText = Color.parseColor("#FF8A78"); val coralDark = Color.parseColor("#3A1B16"); val coralTrack = Color.parseColor("#2A1613")
    val green = Color.parseColor("#5BD68D"); val greenDark = Color.parseColor("#16301F"); val greenTrack = Color.parseColor("#12291C")
    val blue = Color.parseColor("#6FBBFF"); val blueDark = Color.parseColor("#14293B"); val blueTrack = Color.parseColor("#13212E")
    val purple = Color.parseColor("#ABA2FF"); val purpleSoft = Color.parseColor("#8F87D8"); val purpleDark = Color.parseColor("#1C1838"); val purpleLine = Color.parseColor("#2B2650")
    val amber = Color.parseColor("#FFB45C"); val red = Color.parseColor("#FF7B72"); val redDark = Color.parseColor("#3B1616")
    val gray = Color.parseColor("#A1A1A8"); val card = Color.parseColor("#1C1C1F"); val line = Color.parseColor("#38383D"); val dim = Color.parseColor("#C9C9D0")
    val zones = listOf("#6FBBFF", "#5BD68D", "#FFD35C", "#FF9A52", "#FF6A55").map(Color::parseColor)
    val zonesOff = listOf("#1E3345", "#1B3A28", "#453A1A", "#452C18", "#451F1A").map(Color::parseColor)
}

/** Ícones em uma grade de 24 x 24. */
object Icons {
    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"
    const val HEART = "M12 20C5 15.5 3 12 3 8.7A4.7 4.7 0 0 1 12 7A4.7 4.7 0 0 1 21 8.7C21 12 19 15.5 12 20Z"
    val body = circle(12f, 6f, 3f) + "M6 21v-5a6 6 0 0 1 12 0v5"
    const val DROP = "M12 3C12 3 18.5 9.8 18.5 14.3A6.5 6.5 0 0 1 5.5 14.3C5.5 9.8 12 3 12 3Z"
    const val MOON = "M20 14.5A8.5 8.5 0 1 1 9.5 4A7 7 0 0 0 20 14.5Z"
    const val SYNC = "M12 19V6M6 12L12 6L18 12"
    val types = mapOf("strength" to "M3 9.5v5M6.5 7v10M17.5 7v10M21 9.5v5M6.5 12h11", "treadmill" to "M3 19h18M5 15l5-5l3 3l6-7M15 6h4v4", "hiit" to "M13 3L5 14h6l-1 7l8-11h-6l1-7Z",
        "bike" to circle(6f, 16f, 3.8f) + circle(18f, 16f, 3.8f) + "M6 16l4-7h5l3 7M10 9l3 7M14 6h2l-1 3",
        "walk" to "M12 21C12 21 18.5 15.3 18.5 10A6.5 6.5 0 0 0 5.5 10C5.5 15.3 12 21 12 21Z" + circle(12f, 10f, 2.2f))
}

/** Tudo é medido numa tela de 480 x 480 e escalado para a do relógio. */
class Ui(val c: Context) {
    val k = minOf(c.resources.displayMetrics.widthPixels, c.resources.displayMetrics.heightPixels) / 480f
    fun px(v: Int) = Math.round(v * k)
    private val fonts = mapOf(300 to c.resources.getFont(R.font.inter_light), 400 to c.resources.getFont(R.font.inter_regular), 500 to c.resources.getFont(R.font.inter_medium), 600 to c.resources.getFont(R.font.inter_semibold))

    fun text(t: CharSequence, size: Int, color: Int = Color.WHITE, weight: Int = 500, spacing: Float = 0f, align: Int = Gravity.CENTER) = TextView(c).apply {
        text = t; setTextColor(color); setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k); typeface = fonts[weight]; letterSpacing = spacing / size
        includeFontPadding = false; fontFeatureSettings = "tnum"; gravity = align; setPadding(0, 0, 0, 0)
    }
    /** Número com a unidade menor e cinza. */
    fun unit(v: String, u: String, ratio: Float, color: Int = C.gray): CharSequence = SpannableStringBuilder(v).apply {
        if (u.isNotEmpty()) { val i = length; append(u); setSpan(RelativeSizeSpan(ratio), i, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE); setSpan(ForegroundColorSpan(color), i, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE) }
    }
    fun round(color: Int, r: Int) = GradientDrawable().apply { setColor(color); cornerRadius = r * k }
    fun tap(v: View, f: () -> Unit) { v.isClickable = true; v.isFocusable = false; v.setOnClickListener { it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK); f() }; press(v) }

    @SuppressLint("ClickableViewAccessibility")
    private fun press(v: View) = v.setOnTouchListener { x, e ->
        when (e.actionMasked) { MotionEvent.ACTION_DOWN -> x.animate().alpha(.6f).setDuration(80).start(); MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> x.animate().alpha(1f).setDuration(160).start() }
        false
    }

    fun icon(path: String, color: Int, fill: Boolean = false, stroke: Float = 2.2f) = object : View(c) {
        private val p: Path = PathParser.createPathFromPathData(path)
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = if (fill) Paint.Style.FILL else Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) { val s = width / 24f; canvas.scale(s, s); canvas.drawPath(p, paint) }
    }

    /** Tela fixa: posições iguais às do desenho. */
    inner class Stage : FrameLayout(c) {
        fun <V : View> put(v: V, x: Int, y: Int, w: Int, h: Int): V {
            // Se a caixa for menor que a linha, o TextView corta embaixo em vez de centralizar: cresce a caixa mantendo o centro.
            val more = if (v is TextView) maxOf(0, Math.round(v.textSize * 1.3f) - px(h)) else 0
            addView(v, LayoutParams(px(w), px(h) + more).apply { leftMargin = px(x); topMargin = px(y) - more / 2; gravity = Gravity.TOP or Gravity.LEFT }); return v
        }
        fun line(t: CharSequence, y: Int, size: Int, color: Int = Color.WHITE, weight: Int = 500, spacing: Float = 0f, h: Int = Math.round(size * 1.1f)) = put(text(t, size, color, weight, spacing).apply { isSingleLine = true }, 0, y, 480, h)
        fun pill(t: String, y: Int, w: Int, bg: Int, fg: Int, f: () -> Unit) = put(text(t, 31, fg, 600, -.4f).apply { background = round(bg, 40) }, 240 - w / 2, y, w, 80).also { tap(it, f) }
        fun ring(color: Int, track: Int) = put(Ring(color, track), 0, 0, 480, 480)
        fun pair(a: CharSequence, la: String, b: CharSequence, lb: String, y: Int, color: Int = Color.WHITE, sub: Int = C.gray, sep: Int = C.line): Pair<TextView, TextView> {
            val x = put(text(a, 44, color, 600, -1f), 70, y, 170, 46); put(text(la, 25, sub, 500), 70, y + 50, 170, 30)
            val z = put(text(b, 44, color, 600, -1f), 240, y, 170, 46); put(text(lb, 25, sub, 500), 240, y + 50, 170, 30)
            put(View(c).apply { setBackgroundColor(sep) }, 239, y + 8, 2, 64)
            return x to z
        }
    }

    inner class Ring(color: Int, track: Int) : View(c) {
        private val a = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = track; style = Paint.Style.STROKE; strokeWidth = 10 * k }
        private val b = Paint(a).apply { this.color = color; strokeCap = Paint.Cap.ROUND }
        private var spin: ValueAnimator? = null
        private var turn = 0f
        var value = 0f
            set(v) { if (v != field) { field = v; invalidate() } }
        /** Para medições sem percentual conhecido. */
        fun spin() { value = .22f; spin = ValueAnimator.ofFloat(0f, 360f).apply { duration = 1800; repeatCount = ValueAnimator.INFINITE; interpolator = null; addUpdateListener { turn = it.animatedValue as Float; invalidate() }; start() } }
        override fun onDetachedFromWindow() { spin?.cancel(); super.onDetachedFromWindow() }
        override fun onDraw(canvas: Canvas) {
            val m = width / 2f; val r = 228 * k
            canvas.drawCircle(m, m, r, a)
            if (value > 0) canvas.drawArc(m - r, m - r, m + r, m + r, turn - 90, 360 * value.coerceAtMost(1f), false, b)
        }
    }

    inner class Zones : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var zone = -1
            set(v) { if (v != field) { field = v; invalidate() } }
        override fun onDraw(canvas: Canvas) {
            val g = 6 * k; val w = (width - 4 * g) / 5
            for (i in 0..4) { p.color = if (i == zone) C.zones[i] else C.zonesOff[i]; canvas.drawRoundRect(i * (w + g), 0f, i * (w + g) + w, height.toFloat(), height / 2f, height / 2f, p) }
        }
    }

    inner class Spark : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.coral; style = Paint.Style.STROKE; strokeWidth = 4 * k; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        private val path = Path()
        var data: List<Int> = emptyList()
            set(v) { field = v; invalidate() }
        override fun onDraw(canvas: Canvas) {
            if (data.size < 2) return
            val o = 4 * k; val lo = data.min(); val span = maxOf(8, data.max() - lo); path.reset()
            data.forEachIndexed { i, v -> val x = o + i * (width - 2 * o) / (data.size - 1); val y = height - o - (v - lo) * (height - 2 * o) / span; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            canvas.drawPath(path, p)
        }
    }

    /** Pulsa no ritmo do batimento atual. */
    inner class Heart : FrameLayout(c) {
        private val v = icon(Icons.HEART, C.coral, fill = true); private var a: ObjectAnimator? = null; private var bpm = 0
        init { addView(v, LayoutParams(-1, -1)) }
        fun beat(b: Int) {
            if (b == bpm || abs(b - bpm) < 3 && a != null && b > 0) return
            bpm = b; a?.cancel(); a = null; v.scaleX = 1f; v.scaleY = 1f
            if (b > 0) a = ObjectAnimator.ofPropertyValuesHolder(v, android.animation.PropertyValuesHolder.ofFloat("scaleX", 1f, 1.16f), android.animation.PropertyValuesHolder.ofFloat("scaleY", 1f, 1.16f)).apply { duration = 30_000L / b; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; start() }
        }
        override fun onDetachedFromWindow() { a?.cancel(); a = null; bpm = 0; super.onDetachedFromWindow() }
    }

    /** Lista que encolhe os itens perto da borda para caberem na curva da tela. */
    inner class RoundList(title: String, back: () -> Unit) : ScrollView(c) {
        val box = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, px(30), 0, px(150)); clipChildren = false; clipToPadding = false }
        init {
            isVerticalScrollBarEnabled = false; isFocusableInTouchMode = true; overScrollMode = OVER_SCROLL_NEVER; clipChildren = false
            addView(box); add(text(title, 32, Color.WHITE, 600, -.5f), 280, 56, 0).also { tap(it, back) }
            setOnScrollChangeListener { _, _, _, _, _ -> bend() }; box.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> bend() }
        }
        fun <V : View> add(v: V, w: Int, h: Int, top: Int = 10): V { box.addView(v, LinearLayout.LayoutParams(px(w), px(h)).apply { topMargin = px(top) }); return v }
        fun row(t: String, path: String, color: Int, f: () -> Unit) {
            val r = Stage().apply { background = round(C.card, 50); contentDescription = t }
            r.put(View(c).apply { background = round(color, 32) }, 20, 18, 64, 64); r.put(icon(path, Color.BLACK), 34, 32, 36, 36)
            r.put(text(t, 32, Color.WHITE, 500, -.5f, Gravity.CENTER_VERTICAL or Gravity.LEFT).apply { isSingleLine = true }, 102, 0, 290, 100)
            add(r, 404, 100); tap(r, f)
        }
        private fun bend() {
            val r = 236 * k; val mid = scrollY + height / 2f; if (height == 0) return
            for (i in 0 until box.childCount) {
                val v = box.getChildAt(i); val cy = v.top + v.height / 2f - mid
                val d = (abs(cy) + v.height * .22f).coerceAtMost(r * .98f); val s = (2 * sqrt(r * r - d * d) / v.width).coerceIn(.55f, 1f)
                v.pivotX = v.width / 2f; v.pivotY = if (cy > 0) 0f else v.height.toFloat(); v.scaleX = s; v.scaleY = s
                if (!v.isPressed) v.alpha = ((s - .55f) / .25f).coerceIn(.25f, 1f)
            }
        }
    }
}
