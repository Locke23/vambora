package br.vambora.watch

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.samsung.android.service.health.tracking.ConnectionListener
import com.samsung.android.service.health.tracking.HealthTracker
import com.samsung.android.service.health.tracking.HealthTrackerException
import com.samsung.android.service.health.tracking.HealthTrackingService
import com.samsung.android.service.health.tracking.data.DataPoint
import com.samsung.android.service.health.tracking.data.HealthTrackerType
import com.samsung.android.service.health.tracking.data.TrackerUserProfile
import com.samsung.android.service.health.tracking.data.ValueKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.time.LocalDate

/** Samsung Health Sensor SDK 1.4. Sem parceria com a Samsung, exige o modo desenvolvedor do Health Platform no relógio. */
object Samsung : Sensors {
    override val available = true
    private val main = Handler(Looper.getMainLooper())
    private const val SPO2_DONE = 2
    private const val HR_OK = 1

    private fun why(e: HealthTracker.TrackerError) = when (e) {
        HealthTracker.TrackerError.SDK_POLICY_ERROR -> "Ligue o modo dev do Health Platform"
        HealthTracker.TrackerError.PERMISSION_ERROR -> "Falta permissão dos sensores"
        else -> "Erro do sensor: $e"
    }
    private fun listener(data: (List<DataPoint>) -> Unit, error: (String) -> Unit) = object : HealthTracker.TrackerEventListener {
        override fun onDataReceived(list: List<DataPoint>) = data(list)
        override fun onFlushCompleted() = Unit
        override fun onError(e: HealthTracker.TrackerError) = error(why(e))
    }
    private fun connect(c: Context, ok: (HealthTrackingService) -> Unit, error: (String) -> Unit): HealthTrackingService {
        lateinit var s: HealthTrackingService
        s = HealthTrackingService(object : ConnectionListener {
            override fun onConnectionSuccess() { main.post { try { ok(s) } catch (e: Exception) { error(e.message ?: "Sensor indisponível") } } }
            override fun onConnectionEnded() = Unit
            override fun onConnectionFailed(e: HealthTrackerException) = error("Health Platform não respondeu")
        }, c.applicationContext)
        s.connectService(); return s
    }

    override fun night(c: Context, hr: (Long, Int) -> Unit, ibi: (Long, List<Int>) -> Unit, skin: (Long, Float) -> Unit, error: (String) -> Unit): AutoCloseable {
        val on = ArrayList<HealthTracker>()
        val s = connect(c, { sv ->
            val can = sv.trackingCapability.supportHealthTrackerTypes
            if (HealthTrackerType.HEART_RATE_CONTINUOUS in can) on += sv.getHealthTracker(HealthTrackerType.HEART_RATE_CONTINUOUS).also { t ->
                t.setEventListener(listener({ l -> l.forEach { p ->
                    if (p.getValue(ValueKey.HeartRateSet.HEART_RATE_STATUS) == HR_OK) hr(p.timestamp, p.getValue(ValueKey.HeartRateSet.HEART_RATE))
                    val v = p.getValue(ValueKey.HeartRateSet.IBI_LIST) ?: emptyList(); val st = p.getValue(ValueKey.HeartRateSet.IBI_STATUS_LIST) ?: emptyList()
                    val good = v.filterIndexed { i, _ -> st.getOrNull(i) == 0 }
                    if (good.isNotEmpty()) ibi(p.timestamp, good)
                } }, error))
            }
            if (HealthTrackerType.SKIN_TEMPERATURE_CONTINUOUS in can) on += sv.getHealthTracker(HealthTrackerType.SKIN_TEMPERATURE_CONTINUOUS).also { t ->
                t.setEventListener(listener({ l -> l.forEach { p -> if (p.getValue(ValueKey.SkinTemperatureSet.STATUS) == 0) skin(p.timestamp, p.getValue(ValueKey.SkinTemperatureSet.OBJECT_TEMPERATURE)) } }, error))
            }
        }, error)
        return AutoCloseable { main.post { on.forEach { it.unsetEventListener() }; s.disconnectService() } }
    }

    private suspend fun <T> once(c: Context, tracker: (HealthTrackingService) -> HealthTracker, read: (DataPoint) -> T?): T = withContext(Dispatchers.Main) {
        val r = CompletableDeferred<T>(); var t: HealthTracker? = null
        val fail = { m: String -> r.completeExceptionally(IllegalStateException(m)); Unit }
        val s = connect(c, { sv -> t = tracker(sv).also { it.setEventListener(listener({ l -> l.firstNotNullOfOrNull(read)?.let { v -> r.complete(v) } }, fail)) } }, fail)
        try { withTimeout(45_000) { r.await() } } finally { t?.unsetEventListener(); s.disconnectService() }
    }

    override suspend fun bia(c: Context, weightKg: Float, progress: (Int) -> Unit): Map<String, Double> {
        val g = Config(c)
        check(g.height > 0 && g.birth > 1900) { "Configure altura e ano de nascimento" }
        val u = TrackerUserProfile.Builder().setHeight(g.height).setWeight(weightKg).setAge(LocalDate.now().year - g.birth).setGender(g.gender).build()
        return once(c, { it.getHealthTracker(HealthTrackerType.BIA_ON_DEMAND, u) }) { p ->
            fun n(k: ValueKey<*>) = (p.getValue(k) as? Number)?.toDouble() ?: 0.0
            val pr = n(ValueKey.BiaSet.PROGRESS); progress(pr.toInt())
            if (n(ValueKey.BiaSet.STATUS) != 0.0 || pr < 100 || n(ValueKey.BiaSet.BODY_FAT_RATIO) <= 0) null
            else mapOf("weight" to weightKg.toDouble(), "fatPct" to n(ValueKey.BiaSet.BODY_FAT_RATIO), "fatKg" to n(ValueKey.BiaSet.BODY_FAT_MASS),
                "musclePct" to n(ValueKey.BiaSet.SKELETAL_MUSCLE_RATIO), "muscleKg" to n(ValueKey.BiaSet.SKELETAL_MUSCLE_MASS), "leanKg" to n(ValueKey.BiaSet.FAT_FREE_MASS),
                "water" to n(ValueKey.BiaSet.TOTAL_BODY_WATER), "bmr" to n(ValueKey.BiaSet.BASAL_METABOLIC_RATE))
        }
    }

    override suspend fun spo2(c: Context): Int = once(c, { it.getHealthTracker(HealthTrackerType.SPO2_ON_DEMAND) }) { p ->
        if (p.getValue(ValueKey.SpO2Set.STATUS) == SPO2_DONE) p.getValue(ValueKey.SpO2Set.SPO2) else null
    }
}
