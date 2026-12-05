package fr.animesama.cloudstream

import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.mvvm.logError
import com.lagradost.cloudstream3.utils.*
import java.net.URI
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.jsoup.nodes.Document

data class AnimeSamaEpisodeData(val pageUrl: String, val index: Int)

class AnimeSamaProvider : MainAPI() {
    override var mainUrl = "https://anime-sama.to"
    override var name = "Anime-Sama"
    override var lang = "fr"
    override val hasMainPage = true
    override val supportedTypes = setOf(TvType.Anime, TvType.AnimeMovie, TvType.OVA)
    override val mainPage = mainPageOf(
        "/" to "Derniers épisodes",
        "/catalogue/?type%5B%5D=Anime&tri=ajout" to "Animes ajoutés",
        "/catalogue/?type%5B%5D=Film&tri=ajout" to "Films",
        "/catalogue/?type%5B%5D=Anime&langue%5B%5D=VF&tri=ajout" to "Version française"
    )

    private val requests = Semaphore(6)
    private data class Snapshot(val document: Document, val script: String, val mirrors: Map<Int, List<String?>>, val token: String?)
    private data class CachedSnapshot(val time: Long, val value: Snapshot)
    private val cache = linkedMapOf<String, CachedSnapshot>()

    private fun headers(referer: String = "$mainUrl/") = mapOf(
        "Referer" to referer,
        "User-Agent" to "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
        "Accept-Language" to "fr-FR,fr;q=0.9"
    )

    private suspend fun document(url: String, referer: String = "$mainUrl/"): Document = requests.withPermit {
        val response = app.get(url, headers = headers(referer), timeout = 25)
        if (response.code !in 200..299) throw ErrorLoadingException("Anime-Sama : réponse HTTP ${response.code}.")
        response.document
    }

    private fun CatalogueEntry.toSearch(): SearchResponse = newAnimeSearchResponse(
        title, url, if (movie) TvType.AnimeMovie else TvType.Anime
    ) {
        posterUrl = poster
        if (dubbed) addDubStatus(true)
        if (subbed) addDubStatus(false)
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        if (request.data == "/" && page > 1) return newHomePageResponse(request.name, emptyList(), hasNext = false)
        val url = if (request.data == "/") "$mainUrl/" else "$mainUrl${request.data}&page=$page"
        val doc = document(url)
        val entries = if (request.data == "/") {
            // The front page also has the weekly planning. Restrict to the latest releases row.
            val heading = doc.select("h2").firstOrNull { it.text().contains("Derniers épisodes", true) }
            val block = doc.selectFirst("#containerAjoutsAnimes") ?: heading?.parent()?.nextElementSibling()
            block?.let { org.jsoup.Jsoup.parse(it.outerHtml()) }?.let { AnimeSamaParser.cards(it, mainUrl) }
                ?: AnimeSamaParser.cards(doc, mainUrl)
        } else AnimeSamaParser.cards(doc, mainUrl)
        return newHomePageResponse(request.name, entries.map { it.toSearch() }, hasNext = request.data != "/" && doc.selectFirst("a[rel=next]") != null)
    }

    override suspend fun search(query: String): List<SearchResponse> {
        if (query.isBlank()) return emptyList()
        // Anime-Sama intersects multiple type[] filters; combine the types locally instead.
        val url = "$mainUrl/catalogue/?search=${URLEncoder.encode(query.trim(), "UTF-8")}&page=1"
        return AnimeSamaParser.cards(document(url), mainUrl).map { it.toSearch() }
    }

