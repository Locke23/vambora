package br.vambora.watch

import android.content.Context

object Samsung : Sensors {
    override val available = false
    private fun no(): Nothing = throw IllegalStateException("App compilado sem o SDK da Samsung")
    override fun night(c: Context, hr: (Long, Int) -> Unit, ibi: (Long, List<Int>) -> Unit, skin: (Long, Float) -> Unit, error: (String) -> Unit): AutoCloseable = no()
    override suspend fun bia(c: Context, weightKg: Float, progress: (Int) -> Unit): Map<String, Double> = no()
    override suspend fun spo2(c: Context): Int = no()
}
