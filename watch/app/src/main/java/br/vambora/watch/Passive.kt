package br.vambora.watch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.health.services.client.HealthServices
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.DeltaDataType
import androidx.health.services.client.data.IntervalDataPoint
import androidx.health.services.client.data.PassiveListenerConfig
import androidx.health.services.client.data.UserActivityInfo
import androidx.health.services.client.data.UserActivityState
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.guava.await
import java.time.Instant
import java.time.ZoneId

/** Coleta 24 h pelo Health Services: o próprio relógio agrupa e entrega, então gasta pouca bateria. */
class PassiveService : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        val db = Db.get(this); val boot = Instant.ofEpochMilli(System.currentTimeMillis() - SystemClock.elapsedRealtime())
        db.putAll("hr", dataPoints.getData(DataType.HEART_RATE_BPM).filter { it.value > 0 }.map { it.getTimeInstant(boot).toEpochMilli() to it.value })
        fun <T : Number> daily(t: DeltaDataType<T, IntervalDataPoint<T>>, k: String) = dataPoints.getData(t).forEach {
            // O fim pode cair exatamente à meia-noite: 1 ms antes mantém o total no dia certo.
            db.total(it.getEndInstant(boot).minusMillis(1).atZone(ZoneId.systemDefault()).toLocalDate().toString(), k, it.value.toDouble())
        }
        daily(DataType.STEPS_DAILY, "steps"); daily(DataType.DISTANCE_DAILY, "dist"); daily(DataType.CALORIES_DAILY, "kcal")
        daily(DataType.FLOORS_DAILY, "floors"); daily(DataType.ELEVATION_GAIN_DAILY, "elev")
    }

    override fun onUserActivityInfoReceived(info: UserActivityInfo) {
        val asleep = info.userActivityState == UserActivityState.USER_ACTIVITY_ASLEEP
        Db.get(this).put("act", info.stateChangeTime.toEpochMilli(), if (asleep) 1.0 else 0.0)
    }

    override fun onPermissionLost() { Prefs.of(this).edit().putString("status", "Permissão perdida. Abra o app.").apply() }

    companion object {
        suspend fun register(c: Context) {
            val client = HealthServices.getClient(c).passiveMonitoringClient
            val ok = client.getCapabilitiesAsync().await().supportedDataTypesPassiveMonitoring
            val want = setOf(DataType.HEART_RATE_BPM, DataType.STEPS_DAILY, DataType.DISTANCE_DAILY, DataType.CALORIES_DAILY, DataType.FLOORS_DAILY, DataType.ELEVATION_GAIN_DAILY)
            val cfg = PassiveListenerConfig.builder().setDataTypes(want.filter { it in ok }.toSet()).setShouldUserActivityInfoBeRequested(true).build()
            client.setPassiveListenerServiceAsync(PassiveService::class.java, cfg).await()
        }
    }
}

/** O registro some quando o relógio reinicia. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<RegisterWorker>().build())
        Sync.schedule(context)
    }
}

class RegisterWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork() = try { PassiveService.register(applicationContext); Result.success() } catch (e: Exception) { if (runAttemptCount < 5) Result.retry() else Result.failure() }
}
