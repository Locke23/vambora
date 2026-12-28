package br.vambora.watch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.time.Instant

data class Live(val mode: String = "", val since: Long = 0, val hr: Int = 0, val kcal: Int = 0, val skin: Float = 0f, val msg: String = "")

/** Treino (batimento a cada segundo) e noite (batimento, HRV e temperatura da pele). */
class SessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client by lazy { HealthServices.getClient(this).exerciseClient }
    private var night: AutoCloseable? = null
    private var nightEnd: Job? = null
    private val ibi = ArrayList<Int>(); private var ibiAt = 0L
    private val minute = ArrayList<Int>(); private var minuteAt = 0L
    private val beats = ArrayList<Pair<Long, Double>>()
    private var kcal = 0.0; private var type = ""; private var start = 0L; private var finishing = false

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val act = i?.action
        if (act == STOP) { finish(); return START_NOT_STICKY }
        if (act == null || live.value.mode.isNotEmpty()) { if (live.value.mode.isEmpty()) stopSelf(); return START_NOT_STICKY }
        val label = i.getStringExtra("label") ?: "Sessão"
        ServiceCompat.startForeground(this, 1, notice(label), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
        finishing = false; beats.clear(); kcal = 0.0; start = System.currentTimeMillis(); live.value = Live(act, start, msg = label)
        if (act == NIGHT) startNight() else { type = i.getStringExtra("type") ?: "strength"; scope.launch { startWorkout() } }
        return START_NOT_STICKY
    }

    private fun startNight() {
        val db = Db.get(this)
        db.put("act", start, 1.0)
        night = try {
            Samsung.night(this,
                hr = { t, v -> if (t - minuteAt >= 60_000) flushMinute(t); minute += v; live.value = live.value.copy(hr = v) },
                ibi = { t, l -> if (t - ibiAt >= 300_000) flushIbi(t); ibi += l },
                skin = { t, v -> db.put("skin", t / 60_000 * 60_000, v.toDouble()); live.value = live.value.copy(skin = v) },
                error = { live.value = live.value.copy(msg = it) })
        } catch (e: Exception) { live.value = live.value.copy(msg = e.message ?: "Erro"); null }
        nightEnd = scope.launch { delay(11 * 3_600_000L); finish() }
    }
    private fun flushMinute(t: Long) { if (minute.isNotEmpty()) Db.get(this).put("hr", minuteAt, minute.average()); minute.clear(); minuteAt = t }
    private fun flushIbi(t: Long) { Calc.rmssd(ibi)?.let { Db.get(this).put("hrv", ibiAt, it) }; ibi.clear(); ibiAt = t }

    private val cb = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
            val l = update.latestMetrics.getData(DataType.HEART_RATE_BPM).filter { it.value > 0 }.map { it.getTimeInstant(boot).toEpochMilli() to it.value }
            beats += l; update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.let { kcal = it.total }
            live.value = live.value.copy(hr = l.lastOrNull()?.second?.toInt() ?: live.value.hr, kcal = kcal.toInt())
            if (update.exerciseStateInfo.state.isEnded) finish()
        }
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit
        override fun onRegistered() = Unit
        override fun onRegistrationFailed(throwable: Throwable) { live.value = live.value.copy(msg = "Sensor não respondeu") }
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) = Unit
    }

    private suspend fun startWorkout() = try {
        val t = TYPES[type]?.second ?: ExerciseType.WORKOUT
        val can = client.getCapabilitiesAsync().await().getExerciseTypeCapabilities(t).supportedDataTypes
        client.setUpdateCallback(cb)
        client.startExerciseAsync(ExerciseConfig.builder(t).setDataTypes(setOf<DataType<*, *>>(DataType.HEART_RATE_BPM, DataType.CALORIES_TOTAL).filter { it in can }.toSet())
            .setIsAutoPauseAndResumeEnabled(false).setIsGpsEnabled(false).build()).await()
        Unit
    } catch (e: Exception) { live.value = live.value.copy(msg = "Não iniciou: ${e.message}") }

    private fun finish() {
        val l = live.value; if (l.mode.isEmpty()) { stopSelf(); return }
        if (finishing) return
        finishing = true
        val now = System.currentTimeMillis(); val db = Db.get(this)
        if (l.mode == NIGHT) { flushMinute(now); flushIbi(now); db.put("act", now, 0.0); night?.close(); nightEnd?.cancel(); done() }
        else scope.launch {
            try { client.endExerciseAsync().await() } catch (_: Exception) { }
            try { client.clearUpdateCallbackAsync(cb).await() } catch (_: Exception) { }
            // Um valor por minuto no histórico; o resumo usa todos os segundos.
            db.putAll("hr", beats.groupBy { it.first / 60_000 }.map { (m, v) -> m * 60_000 to v.map { it.second }.average() })
            if (now - start >= 60_000) db.workout(start, now, type, JSONObject().put("type", type).put("start", Db.iso(start)).put("min", (now - start) / 60_000).put("kcal", kcal.toInt()).apply {
                if (beats.isNotEmpty()) { put("avg", beats.map { it.second }.average().toInt()); put("max", beats.maxOf { it.second }.toInt()) }
            })
            done()
        }
    }
    private fun done() { live.value = Live(); Sync.now(this); ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { night?.close(); scope.cancel(); live.value = Live(); super.onDestroy() }

    private fun notice(t: String): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("s", "Sessão", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, "s").setSmallIcon(R.drawable.ic).setContentTitle(t).setContentIntent(pi).setOngoing(true).build()
    }

    companion object {
        const val NIGHT = "night"; const val WORKOUT = "workout"; const val STOP = "stop"
        val live = MutableStateFlow(Live())
        val TYPES = linkedMapOf("strength" to ("Musculação" to ExerciseType.STRENGTH_TRAINING), "treadmill" to ("Esteira" to ExerciseType.RUNNING_TREADMILL),
            "hiit" to ("HIIT" to ExerciseType.HIGH_INTENSITY_INTERVAL_TRAINING), "bike" to ("Bike" to ExerciseType.BIKING_STATIONARY), "walk" to ("Caminhada" to ExerciseType.WALKING))
        fun start(c: Context, mode: String, label: String, type: String = "") { ContextCompat.startForegroundService(c, Intent(c, SessionService::class.java).setAction(mode).putExtra("label", label).putExtra("type", type)) }
        fun stop(c: Context) { c.startService(Intent(c, SessionService::class.java).setAction(STOP)) }
    }
}