    private suspend fun snapshot(pageUrl: String): Snapshot {
        synchronized(cache) {
            cache[pageUrl]?.takeIf { System.currentTimeMillis() - it.time < 5 * 60_000 }?.let { return it.value }
        }
        val doc = document(pageUrl)
        val script = AnimeSamaParser.inlineScript(doc)
        val token = AnimeSamaParser.episodeToken(script)
        val inlineMirrors = AnimeSamaParser.mirrors(script)
        val mirrors = if (inlineMirrors.values.any { slots -> slots.any { !it.isNullOrBlank() } }) {
            inlineMirrors
        } else {
            val src = doc.select("script[src]").firstOrNull {
                it.attr("src").substringBefore('?').endsWith("episodes.js")
            }?.attr("src") ?: throw ErrorLoadingException("Liste d’épisodes introuvable sur cette page.")
            val scriptUrl = AnimeSamaParser.resolve(pageUrl, src) ?: throw ErrorLoadingException("Adresse de la liste invalide.")
            val legacyScript = requests.withPermit {
                val response = app.get(scriptUrl, headers = headers(pageUrl), timeout = 25)
                if (response.code !in 200..299) throw ErrorLoadingException("Liste d’épisodes inaccessible (HTTP ${response.code}).")
                response.text
            }
            AnimeSamaParser.mirrors(legacyScript)
        }
        if (mirrors.values.all { it.isEmpty() }) throw ErrorLoadingException("Aucun épisode publié pour cette version.")
        val result = Snapshot(doc, script, mirrors, token)
        synchronized(cache) {
            cache[pageUrl] = CachedSnapshot(System.currentTimeMillis(), result)
            while (cache.size > 80) cache.remove(cache.keys.first())
        }
        return result
    }

    private suspend fun <T> available(block: suspend () -> T): T? = try {
        block()
    } catch (e: CancellationException) { throw e
    } catch (e: Exception) { logError(e); null }

    override suspend fun load(url: String): LoadResponse = coroutineScope {
        val workUrl = AnimeSamaParser.workUrl(fixUrl(url)) ?: throw ErrorLoadingException("Adresse d’œuvre invalide.")
        val doc = document(workUrl)
        val title = doc.selectFirst("#titreOeuvre")?.text()?.takeIf { it.isNotBlank() }
            ?: throw ErrorLoadingException("Fiche introuvable. Vérifie l’accès au site.")
        val seasons = AnimeSamaParser.seasons(doc, workUrl)
        if (seasons.isEmpty()) throw ErrorLoadingException("Aucune saison vidéo trouvée sur cette fiche.")
        val seasonNames = seasons.mapIndexed { index, entry -> SeasonData(index + 1, entry.title) }
        val episodes = seasons.mapIndexed { seasonIndex, entry -> async {
            val first = available { snapshot(entry.url) } ?: return@async emptyList<Pair<DubStatus, Episode>>()
            val versions = AnimeSamaParser.languages(first.document, entry.url)
            versions.map { pageUrl -> async {
                val data = if (pageUrl == entry.url) first else available { snapshot(pageUrl) }
                    ?: return@async emptyList<Pair<DubStatus, Episode>>()
                val count = data.mirrors.values.maxOfOrNull { it.size } ?: 0
                val language = URI(pageUrl).path.trimEnd('/').substringAfterLast('/').uppercase()
                val dubStatus = if (language.startsWith("VF")) DubStatus.Dubbed else DubStatus.Subbed
                AnimeSamaParser.labels(data.script, count).mapIndexedNotNull { index, label ->
                    if (data.mirrors.values.none { !it.getOrNull(index).isNullOrBlank() }) return@mapIndexedNotNull null
                    dubStatus to newEpisode(AnimeSamaEpisodeData(pageUrl, index)) {
                        name = "${label.title} · $language"
                        season = seasonIndex + 1
                        episode = label.number ?: (index + 1)
                    }
                }
            } }.awaitAll().flatten()
        } }.awaitAll().flatten()
        if (episodes.isEmpty()) throw ErrorLoadingException("Aucun épisode accessible. Réessaie plus tard ou vérifie le site.")
        val infos = doc.select(".oe-infos").firstOrNull()
        fun info(key: String): String? = infos?.select("dt")?.firstOrNull { it.text().equals(key, true) }?.nextElementSibling()?.text()
        newAnimeLoadResponse(title, workUrl, TvType.Anime) {
            posterUrl = doc.selectFirst("#imgOeuvre")?.attr("src")?.let { AnimeSamaParser.resolve(workUrl, it) }
                ?: doc.selectFirst("meta[property=og:image]")?.attr("content")
            plot = doc.selectFirst("#synopsisText")?.text()
            tags = doc.select(".oe-genres a, .oe-genres span").map { it.text() }.distinct().ifEmpty { null }
            year = info("Début")?.let { Regex("(?:19|20)\\d{2}").find(it)?.value?.toIntOrNull() }
            showStatus = when (info("Statut")?.lowercase()) {
                "terminé" -> ShowStatus.Completed
                "en cours" -> ShowStatus.Ongoing
                else -> null
            }
            this.seasonNames = seasonNames
            addEpisodes(DubStatus.Subbed, episodes.filter { it.first == DubStatus.Subbed }.map { it.second })
            addEpisodes(DubStatus.Dubbed, episodes.filter { it.first == DubStatus.Dubbed }.map { it.second })
            recommendations = AnimeSamaParser.cards(doc, mainUrl).filter { it.url != workUrl }.map { it.toSearch() }
        }
    }

