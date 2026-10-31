package com.coflixgold

import android.app.AlertDialog
import android.app.Activity
import android.content.ContextWrapper
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject

/** Visible, ordinary WebView session. No TLS bypass, credentials bridge or hidden device fingerprint. */
object CoflixWebTest {
    private var activity = WeakReference<Activity>(null)
    private val autoLock = Mutex()

    // Dialog.hide() makes the window GONE even though fetch still depends on its renderer.
    // Retain the measured viewport and visible lifecycle; the transparent window accepts no input.
    private fun transparentWindow(dialog: AlertDialog) {
        dialog.window?.let { window ->
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val attributes = window.attributes
            attributes.alpha = 0f
            attributes.dimAmount = 0f
            attributes.windowAnimations = 0
            window.attributes = attributes
        }
    }

    private fun retainTransportWindow(dialog: AlertDialog, view: WebView) {
        transparentWindow(dialog)
        view.alpha = 1f
        view.onResume()
        CoflixDiagnostic.add("Session transport active ; fenêtre transparente sans interaction")
    }


    fun bind(context: Context) {
        var candidate: Context? = context
        repeat(10) {
            if (candidate is Activity) { activity = WeakReference(candidate as Activity); return }
            candidate = (candidate as? ContextWrapper)?.baseContext ?: return
        }
    }

    fun show(context: Context, originalUrl: String) {
        bind(context)
        open(context, originalUrl, false) { }
    }

    suspend fun prepareAutomatically(originalUrl: String): CoflixBrowserSession.Session? = autoLock.withLock {
        CoflixBrowserSession.matching(listOf(originalUrl))?.let { return@withLock it }
        // Stable and PRE expose this public helper under different platform facade names.
        for (facade in listOf("com.lagradost.api.ContextHelper_androidKt", "com.lagradost.api.ContextHelper_jvmKt")) {
            val global = runCatching { Class.forName(facade).getMethod("getContext").invoke(null) as? Context }.getOrNull()
            if (global != null) bind(global)
        }
        val context = activity.get()?.takeUnless { it.isFinishing }
        if (context == null) {
            CoflixDiagnostic.add("Préparation automatique : aucune fenêtre Cloudstream active")
            return@withLock null
        }
        awaitCoflixPreparation<CoflixBrowserSession.Session>(40_000L) { ready, cancelled ->
            open(context, originalUrl, true, onCancelled = cancelled, onReady = ready)
        }
    }

