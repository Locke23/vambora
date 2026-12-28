package br.vambora.watch

import kotlin.math.abs
import kotlin.math.sqrt

/** Contas puras, sem Android, pra poderem ser testadas na JVM. Tempos em ms. */
object Calc {
    data class Span(val start: Long, val end: Long)

    /** Trechos dormindo a partir das mudanças de estado (tempo, dormindo?). Junta despertares de até 20 min. */
    fun sleep(events: List<Pair<Long, Boolean>>, from: Long, to: Long): List<Span> {
        val raw = ArrayList<Span>(); var s: Long? = null
        for ((t, asleep) in events.sortedBy { it.first }) {
            if (asleep) { if (s == null) s = t } else if (s != null) { raw += Span(s, t); s = null }
        }
        if (s != null) raw += Span(s, to)
        val out = ArrayList<Span>()
        for (x in raw.map { Span(maxOf(it.start, from), minOf(it.end, to)) }.filter { it.end > it.start }) {
            val last = out.lastOrNull()
            if (last != null && x.start - last.end <= 20 * 60_000L) out[out.size - 1] = Span(last.start, x.end) else out += x
        }
        return out.filter { it.end - it.start >= 20 * 60_000L }
    }

    /** RMSSD em ms. Descarta intervalos impossíveis e saltos acima de 20% (artefato de movimento). */
    fun rmssd(ibi: List<Int>): Double? {
        var sum = 0.0; var n = 0
        for (i in 1 until ibi.size) {
            val a = ibi[i - 1]; val b = ibi[i]
            if (a !in 300..2000 || b !in 300..2000 || abs(b - a) > a * 0.2) continue
            sum += (b - a).toDouble() * (b - a); n++
        }
        return if (n >= 30) sqrt(sum / n) else null
    }

    /** Média por janela de 5 min no dia: 288 posições, null onde não houve leitura. */
    fun fiveMin(points: List<Pair<Long, Double>>, dayStart: Long): List<Int?> {
        val s = DoubleArray(288); val c = IntArray(288)
        for ((t, v) in points) { val i = ((t - dayStart) / 300_000L).toInt(); if (t >= dayStart && i < 288) { s[i] += v; c[i]++ } }
        return List(288) { if (c[it] > 0) Math.round(s[it] / c[it]).toInt() else null }
    }

    /** Zona de 0 a 4 pelo percentual do batimento máximo: 60, 70, 80 e 90%. */
    fun zone(hr: Int, max: Int): Int = ((hr * 100 / max) / 10 - 5).coerceIn(0, 4)

    /** Repouso estimado: percentil 5 das médias de 5 min. Precisa de ao menos 2 h de leituras. */
    fun resting(five: List<Int?>): Int? {
        val v = five.filterNotNull().sorted()
        return if (v.size < 24) null else v[(v.size * 0.05).toInt()]
    }
}
