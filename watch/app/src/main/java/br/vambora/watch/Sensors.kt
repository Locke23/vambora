package br.vambora.watch

import android.content.Context

/** Sensores exclusivos da Samsung. Implementado em src/samsung (com o AAR) ou src/stub (sem). */
interface Sensors {
    val available: Boolean
    /** Leitura contínua durante o sono. Fechar encerra os sensores. */
    fun night(c: Context, hr: (Long, Int) -> Unit, ibi: (Long, List<Int>) -> Unit, skin: (Long, Float) -> Unit, error: (String) -> Unit): AutoCloseable
    suspend fun bia(c: Context, weightKg: Float, progress: (Int) -> Unit): Map<String, Double>
    suspend fun spo2(c: Context): Int
}
