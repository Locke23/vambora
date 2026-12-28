package br.vambora.watch

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** m = medidas no tempo, d = totais do dia, s = treinos. */
class Db private constructor(c: Context) : SQLiteOpenHelper(c, "vambora.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE m(k TEXT, t INTEGER, v REAL, PRIMARY KEY(k,t)) WITHOUT ROWID")
        db.execSQL("CREATE TABLE d(date TEXT, k TEXT, v REAL, PRIMARY KEY(date,k)) WITHOUT ROWID")
        db.execSQL("CREATE TABLE s(t INTEGER PRIMARY KEY, e INTEGER, type TEXT, json TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, a: Int, b: Int) = Unit

    fun put(k: String, t: Long, v: Double) {
        writableDatabase.insertWithOnConflict("m", null, ContentValues().apply { put("k", k); put("t", t); put("v", v) }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun putAll(k: String, l: List<Pair<Long, Double>>) {
        val w = writableDatabase; w.beginTransaction()
        try { l.forEach { put(k, it.first, it.second) }; w.setTransactionSuccessful() } finally { w.endTransaction() }
    }
    /** Totais só crescem durante o dia: guarda o maior. */
    fun total(date: String, k: String, v: Double) {
        writableDatabase.execSQL("INSERT INTO d VALUES(?,?,?) ON CONFLICT(date,k) DO UPDATE SET v=max(v,excluded.v)", arrayOf<Any>(date, k, v))
    }
    fun workout(start: Long, end: Long, type: String, json: JSONObject) {
        writableDatabase.insertWithOnConflict("s", null, ContentValues().apply { put("t", start); put("e", end); put("type", type); put("json", json.toString()) }, SQLiteDatabase.CONFLICT_REPLACE)
    }
    fun range(k: String, a: Long, b: Long): List<Pair<Long, Double>> =
        readableDatabase.rawQuery("SELECT t,v FROM m WHERE k=? AND t>=? AND t<? ORDER BY t", arrayOf(k, "$a", "$b")).use { c ->
            buildList { while (c.moveToNext()) add(c.getLong(0) to c.getDouble(1)) }
        }
    fun last(k: String, before: Long): Pair<Long, Double>? =
        readableDatabase.rawQuery("SELECT t,v FROM m WHERE k=? AND t<? ORDER BY t DESC LIMIT 1", arrayOf(k, "$before")).use { if (it.moveToFirst()) it.getLong(0) to it.getDouble(1) else null }
    fun prune(before: Long) { writableDatabase.delete("m", "t<?", arrayOf("$before")) }

    /** Documento do dia. Campo sem dado fica de fora, e a planilha mantém o que já tinha. */
    fun day(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): JSONObject {
        val a = date.atStartOfDay(zone).toInstant().toEpochMilli(); val b = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = System.currentTimeMillis(); val o = JSONObject()
        readableDatabase.rawQuery("SELECT k,v FROM d WHERE date=?", arrayOf(date.toString())).use { c -> while (c.moveToNext()) o.put(c.getString(0), r1(c.getDouble(1))) }

        val hr = range("hr", a, b)
        if (hr.isNotEmpty()) {
            val five = Calc.fiveMin(hr, a)
            o.put("hr", JSONObject().put("min", hr.minOf { it.second }.toInt()).put("max", hr.maxOf { it.second }.toInt()).put("avg", hr.map { it.second }.average().toInt()).apply { Calc.resting(five)?.let { put("rest", it) } })
            o.put("hr5", JSONArray().apply { five.forEach { put(it ?: JSONObject.NULL) } })
        }
        // A noite conta pro dia em que você acorda: das 18h da véspera às 18h.
        val na = date.minusDays(1).atTime(18, 0).atZone(zone).toInstant().toEpochMilli(); val nb = minOf(now, date.atTime(18, 0).atZone(zone).toInstant().toEpochMilli())
        if (nb > na) {
            val ev = range("act", na - 6 * 3_600_000L, nb).map { it.first to (it.second == 1.0) }
            val sl = Calc.sleep(ev, na, nb)
            if (sl.isNotEmpty()) o.put("sleep", JSONObject().put("min", sl.sumOf { it.end - it.start } / 60_000)
                .put("start", iso(sl.first().start)).put("end", iso(sl.last().end))
                .put("spans", JSONArray().apply { sl.forEach { put(JSONArray().put(iso(it.start)).put(iso(it.end))) } }))
            range("hrv", na, nb).takeIf { it.isNotEmpty() }?.let { o.put("hrv", r1(it.map { x -> x.second }.average())) }
            range("skin", na, nb).takeIf { it.isNotEmpty() }?.let { o.put("skin", r1(it.map { x -> x.second }.average())) }
        }
        range("spo2", a, b).lastOrNull()?.let { o.put("spo2", it.second.toInt()) }
        val bia = JSONObject(); BIA.forEach { k -> range(k, a, b).lastOrNull()?.let { bia.put(k, r1(it.second)) } }
        if (bia.length() > 0) o.put("bia", bia)
        val ws = JSONArray()
        readableDatabase.rawQuery("SELECT json FROM s WHERE t>=? AND t<? ORDER BY t", arrayOf("$a", "$b")).use { c -> while (c.moveToNext()) ws.put(JSONObject(c.getString(0))) }
        if (ws.length() > 0) o.put("workouts", ws)
        if (o.length() > 0) o.put("at", now)
        return o
    }

    companion object {
        val BIA = listOf("weight", "fatPct", "fatKg", "musclePct", "muscleKg", "leanKg", "water", "bmr")
        @Volatile private var i: Db? = null
        fun get(c: Context) = i ?: synchronized(this) { i ?: Db(c.applicationContext).also { i = it } }
        fun iso(t: Long): String = Instant.ofEpochMilli(t).toString()
        fun r1(v: Double) = Math.round(v * 10) / 10.0
    }
}
