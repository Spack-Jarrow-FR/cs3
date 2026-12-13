package fr.animesama.cloudstream

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class AnimeSamaPlugin : Plugin() {
    override fun load(context: Context) {
        val preferences = context.getSharedPreferences("AnimeSama", Context.MODE_PRIVATE)
        val provider = AnimeSamaProvider()
        provider.mainUrl = AnimeSamaParser.siteOrigin(preferences.getString("site_url", "").orEmpty())
            ?: AnimeSamaParser.DEFAULT_SITE
        registerMainAPI(provider)
        registerExtractorAPI(AnsembedExtractor())
        openSettings = { activity ->
            val input = EditText(activity).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
                setSingleLine(true)
                setText(provider.mainUrl)
                setSelectAllOnFocus(true)
            }
            val dialog = AlertDialog.Builder(activity)
                .setTitle("Anime-Sama · Adresse du site")
                .setView(input)
                .setNegativeButton("Annuler", null)
                .setNeutralButton("Par défaut") { _, _ ->
                    preferences.edit().remove("site_url").apply()
                    provider.mainUrl = AnimeSamaParser.DEFAULT_SITE
                }
                .setPositiveButton("Enregistrer", null)
                .create()
            dialog.show()
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val url = AnimeSamaParser.siteOrigin(input.text.toString())
                if (url == null) {
                    input.error = "Saisis un domaine HTTPS, par exemple anime-sama.tv"
                } else {
                    preferences.edit().putString("site_url", url).apply()
                    provider.mainUrl = url
                    dialog.dismiss()
                }
            }
        }
    }
}