    override suspend fun loadLinks(
        data: String, isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val episode = try { mapper.readValue(data, AnimeSamaEpisodeData::class.java) }
            catch (_: Exception) { throw ErrorLoadingException("Données d’épisode invalides.") }
        val page = try { URI(episode.pageUrl) } catch (_: IllegalArgumentException) { return false }
            catch (_: java.net.URISyntaxException) { return false }
        if (episode.index < 0 || AnimeSamaParser.workUrl(episode.pageUrl) == null ||
            page.scheme != "https" || !URI(mainUrl).host.equals(page.host, ignoreCase = true) ||
            page.userInfo != null || page.port !in listOf(-1, 443)) return false
        val snapshot = snapshot(episode.pageUrl)
        val slots = snapshot.mirrors.toSortedMap().values.mapNotNull { it.getOrNull(episode.index) }.distinct()
        var emitted = false
        var rateLimited = false
        val seen = mutableSetOf<String>()
        val seenPlayers = mutableSetOf<String>()
        val emit: (ExtractorLink) -> Unit = { link ->
            if (seen.add(link.url)) { emitted = true; callback(link) }
        }
        for (slot in slots) {
            val id = AnimeSamaParser.linkId(slot)
            val link = if (id == null) {
                AnimeSamaParser.resolve(episode.pageUrl, slot)
            } else {
                val token = snapshot.token ?: continue
                if (rateLimited) continue
                available {
                    requests.withPermit {
                        val query = URLEncoder.encode(token, "UTF-8")
                        val response = app.get("$mainUrl/api/lien.php?j=$query&l=$id", headers = headers(episode.pageUrl), timeout = 25)
                        if (response.code == 429) rateLimited = true
                        if (response.code !in 200..299) return@withPermit null
                        val url = mapper.readTree(response.text).path("u").asText()
                        url.takeIf { it.startsWith("https://") || it.startsWith("http://") }
                            ?.let { AnimeSamaParser.resolve(episode.pageUrl, it) }
                    }
                }
            } ?: continue
            if (!seenPlayers.add(link)) continue
            available {
                val path = URI(link).path.orEmpty().lowercase()
                if (path.endsWith(".mp4") || path.endsWith(".m3u8") || path.endsWith(".mpd")) {
                    emit(newExtractorLink(name, name, link) { referer = episode.pageUrl })
                } else loadExtractor(link, episode.pageUrl, subtitleCallback, emit)
            }
        }
        if (!emitted && rateLimited) throw ErrorLoadingException("Anime-Sama limite les demandes de lecteurs. Réessaie dans quelques minutes.")
        if (!emitted) throw ErrorLoadingException("Aucun lecteur disponible. Essaie une autre version ou mets Cloudstream à jour.")
        return true
    }
}
