package com.coflixgold

import android.webkit.CookieManager
import com.lagradost.cloudstream3.network.WebViewResolver
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Interceptor
import org.json.JSONArray
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI
import java.net.URLEncoder
import java.util.Collections

class CoflixGoldProvider : MainAPI() {
    override var mainUrl = "https://coflix.gold"
    override var name = "Coflix Gold"
    override var lang = "fr"
    override val hasMainPage = true
    override val hasQuickSearch = false
    override val hasDownloadSupport = true
    override val supportedTypes = setOf(TvType.Movie, TvType.TvSeries, TvType.AnimeMovie)

    override val mainPage = mainPageOf(
        "/movies" to "Films",
        "/series" to "Séries",
        "/movies/animation" to "Animation / Animés"
    )

    private val browserLock = Mutex()
    private val cataloguePages = mutableMapOf<String, MutableMap<Int, Set<String>>>()
    private val playbackAgent = "Mozilla/5.0"
    private val ajaxHeaders get() = mapOf("X-Requested-With" to "XMLHttpRequest")

    private suspend fun page(url: String): Document {
        val response = app.get(url, timeout = 25)
        if (response.code !in 200..299) throw ErrorLoadingException("Coflix : erreur HTTP ${response.code}")
        return Jsoup.parse(response.text, url)
    }

    private fun CoflixParser.Card.result(): SearchResponse =
        // dubStatus is exposed by AnimeSearchResponse, but its media type is independent.
        // Preserve Movie/TvSeries so badges do not reclassify films and series as anime.
        newAnimeSearchResponse(title, CoflixParser.packVersions(versions),
            type = if (series) TvType.TvSeries else TvType.Movie, fix = false) {
            posterUrl = poster
            if ("VF" in languages) addDubStatus(DubStatus.Dubbed)
            if ("VOSTFR" in languages) addDubStatus(DubStatus.Subbed)
        }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val doc = this.page("$mainUrl${request.data}?page=$page")
        val parsed = CoflixParser.cards(doc, request.data == "/series")
        val cards = synchronized(cataloguePages) {
            val pages = cataloguePages.getOrPut(request.data) { mutableMapOf() }
            if (page == 1) pages.clear()
            val earlier = pages.filterKeys { it < page }.values.flatten().toSet()
            pages[page] = parsed.map { CoflixParser.catalogueKey(it) }.toSet()
            parsed.filter { CoflixParser.catalogueKey(it) !in earlier }.map { it.result() }
        }
        val hasNext = doc.select(".pagination a[href]").any {
            Regex("""[?&]page=(\d+)""").find(it.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
                ?.let { n -> n > page } == true
        }
        return newHomePageResponse(request, cards, hasNext)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        val doc = page("$mainUrl/filter?keyword=${URLEncoder.encode(query.trim(), "UTF-8")}")
        return CoflixParser.cards(doc).map { it.result() }
    }

    override suspend fun load(url: String): LoadResponse = loadPage(url)

