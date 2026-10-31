package com.coflixgold

import android.content.Context
import com.lagradost.cloudstream3.plugins.CloudstreamPlugin
import com.lagradost.cloudstream3.plugins.Plugin

@CloudstreamPlugin
class CoflixGoldPlugin : Plugin() {
    override fun load(context: Context) {
        CoflixDiagnostic.init(context)
        CoflixSettings.init(context)
        CoflixWebTest.bind(context)
        openSettings = { settingsContext -> CoflixSettings.show(settingsContext) }
        registerMainAPI(CoflixGoldProvider())
    }
    override fun beforeUnload() { CoflixBrowserSession.release() }
}
