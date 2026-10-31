package com.coflixgold

import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.ValueCallback
import android.webkit.WebView
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import android.os.SystemClock

/** Retains the browser that actually validated the stream; no credentials are exported to disk. */
object CoflixBrowserSession {
    private const val IDLE_MILLIS = 5 * 60 * 1000L
    private val sessions = CoflixSessionStore<Session>(4, IDLE_MILLIS,
        { SystemClock.elapsedRealtime() }, { session ->
            session.closed = true
            session.cancelExpiry?.invoke()
            session.cancelExpiry = null
            CoflixDiagnostic.add("Session ${session.label} : fermeture")
            session.close()
        })
    @Synchronized fun owns(view: WebView): Boolean = sessions.snapshot().any { it.second.view === view }
    @Synchronized fun prepare(view: WebView, embed: String, master: String, close: () -> Unit) {
        if (owns(view)) return
        val parsed = URI(master)
        require(parsed.scheme == "https" && isVidzy(parsed.host.orEmpty()))
        val session = Session(UUID.randomUUID().toString(), view, embed, master, System.currentTimeMillis(), close)
        sessions.put(session.id, session)
        // Expiry is scoped to its own id and is postponed while the player still uses it.
        val handler = Handler(Looper.getMainLooper())
        val expire = object : Runnable {
            override fun run() {
                if (!sessions.removeIfIdle(session.id)) handler.postDelayed(this, IDLE_MILLIS)
            }
        }
        session.cancelExpiry = { handler.removeCallbacks(expire) }
        handler.postDelayed(expire, 3 * 60 * 60 * 1000L)
        CoflixDiagnostic.add("Session ${session.label} : WebView conservée séparément")
    }
    @Synchronized fun matching(embeds: List<String>): Session? = sessions.find { session ->
        embeds.any { CoflixParser.canonicalVidzyEmbed(it) == CoflixParser.canonicalVidzyEmbed(session.embed) } &&
            System.currentTimeMillis() - session.created < 3 * 60 * 60 * 1000L
    }
    @Synchronized fun forId(id: String): Session? = sessions.get(id)
    @Synchronized fun releaseView(view: WebView) {
        sessions.snapshot().filter { it.second.view === view }.forEach { sessions.remove(it.first) }
    }
    @Synchronized fun release() { sessions.clear() }
    private fun isVidzy(host: String) = listOf("vidzy.cc", "vidzy.org", "vidzy.live")
        .any { host == it || host.endsWith(".$it") }

