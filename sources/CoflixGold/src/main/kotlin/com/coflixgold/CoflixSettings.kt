package com.coflixgold

import android.app.AlertDialog
import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.widget.Toast

object CoflixSettings {
    private var preferences: SharedPreferences? = null
    fun init(context: Context) {
        preferences = context.applicationContext.getSharedPreferences("coflixgold_settings", Context.MODE_PRIVATE)
    }
    fun language(): CoflixLanguage.Preference = CoflixLanguage.savedPreference(
        preferences?.getString("language", null)
    )

    fun show(context: Context) {
        Handler(Looper.getMainLooper()).post {
            AlertDialog.Builder(context).setTitle("Coflix Gold — Paramètres")
                .setItems(arrayOf("Version : ${language().label}", "Diagnostic et outils de lecture")) { _, item ->
                    if (item == 0) chooseLanguage(context) else CoflixDiagnostic.show(context)
                }.setNegativeButton("Fermer", null).show()
        }
    }
    private fun chooseLanguage(context: Context) {
        val choices = CoflixLanguage.Preference.values()
        AlertDialog.Builder(context).setTitle("Version à privilégier")
            .setSingleChoiceItems(choices.map { it.label }.toTypedArray(), choices.indexOf(language())) { dialog, index ->
                preferences?.edit()?.putString("language", choices[index].name)?.apply()
                Toast.makeText(context, "${choices[index].label} : appliqué aux prochains chargements de liens.", Toast.LENGTH_LONG).show()
                dialog.dismiss()
            }.setNegativeButton("Annuler", null).show()
    }
}