    private suspend fun loadPage(data: String): LoadResponse {
        val versions = CoflixParser.unpackVersions(data).toMutableList()
        val url = versions.first()
        val doc = page(url)
        val title = doc.selectFirst("#w-info h1, h1.title")?.text()?.trim()
            ?.takeIf { it.isNotEmpty() } ?: throw ErrorLoadingException("Fiche Coflix introuvable")
        val watch = doc.selectFirst("#watch-page") ?: throw ErrorLoadingException("Fiche Coflix invalide")
        val movieId = watch.attr("data-id").takeIf { it.matches(Regex("""\d+""")) }
            ?: throw ErrorLoadingException("Identifiant Coflix absent")
        val poster = doc.selectFirst("#w-info .poster img")?.attr("src")?.let { fixUrl(it) }
        val plot = doc.selectFirst("#w-info .synopsis .content")?.text()
        val tags = doc.select("#w-info .list-genres a").map { it.text() }
        val meta = doc.select("#w-info .meta > div")
        val year = meta.firstOrNull { it.text().contains("Date aired:", true) }?.text()
            ?.let { Regex("""\b(?:19|20)\d{2}\b""").find(it)?.value?.toIntOrNull() }
        val isSeries = CoflixParser.season(title) != null || meta.any {
            it.text().contains("Type:", true) && it.text().contains("Series", true)
        }
        try {
            val matches = CoflixParser.cards(page("$mainUrl/filter?keyword=${URLEncoder.encode(title, "UTF-8")}"))
            val identity = CoflixParser.catalogueKey(CoflixParser.Card(title, url, poster, isSeries))
            matches.filter { CoflixParser.catalogueKey(it) == identity }.flatMap { it.versions }
                .forEach { if (it !in versions && it != url.substringBefore("/ep-")) versions.add(it) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { }
        val recommendations = CoflixParser.cards(doc).map { it.result() }
        if (isSeries) {
            val response = app.get("$mainUrl/ajax/episode/list-episode?movieId=$movieId",
                referer = url, headers = ajaxHeaders, timeout = 25)
            val chapters = CoflixParser.episodes(response.text, url, title).toMutableList()
            for (alternative in versions.drop(1)) {
                try {
                    val other = page(alternative)
                    val id = other.selectFirst("#watch-page")?.attr("data-id") ?: continue
                    val episodesJson = app.get("$mainUrl/ajax/episode/list-episode?movieId=$id",
                        referer = alternative, headers = ajaxHeaders, timeout = 20)
                    chapters.addAll(CoflixParser.episodes(episodesJson.text, alternative, title))
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { }
            }
            if (chapters.isEmpty()) throw ErrorLoadingException("Aucun épisode disponible pour cette saison")
            val episodes = chapters.groupBy { it.season to it.number }.values.map { variants ->
                val chapter = variants.first()
                newEpisode(CoflixParser.packVersions(variants.map { it.url }.distinct())) {
                    name = variants.firstOrNull { !CoflixParser.genericEpisodeTitle(it.title) }?.title ?: chapter.title
                    description = variants.firstNotNullOfOrNull { it.description }
                    posterUrl = variants.firstNotNullOfOrNull { it.image }
                    season = chapter.season
                    episode = chapter.number
                }
            }
            return newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes) {
                this.posterUrl = poster
                this.plot = plot
                this.year = year
                this.tags = tags
                this.recommendations = recommendations
            }
        }
        val episodeId = watch.attr("data-ep-name").takeIf { it.matches(Regex("""\d+""")) }
            ?: throw ErrorLoadingException("Lecteur du film introuvable")
        val playUrl = url.substringBefore("/ep-").trimEnd('/') + "/ep-$episodeId"
        return newMovieLoadResponse(title, url, TvType.Movie, CoflixParser.packVersions(listOf(playUrl) + versions.drop(1))) {
            this.posterUrl = poster
            this.plot = plot
            this.year = year
            this.tags = tags
            this.recommendations = recommendations
        }
    }

    override suspend fun loadLinks(
        data: String, isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit
    ): Boolean {
        CoflixDiagnostic.reset()
        try {
            return resolveLinks(data, subtitleCallback, callback)
        } catch (e: CancellationException) {
            CoflixDiagnostic.error("Annulation / délai Cloudstream", e)
            if (e.message?.contains("Préparation annulée par l’utilisateur") != true) CoflixDiagnostic.notifyFailure()
            throw e
        } catch (e: Throwable) {
            if (e is VirtualMachineError || e is ThreadDeath) throw e
            CoflixDiagnostic.error("Échec global", e)
            CoflixDiagnostic.notifyFailure()
            return false
        }
    }

    private suspend fun resolveLinks(data: String, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        val preference = CoflixSettings.language()
        val pages = CoflixLanguage.pages(CoflixParser.unpackVersions(data), preference)
        CoflixDiagnostic.add("Version demandée : ${preference.label}")
        CoflixDiagnostic.add("Fiches à interroger : ${pages.size}")
        val discovered = coroutineScope {
            pages.map { target -> async {
                try {
                    val episodeId = Regex("""/ep-(\d+)""").find(target)?.groupValues?.get(1)
                        ?: page(target).selectFirst("#watch-page")?.attr("data-ep-name")
                        ?: throw ErrorLoadingException("Identifiant d'épisode absent")
                    val response = app.post("$mainUrl/ajax/episode/player?episode_id=$episodeId",
                        referer = target, headers = ajaxHeaders, timeout = 25)
                    CoflixDiagnostic.add("API lecteurs : HTTP ${response.code}, ${response.text.length} caractères")
                    CoflixParser.servers(response.text, mainUrl).map { server ->
                        CoflixLanguage.annotate(server, target)
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { CoflixDiagnostic.error("API lecteurs", e); emptyList() }
            } }.awaitAll().flatten()
        }
        CoflixDiagnostic.setVidzyCandidates(discovered.map { it.url })
        val success = firstCoflixPlayable(discovered, preference) { group ->
            CoflixDiagnostic.add("Essai de version : ${CoflixLanguage.label(group.first().language)}")
            try {
                resolveServers(group, subtitleCallback, callback)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { CoflixDiagnostic.error("Version sans flux, essai de la suivante", e); false }
        }
        if (!success) throw ErrorLoadingException("Coflix : aucun flux exploitable parmi les versions disponibles")
        return true
    }

    private suspend fun resolveServers(
        servers: List<CoflixParser.Server>, subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        CoflixDiagnostic.add("Lecteurs renvoyés : ${servers.size}")
        val prepared = CoflixBrowserSession.matching(servers.map { it.url })
        if (prepared != null) {
            CoflixDiagnostic.add("Lecture avec la session WebView préparée sur la TV")
            callback(newExtractorLink(name, "$name · ${CoflixLanguage.serverLabel(servers, prepared.embed)} · Vidzy", prepared.master, type = ExtractorLinkType.M3U8) {
                referer = prepared.embed
                extractorData = "coflix-browser-v9:" + prepared.id
            })
            return true
        }
        val vidzy = CoflixParser.preferredVidzy(servers.map { it.url }).firstOrNull()
        if (vidzy != null) {
            CoflixDiagnostic.add("Préparation automatique de Vidzy")
            val automatic = CoflixWebTest.prepareAutomatically(vidzy)
            if (automatic != null) {
                CoflixDiagnostic.add("Session automatique prête : lancement du lecteur natif")
                callback(newExtractorLink(name, "$name · ${CoflixLanguage.serverLabel(servers, vidzy)} · Vidzy", automatic.master, type = ExtractorLinkType.M3U8) {
                    referer = automatic.embed
                    extractorData = "coflix-browser-v9:" + automatic.id
                })
                return true
            }
            CoflixDiagnostic.add("Préparation automatique indisponible : essai des autres lecteurs")
        }
        val emitted = Collections.synchronizedSet(mutableSetOf<String>())
        val emit: (ExtractorLink) -> Unit = { link ->
            if (link.headers.keys.none { it.equals("User-Agent", true) }) {
                link.headers = link.headers + mapOf("User-Agent" to playbackAgent)
            }
            if (emitted.add(link.url)) { CoflixDiagnostic.add("Source transmise : ${link.type}"); callback(link) }
        }
        coroutineScope {
            servers.map { server -> async {
                try {
                    CoflixDiagnostic.add("Extraction HTTP : ${URI(server.url).host}")
                    resolve(server.url, server.language, subtitleCallback, emit, mutableSetOf(), 0)
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) { CoflixDiagnostic.error("Extraction HTTP", e) }
            } }.awaitAll()
        }
        if (emitted.isEmpty()) {
            // Dynamic players must run their own JavaScript to produce the media request.
            // Only open one embedded player at a time on Android TV.
            for (server in servers.distinctBy { URI(it.url).host }.take(3)) {
                try {
                    CoflixDiagnostic.add("Essai WebView : ${URI(server.url).host}")
                    browserLock.withLock { browserSource(server.url, server.language, emit) }
                    if (emitted.isNotEmpty()) break
                } catch (e: CancellationException) { throw e }
                catch (e: Throwable) {
                    if (e is VirtualMachineError || e is ThreadDeath) throw e
                    CoflixDiagnostic.error("WebView", e)
                }
            }
        }
        CoflixDiagnostic.add("Bilan : ${emitted.size} source(s) transmise(s)")
        return emitted.isNotEmpty()
    }

    private suspend fun browserSource(url: String, language: String, emit: (ExtractorLink) -> Unit) {
        val vidzy = URI(url).host.orEmpty().contains("vidzy")
        val pattern = if (vidzy) Regex("""(?i)https?://[^\s]+\.m3u8\?[^\s]*[?&]gk=[^\s]+""")
            else Regex("""(?i)https?://[^\s]+\.(?:m3u8|mp4)(?:\?[^\s]*)?$""")
        val resolver = WebViewResolver(
            interceptUrl = pattern, userAgent = null, useOkhttp = false, timeout = 30_000L,
            script = """(function(){var v=document.querySelector('video');if(v){v.muted=true;var p=v.play();if(p&&p.catch)p.catch(function(){});}})();"""
        )
        val request = resolver.resolveUsingWebView(url = url, referer = null).first
        if (request == null) { CoflixDiagnostic.add("WebView : aucune requête vidéo capturée en 30 secondes"); return }
        CoflixDiagnostic.add("WebView : requête vidéo capturée")
        val mediaUrl = request.url.toString()
        val captured = request.headers.toMap().toMutableMap()
        if (captured.keys.none { it.equals("User-Agent", true) }) {
            captured["User-Agent"] = WebViewResolver.webViewUserAgent ?: USER_AGENT
        }
        CookieManager.getInstance().getCookie(mediaUrl)?.takeIf { it.isNotBlank() }?.let { captured["Cookie"] = it }
        if (vidzy && captured.keys.none { it.equals("Origin", true) }) {
            captured["Origin"] = URI(url).let { "${it.scheme}://${it.authority}" }
        }
        CoflixDiagnostic.add("Vidéo capturée : jeton présent=${URI(mediaUrl).rawQuery.orEmpty().split('&').any { it.startsWith("gk=") }} ; UA=${captured.keys.any { it.equals("User-Agent", true) }} ; cookies=${captured.keys.any { it.equals("Cookie", true) }} ; Origin=${captured.keys.any { it.equals("Origin", true) }}")
        val ref = captured.entries.firstOrNull { it.key.equals("Referer", true) }?.value ?: url
        val hls = mediaUrl.substringBefore('?').endsWith(".m3u8", true)
        if (hls && !validHls(mediaUrl, ref, captured)) return
        emit(newExtractorLink(name, "$name · lecteur web · $language", mediaUrl,
            type = if (hls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO) {
            referer = ref
            headers = captured
        })
    }

    override fun getVideoInterceptor(extractorLink: ExtractorLink): Interceptor? {
        val browserId = extractorLink.extractorData?.takeIf { it.startsWith("coflix-browser-v9:") }
            ?.removePrefix("coflix-browser-v9:")
        if (browserId != null) return Interceptor { chain ->
            val session = CoflixBrowserSession.forId(browserId)
                ?: throw java.io.IOException("Session Vidzy fermée : prépare à nouveau le lecteur sur la TV")
            session.response(chain)
        }
        val master = extractorLink.url
        val parsed = runCatching { URI(master) }.getOrNull() ?: return null
        if (!parsed.rawQuery.orEmpty().split('&').any { it.startsWith("gk=") }) return null
        val host = parsed.host.orEmpty().lowercase()
        if (listOf("vidzy.cc", "vidzy.org", "vidzy.live").none { host == it || host.endsWith(".$it") }) return null
        return Interceptor { chain ->
            val original = chain.request()
            val target = CoflixParser.authenticatedVidzyUrl(master, original.url.toString())
            chain.proceed(if (target == original.url.toString()) original else original.newBuilder().url(target).build())
        }
    }

    private suspend fun validHls(url: String, ref: String, headers: Map<String, String>): Boolean {
        val seen = mutableSetOf<String>()
        suspend fun inspect(target: String, depth: Int): Boolean {
            val authenticated = CoflixParser.authenticatedVidzyUrl(url, target)
            if (depth > 3 || !seen.add(authenticated)) { CoflixDiagnostic.add("HLS : boucle ou profondeur excessive"); return false }
            val response = app.get(authenticated, referer = ref, headers = headers, timeout = 15)
            CoflixDiagnostic.add("HLS niveau $depth : HTTP ${response.code}, ${response.text.length} caractères")
            val text = response.text.trimStart('\uFEFF', ' ', '\r', '\n')
            if (response.code !in 200..299 || !text.startsWith("#EXTM3U")) return false
            if (text.contains("#EXTINF:")) { CoflixDiagnostic.add("HLS : liste de segments valide"); return true }
            if (!text.contains("#EXT-X-STREAM-INF:")) return false
            // Try every rendition: a broken first rendition must not hide valid ones.
            for (child in CoflixParser.hlsChildren(text, response.url).take(6)) {
                if (inspect(child, depth + 1)) return true
            }
            return false
        }
        return inspect(url, 0)
    }

    private suspend fun resolve(
        url: String, language: String, subtitles: (SubtitleFile) -> Unit,
        emit: (ExtractorLink) -> Unit, visited: MutableSet<String>, depth: Int
    ) {
        if (depth > 3 || !visited.add(url)) return
        val host = runCatching { URI(url).host }.getOrNull() ?: return
        if (listOf("vidzy.cc", "vidzy.org", "vidzy.live").any { host == it || host.endsWith(".$it") }) CoflixDiagnostic.registerVidzy(url)
        val label = listOf(name, host.removePrefix("www."), language).filter { it.isNotBlank() }.joinToString(" · ")
        if (Regex("""(?i)\.(m3u8|mp4|mpd)(?:\?|$)""").containsMatchIn(url)) {
            emit(newExtractorLink(name, label, url))
            return
        }
        // A plain player-source parser also covers the current Vidzy reader.
        // Keep the HLS master intact, including all audio and subtitle tracks.
        val response = try { app.get(url, headers = mapOf("User-Agent" to playbackAgent), timeout = 20) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { null }
        if (response != null && response.code in 200..299) {
            val finalUrl = response.url
            val html = response.text
            CoflixDiagnostic.add("Page lecteur ${URI(finalUrl).host} : HTTP ${response.code}, ${html.length} caractères")
            val media = CoflixParser.media(html, finalUrl).ifEmpty {
                if (html.contains("eval(function(p,a,c,k,e")) {
                    CoflixParser.media(getAndUnpack(html), finalUrl)
                } else emptyList()
            }
            CoflixDiagnostic.add("Sources extraites dans la page : ${media.size}")
            if (media.isNotEmpty()) {
                for (item in media) {
                    val streamHeaders = mapOf(
                        "User-Agent" to playbackAgent,
                        "Origin" to URI(finalUrl).let { "${it.scheme}://${it.authority}" }
                    )
                    if (item.hls) {
                        if (!validHls(item.url, finalUrl, streamHeaders)) continue
                    }
                    emit(newExtractorLink(name, label, item.url,
                        type = if (item.hls) ExtractorLinkType.M3U8 else null) {
                        referer = finalUrl
                        headers = streamHeaders
                    })
                }
                Jsoup.parse(html, finalUrl).select("track[src]").forEach { track ->
                    val trackUrl = CoflixParser.absolute(finalUrl, track.attr("src"))
                    if (trackUrl != null) subtitles(SubtitleFile(track.attr("label").ifBlank { track.attr("srclang") }, trackUrl))
                }
                // Continue to built-in extractors even if every static candidate was rejected.
            }
            val scriptTarget = CoflixParser.scriptRedirect(html, finalUrl)
            if (scriptTarget != null) {
                CoflixDiagnostic.add("Redirection JavaScript vers ${URI(scriptTarget).host}")
                resolve(scriptTarget, language, subtitles, emit, visited, depth + 1)
            }
            try {
                val voeMedia = CoflixParser.voeSources(html, finalUrl, ::base64Decode)
                if (voeMedia.isNotEmpty()) CoflixDiagnostic.add("VOE : ${voeMedia.size} source(s) décodée(s)")
                val origin = URI(finalUrl).let { "${it.scheme}://${it.authority}" }
                val voeHeaders = mapOf("User-Agent" to playbackAgent, "Origin" to origin)
                for (item in voeMedia) {
                    if (item.hls && !validHls(item.url, "$origin/", voeHeaders)) continue
                    emit(newExtractorLink(name, "$name · VOE · $language", item.url,
                        type = if (item.hls) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO) {
                        referer = "$origin/"
                        headers = voeHeaders
                    })
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { CoflixDiagnostic.error("Décodage VOE", e) }
            val doc = Jsoup.parse(html, finalUrl)
            val frames = doc.select("#player iframe[src], .embed iframe[src], #video-container iframe[src], body > iframe[src]")
                .mapNotNull { CoflixParser.absolute(finalUrl, it.attr("src")) }.distinct().take(4)
            for (frame in frames) resolve(frame, language, subtitles, emit, visited, depth + 1)
        }
        // Use Cloudstream's maintained extractors for Dood and other known hosts.
        loadExtractor(url, null, subtitles, emit)
    }
}
