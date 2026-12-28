package br.vambora.watch

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Recebe a configuração via ADB (scripts/relogio.sh). Só altera o que vier no comando. */
class ConfigReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val url = intent.getStringExtra("url")
        if (url != null && !url.startsWith("https://script.google.com/")) { setResult(1, "URL precisa começar com https://script.google.com/", null); return }
        Prefs.of(context).edit().apply {
            url?.let { putString("url", it.trim()) }
            intent.getStringExtra("token")?.let { putString("token", it.trim()) }
            if (intent.hasExtra("height")) putFloat("height", intent.getFloatExtra("height", 0f))
            if (intent.hasExtra("birth")) putInt("birth", intent.getIntExtra("birth", 0))
            if (intent.hasExtra("maxhr")) putInt("maxhr", intent.getIntExtra("maxhr", 0))
            if (intent.hasExtra("gender")) putInt("gender", intent.getIntExtra("gender", 1))
        }.commit()
        Sync.now(context)
        setResult(0, "Configurado", null)
    }
}
