package br.vambora.watch

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit

object Prefs { fun of(c: Context) = c.getSharedPreferences("vambora", Context.MODE_PRIVATE)!! }

/** Chega pelo ConfigReceiver. Nada disso fica no código nem no APK. */
class Config(c: Context) {
    private val p = Prefs.of(c)
    val url: String get() = p.getString("url", "")!!
    val token: String get() = p.getString("token", "")!!
    val height: Float get() = p.getFloat("height", 0f)
    val birth: Int get() = p.getInt("birth", 0)
    /** Informado, ou 220 menos a idade. Sem ano de nascimento, 190. */
    val maxHr: Int get() = p.getInt("maxhr", 0).takeIf { it in 120..230 } ?: if (birth > 1900) 220 - (LocalDate.now().year - birth) else 190
    val gender: Int get() = p.getInt("gender", 1)
}

/** Reenvia os dias inteiros, num pedido só. Repetir não duplica nada, e dias sem rede entram na próxima. */
class Sync(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val pr = Prefs.of(applicationContext); val db = Db.get(applicationContext)
        val cfg = Config(applicationContext)
        if (cfg.url.isEmpty() || cfg.token.isEmpty()) { pr.edit().putString("status", "Drive não configurado").apply(); return@withContext Result.failure() }
        try {
            val today = LocalDate.now()
            var d = LocalDate.parse(pr.getString("synced", null) ?: today.minusDays(1).toString()).minusDays(1)
            if (d < today.minusDays(60)) d = today.minusDays(60)
            val days = JSONArray()
            while (d <= today) { val doc = db.day(d); if (doc.length() > 0) days.put(doc.put("date", d.toString())); d = d.plusDays(1) }
            if (days.length() > 0) send(JSONObject().put("op", "write").put("token", cfg.token).put("days", days).toString(), cfg.url)
            pr.edit().putString("synced", today.toString()).putString("status", "Enviado às " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"))).apply()
            db.prune(System.currentTimeMillis() - 90 * 86_400_000L)
            Result.success()
        } catch (e: Refused) {
            pr.edit().putString("status", "Drive recusou (${e.message})").apply(); Result.failure()
        } catch (e: IOException) {
            pr.edit().putString("status", "Sem conexão. Tento de novo.").apply(); Result.retry()
        }
    }

    private class Refused(m: String) : Exception(m)

    /** O Apps Script responde ao POST com um redirecionamento, que o HttpURLConnection segue sozinho. O erro vem no corpo, não no status. */
    private fun send(body: String, url: String) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.connectTimeout = 15_000; c.readTimeout = 60_000; c.doOutput = true
            c.setRequestProperty("Content-Type", "text/plain;charset=utf-8")
            c.outputStream.use { it.write(body.toByteArray()) }
            if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
            val txt = c.inputStream.bufferedReader().use { it.readText() }
            val r = try { JSONObject(txt) } catch (e: JSONException) { throw Refused("confira a implantação") }
            if (!r.optBoolean("ok")) { val e = r.optString("error"); if (e == "busy") throw IOException(e) else throw Refused(e) }
        } finally { c.disconnect() }
    }

    companion object {
        private val net = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
        fun schedule(c: Context) { WorkManager.getInstance(c).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<Sync>(30, TimeUnit.MINUTES).setConstraints(net).build()) }
        fun now(c: Context) { WorkManager.getInstance(c).enqueueUniqueWork("sync-now", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<Sync>().setConstraints(net).build()) }
    }
}