    private fun open(context: Context, originalUrl: String, automatic: Boolean,
                     onCancelled: () -> Unit = { }, onReady: (CoflixBrowserSession.Session?) -> Unit): () -> Unit {
        val url = CoflixParser.canonicalVidzyEmbed(originalUrl)
        val handler = Handler(Looper.getMainLooper())
        val stopped = AtomicBoolean(false)
        var stopAction: () -> Unit = { }
        handler.post {
            if (stopped.get()) { onReady(null); return@post }
            var web: WebView? = null
            try {
                val status = TextView(context).apply {
                    text = if (automatic) "Chargement de la vidéo…" else "Test Vidzy dans WebView sur cette TV. Appuie sur Lecture dans la page."
                    textSize = 16f
                    setPadding(16, 12, 16, 12)
                }
                val view = WebView(context)
                web = view
                view.settings.javaScriptEnabled = true
                view.settings.domStorageEnabled = true
                view.settings.setSupportMultipleWindows(false)
                var activeDialog: AlertDialog? = null
                var finished = false
                fun complete(session: CoflixBrowserSession.Session?) {
                    if (finished) return
                    finished = true
                    if (automatic) {
                        if (session != null) activeDialog?.let { retainTransportWindow(it, view) } else activeDialog?.dismiss()
                    }
                    onReady(session)
                }
                stopAction = {
                    if (CoflixBrowserSession.owns(view)) CoflixBrowserSession.releaseView(view)
                    else { activeDialog?.dismiss(); if (activeDialog == null) view.destroy() }
                    complete(null)
                }
                if (automatic) view.alpha = 0f
                view.isFocusable = true
                view.isFocusableInTouchMode = true
                view.setWebChromeClient(object : WebChromeClient() {
                    override fun onConsoleMessage(message: android.webkit.ConsoleMessage): Boolean {
                        val value = message.message()
                        if (!value.contains("android-webview-video-poster:") &&
                            (value.contains("cors", true) || value.contains("net::ERR", true) || value.contains("mixed content", true))) {
                            CoflixDiagnostic.add("Console WebView : $value")
                        }
                        return false
                    }
                    override fun onReceivedTitle(view: WebView?, title: String?) {
                        if (stopped.get() || title?.startsWith("CoflixTest:") != true) return
                        try {
                            val data = JSONObject(title.removePrefix("CoflixTest:"))
                            val message = "WebView réel : ${data.optString("phase")}, HTTP ${data.optInt("status")}, ${data.optInt("length")} caractères, segments=${data.optBoolean("segments")}, jeton=${data.optBoolean("gate")}" +
                                data.optString("error").takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                            if (!automatic) status.text = message
                            CoflixDiagnostic.add(message)
                            if (data.optBoolean("segments") && data.optString("master").isNotBlank()) {
                                CoflixBrowserSession.prepare(view ?: return, originalUrl, data.getString("master")) {
                                    Handler(Looper.getMainLooper()).post {
                                        activeDialog?.setOnDismissListener(null)
                                        activeDialog?.dismiss()
                                        web?.stopLoading()
                                        web?.destroy()
                                    }
                                }
                                status.text = "Session Vidzy prête. Choisis « Utiliser ce lecteur », puis relance le film dans Cloudstream."
                                activeDialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.text = "Utiliser ce lecteur"
                                complete(CoflixBrowserSession.matching(listOf(originalUrl)))
                            } else if (automatic && (data.optString("error").isNotBlank() || data.optInt("status") >= 400 ||
                                data.optString("phase").contains("boucle") || data.optString("phase").contains("non obtenu"))) {
                                complete(null)
                            }
                        } catch (e: Exception) {
                            CoflixDiagnostic.error("Rapport WebView visible", e)
                            if (automatic) complete(null)
                        }
                    }
                })
                view.setWebViewClient(object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, target: String): Boolean {
                        val host = runCatching { java.net.URI(target).host.orEmpty() }.getOrDefault("")
                        val allowed = listOf("vidzy.cc", "vidzy.org", "vidzy.live").any { host == it || host.endsWith(".$it") }
                        if (!allowed) CoflixDiagnostic.add("Navigation hors du lecteur bloquée dans le test visible")
                        return !allowed
                    }
                    override fun onPageFinished(view: WebView, currentUrl: String?) {
                        if (stopped.get()) return
                        val host = runCatching { java.net.URI(currentUrl.orEmpty()).host.orEmpty() }.getOrDefault("")
                        if (listOf("vidzy.cc", "vidzy.org", "vidzy.live").none { host == it || host.endsWith(".$it") }) return
                        // Reflection keeps the build compatible with the old Android stub JAR.
                        // evaluateJavascript is available on every supported Android TV device (API 19+).
                        try {
                            WebView::class.java.getMethod("evaluateJavascript", String::class.java, ValueCallback::class.java)
                                .invoke(view, SCRIPT, null)
                        } catch (e: Exception) { CoflixDiagnostic.error("Injection test WebView", e) }
                    }
                })
                val content = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(status, LinearLayout.LayoutParams(-1, -2))
                    addView(view, LinearLayout.LayoutParams(-1, 0, 1f))
                }
                val dialog = AlertDialog.Builder(context).setTitle(if (automatic) "Chargement de la vidéo…" else "Coflix v18 — Préparer Vidzy sur la TV")
                    .setView(content).setPositiveButton(if (automatic) "Annuler" else "Fermer") { d, _ -> d.dismiss() }.create()
                activeDialog = dialog
                dialog.setOnDismissListener {
                    if (!CoflixBrowserSession.owns(view)) { view.stopLoading(); view.destroy() }
                    if (automatic && !finished) { onCancelled(); complete(null) }
                }
                // Apply before show(): no loading panel or window animation is drawn.
                if (automatic) transparentWindow(dialog)
                dialog.show()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                    if (CoflixBrowserSession.owns(view)) retainTransportWindow(dialog, view) else dialog.dismiss()
                }
                dialog.window?.setLayout(-1, -1)
                if (!automatic) view.requestFocus()
                CoflixDiagnostic.add("Préparation ${if (automatic) "discrète" else "visible"} sur ${java.net.URI(url).host} ; sélection déterministe du lecteur")
                view.loadUrl(url)
                if (automatic) handler.postDelayed({ if (!finished) complete(null) }, 35_000L)
            } catch (e: Throwable) {
                if (e is VirtualMachineError || e is ThreadDeath) throw e
                web?.destroy()
                CoflixDiagnostic.error("Ouverture test WebView", e)
                onReady(null)
            }
        }
        return { stopped.set(true); handler.post { stopAction() } }
    }

    private val SCRIPT = """
        (function(){
          if(window.__coflixTest)return;window.__coflixTest=true;
          var tries=0;
          function report(o){if(window.__coflixMaster)o.master=window.__coflixMaster;document.title='CoflixTest:'+JSON.stringify(o);}
          var timer=setInterval(function(){
            tries++;
            function isHls(u){return typeof u==='string'&&/^https?:\/\//i.test(u)&&/\.m3u8(?:[?#]|$)/i.test(u);}
            var src='';
            try{var ps=window.videojs&&videojs.getPlayers();if(ps)for(var k in ps){
              var p=ps[k],candidate=p&&p.currentSource&&p.currentSource();
              if(candidate&&isHls(candidate.src)){src=candidate.src;break;}
              candidate=p&&p.currentSrc&&p.currentSrc();if(isHls(candidate)){src=candidate;break;}
            }}catch(e){}
            if(!src){var v=document.querySelector('video');if(v&&isHls(v.currentSrc||v.src||''))src=v.currentSrc||v.src;}
            if(!src||!window.__vzgk){if(tries>60){clearInterval(timer);report({phase:'source ou jeton non obtenu après 30 s',gate:!!window.__vzgk});}return;}
            clearInterval(timer);
            var base=new URL(src,location.href),origin=base.origin,gate=window.__vzgk;
            function signed(u){var x=new URL(u,base.href);if(x.origin===origin&&!x.searchParams.has('gk'))x.searchParams.set('gk',gate);return x.href;}
            window.__coflixMaster=signed(base.href);
            var seen={};
            async function inspect(u,depth){
              u=signed(u);
              if(seen[u]||depth>3){report({phase:'boucle dans WebView',gate:true});return;}
              seen[u]=true;
              var r=await fetch(u,{cache:'no-store'}),t=await r.text();
              var media=t.indexOf('#EXTINF:')>=0;
              report({phase:media?'liste vidéo valide dans WebView':'liste niveau '+depth,status:r.status,length:t.length,segments:media,gate:true});
              if(media||!r.ok)return;
              if(t.indexOf('#EXT-X-STREAM-INF:')>=0){var lines=t.split(/\r?\n/).map(function(x){return x.trim();}).filter(function(x){return x&&x[0]!=='#';});if(lines.length)await inspect(new URL(lines[0],r.url).href,depth+1);}
            }
            inspect(base.href,0).catch(function(e){report({phase:'échec de la requête dans WebView',gate:true,error:e.name});});
          },500);
        })();
    """.trimIndent()
}
