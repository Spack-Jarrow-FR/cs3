package com.coflixgold

import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/** Local, bounded diagnostic. Never record signed URLs, cookies or request headers. */
object CoflixDiagnostic {
    private val entries = mutableListOf<String>()
    private var appContext: Context? = null
    private var vidzyUrl: String? = null
    @Synchronized fun registerVidzy(url: String) { if (vidzyUrl == null) vidzyUrl = url }
    @Synchronized fun setVidzyCandidates(urls: List<String>) {
        vidzyUrl = CoflixParser.preferredVidzy(urls).firstOrNull()
    }
    fun init(context: Context) { appContext = context.applicationContext }
    @Synchronized fun reset() { entries.clear(); vidzyUrl = null; add("Coflix Gold v18 — diagnostic de lecture") }
    @Synchronized fun add(message: String) {
        val safe = CoflixParser.redactDiagnostic(message)
        if (entries.size >= 60) entries.removeAt(1)
        entries.add(safe)
        android.util.Log.i("CoflixGold", safe)
    }
    fun error(stage: String, error: Throwable) {
        add("$stage : ${error.javaClass.simpleName} — ${error.message.orEmpty()}")
        error.cause?.let { add("Cause : ${it.javaClass.simpleName} — ${it.message.orEmpty()}") }
    }
    @Synchronized fun report(): String = if (entries.isEmpty()) "Coflix Gold v18\nLance une vidéo puis reviens ici." else entries.joinToString("\n\n")
    fun notifyFailure() {
        val context = appContext ?: return
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, "Coflix v18 : diagnostic disponible dans les paramètres de l’extension (roue dentée).", Toast.LENGTH_LONG).show()
        }
    }
    fun show(context: Context) {
        Handler(Looper.getMainLooper()).post {
            val text = TextView(context).apply {
                this.text = report()
                textSize = 16f
                setPadding(24, 16, 24, 16)
            }
            val scroll = ScrollView(context).apply { addView(text); isFocusable = true }
            AlertDialog.Builder(context).setTitle("Coflix Gold v18 — Diagnostic")
                .setView(scroll).setNeutralButton("Préparer Vidzy sur la TV") { _, _ ->
                    val target = synchronized(this) { vidzyUrl }
                    if (target != null) CoflixWebTest.show(context, target)
                    else Toast.makeText(context, "Lance d’abord le film pour identifier son lecteur Vidzy.", Toast.LENGTH_LONG).show()
                }.setNegativeButton("Fermer la session Vidzy") { _, _ ->
                    CoflixBrowserSession.release()
                    Toast.makeText(context, "Session Vidzy fermée.", Toast.LENGTH_SHORT).show()
                }.setPositiveButton("Fermer") { dialog, _ -> dialog.dismiss() }.show()
        }
    }
}