    class Session(val id: String, val view: WebView, val embed: String, val master: String,
                  val created: Long, val close: () -> Unit) {
        val label: String get() = id.take(8)
        @Volatile var closed = false
        var cancelExpiry: (() -> Unit)? = null
        private val handler = Handler(Looper.getMainLooper())
        private val sequence = AtomicInteger()
        private fun evaluate(script: String): String {
            if (Looper.myLooper() == Looper.getMainLooper()) throw IOException("Transport vidéo appelé sur le fil UI")
            if (closed) throw IOException("Session $label fermée")
            val queue = ArrayBlockingQueue<String>(1)
            handler.post {
                if (closed) { queue.offer("null"); return@post }
                try {
                    WebView::class.java.getMethod("evaluateJavascript", String::class.java, ValueCallback::class.java)
                        .invoke(view, script, ValueCallback<String> { queue.offer(it ?: "null") })
                } catch (_: Exception) { queue.offer("null") }
            }
            val encoded = queue.poll(10, TimeUnit.SECONDS) ?: throw IOException("WebView ne répond plus")
            if (closed) throw IOException("Session $label fermée")
            if (encoded == "null") return ""
            return JSONArray("[$encoded]").optString(0)
        }

        fun response(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val target = CoflixParser.authenticatedVidzyUrl(master, request.url.toString())
            val uri = URI(target)
            // Only the verified stream server is reachable through this bridge.
            if (uri.scheme != "https" || !uri.host.equals(URI(master).host, true)) {
                throw IOException("Domaine vidéo hors de la session validée")
            }
            val key = UUID.randomUUID().toString()
            val range = request.header("Range").orEmpty()
            val number = sequence.incrementAndGet()
            val started = SystemClock.elapsedRealtime()
            val kind = if (uri.path.endsWith(".m3u8")) "liste" else "segment"
            CoflixDiagnostic.add("Transport $label #$number $kind : début, session ${(System.currentTimeMillis() - created) / 1000} s")
            try {
                evaluate(BOOTSTRAP)
                evaluate("window.__coflixTransport.start(${JSONObject.quote(key)},${JSONObject.quote(target)},${JSONObject.quote(range)});'ok';")
                val deadline = SystemClock.elapsedRealtime() + 45_000
                var meta: JSONObject? = null
                while (SystemClock.elapsedRealtime() < deadline) {
                    val result = evaluate("JSON.stringify(window.__coflixTransport.meta(${JSONObject.quote(key)}))")
                    if (result.isNotBlank() && result != "null") {
                        val candidate = JSONObject(result)
                        if (candidate.optString("error").isNotEmpty()) throw IOException("Requête WebView : ${candidate.optString("error")}")
                        if (candidate.optBoolean("ready")) { meta = candidate; break }
                    }
                    Thread.sleep(100)
                }
                val data = meta ?: throw IOException("Délai de lecture WebView dépassé")
                val length = data.getInt("length")
                if (length > 44_739_244) throw IOException("Segment trop volumineux pour le transport WebView")
                val encoded = StringBuilder(length)
                var offset = 0
                while (offset < length) {
                    encoded.append(evaluate("window.__coflixTransport.chunk(${JSONObject.quote(key)},$offset,524288)"))
                    offset += 524288
                }
                val bytes = Base64.decode(encoded.toString(), Base64.DEFAULT)
                val mime = data.optString("type", "application/octet-stream")
                val builder = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(data.getInt("status")).message("WebView")
                    .body(bytes.toResponseBody(mime.toMediaTypeOrNull()))
                data.optString("range").takeIf { it.isNotBlank() }?.let { builder.header("Content-Range", it) }
                CoflixDiagnostic.add("Transport $label #$number $kind : HTTP ${data.getInt("status")}, ${bytes.size} octets, ${SystemClock.elapsedRealtime() - started} ms")
                return builder.build()
            } catch (error: Exception) {
                CoflixDiagnostic.error("Transport $label #$number $kind après ${SystemClock.elapsedRealtime() - started} ms", error)
                throw error
            } finally {
                runCatching { evaluate("window.__coflixTransport.drop(${JSONObject.quote(key)});'ok'") }
            }
        }
    }

    private val BOOTSTRAP = """
        (function(){
          if(window.__coflixTransport)return 'ok';
          var entries={};
          window.__coflixTransport={
            start:function(id,url,range){
              var controller=new AbortController();
              entries[id]={ready:false,controller:controller};
              (async function(){try{
                var h={};if(range)h.Range=range;
                var r=await fetch(url,{headers:h,cache:'no-store',signal:controller.signal});
                var announced=Number(r.headers.get('Content-Length')||0);
                if(announced>33554432)throw new Error('SegmentTooLarge');
                var a=new Uint8Array(await r.arrayBuffer());
                if(a.length>33554432)throw new Error('SegmentTooLarge');
                var parts=[];for(var i=0;i<a.length;i+=8192)parts.push(String.fromCharCode.apply(null,a.subarray(i,i+8192)));
                if(!entries[id])return;
                entries[id]={controller:controller,ready:true,status:r.status,type:r.headers.get('Content-Type')||'application/octet-stream',range:r.headers.get('Content-Range')||'',data:btoa(parts.join(''))};
              }catch(e){if(entries[id])entries[id]={error:e.name||'Error'};}})();return 'ok';
            },
            meta:function(id){var r=entries[id];if(!r)return null;if(r.error)return {error:r.error};return {ready:r.ready,status:r.status,type:r.type,range:r.range,length:r.data?r.data.length:0};},
            chunk:function(id,offset,size){return entries[id].data.slice(offset,offset+size);},
            drop:function(id){var entry=entries[id];delete entries[id];if(entry&&entry.controller)entry.controller.abort();}
          };return 'ok';
        })();
    """.trimIndent()
}
