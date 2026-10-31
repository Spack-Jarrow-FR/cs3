package com.coflixgold

import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URI

/** Site parsing is separate from Cloudstream so it can be checked on saved/live pages. */
object CoflixParser {
    data class Card(val title: String, val url: String, val poster: String?, val series: Boolean, val versions: List<String> = listOf(url), val languages: Set<String> = listOfNotNull(CoflixLanguage.pageVersion(url)?.name).toSet())
    data class Chapter(val url: String, val title: String, val number: Int, val season: Int, val description: String? = null, val image: String? = null)
    data class Server(val url: String, val label: String, val language: String)
    data class Media(val url: String, val hls: Boolean)

    fun absolute(base: String, value: String): String? = runCatching {
        URI(base).resolve(value.trim()).toString().takeIf {
            value.isNotBlank() && (it.startsWith("https://") || it.startsWith("http://"))
        }
    }.getOrNull()

    fun redactDiagnostic(message: String): String = message.replace(
        Regex("""https?://[^\s"']+"""), "[adresse masquée]"
    ).take(240)

    fun canonicalVidzyEmbed(value: String): String {
        val uri = runCatching { URI(value) }.getOrNull() ?: return value
        if (uri.host.orEmpty().lowercase() !in setOf("vidzy.cc", "vidzy.org", "vidzy.live")) return value
        if (!Regex("""/embed-[A-Za-z0-9]+\.html""").matches(uri.path.orEmpty())) return value
        return "https://vidzy.cc" + uri.rawPath + (uri.rawQuery?.let { "?$it" } ?: "") +
            (uri.rawFragment?.let { "#$it" } ?: "")
    }

    fun preferredVidzy(urls: List<String>): List<String> = urls.filter {
        runCatching { URI(it).host.orEmpty().lowercase() in setOf("vidzy.cc", "vidzy.org", "vidzy.live") }.getOrDefault(false)
    }.distinct().sortedBy { if (URI(it).host.equals("vidzy.cc", true)) 0 else 1 }

    fun packVersions(urls: List<String>): String {
        if (urls.size <= 1) return urls.first()
        val payload = org.json.JSONArray(urls).toString().toByteArray(Charsets.UTF_8)
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        return urls.first().substringBefore('#') + "#coflix-versions=" + payload
    }

    fun unpackVersions(data: String): List<String> {
        val json = when {
            data.contains("#coflix-versions=") -> {
                val hex = data.substringAfter("#coflix-versions=")
                require(hex.length % 2 == 0 && hex.all { it in "0123456789abcdef" })
                String(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray(), Charsets.UTF_8)
            }
            data.startsWith("coflix-variants:") -> data.removePrefix("coflix-variants:")
            else -> return listOf(data.substringBefore('#'))
        }
        val array = org.json.JSONArray(json)
        return (0 until array.length()).map { array.getString(it) }
            .filter { absolute(it, it) != null }.distinct()
    }

    fun voeSources(html: String, base: String, decodeBase64: (String) -> String): List<Media> {
        val doc = Jsoup.parse(html, base)
        if (!doc.title().contains("VOE", true)) return emptyList()
        val node = doc.selectFirst("script[type=application/json]") ?: return emptyList()
        var value = org.json.JSONArray(node.data().trim()).getString(0).map { c ->
            when (c) {
                in 'A'..'Z' -> ('A'.code + (c.code - 'A'.code + 13) % 26).toChar()
                in 'a'..'z' -> ('a'.code + (c.code - 'a'.code + 13) % 26).toChar()
                else -> c
            }
        }.joinToString("")
        for (noise in listOf("@$", "^^", "~@", "%?", "*~", "!!", "#&")) value = value.replace(noise, "")
        value = decodeBase64(value.replace("_", "")).map { (it.code - 3).toChar() }.joinToString("").reversed()
        val data = org.json.JSONObject(decodeBase64(value))
        return listOf("source").mapNotNull { field ->
            val raw = (data.opt(field) as? String)?.takeIf { it.startsWith("https://") || it.startsWith("http://") || it.startsWith("//") } ?: return@mapNotNull null
            val url = absolute(base, raw) ?: return@mapNotNull null
            Media(url, field == "source")
        }
    }

    fun scriptRedirect(html: String, base: String): String? {
        val doc = Jsoup.parse(html, base)
        if (!doc.title().contains("Redirect", true)) return null
        val match = Regex("""window\.location(?:\.href)?\s*=\s*['"](https?://[^'"]+)['"]""")
            .find(doc.select("script").joinToString("\n") { it.data() }) ?: return null
        return absolute(base, match.groupValues[1])
    }

    /** Vidzy's player adds its existing gate token to each HLS request. */
    fun authenticatedVidzyUrl(master: String, target: String): String {
        return runCatching {
            val source = URI(master)
            val destination = URI(target)
            val host = source.host.orEmpty().lowercase()
            val isVidzy = listOf("vidzy.cc", "vidzy.org", "vidzy.live").any { host == it || host.endsWith(".$it") }
            if (!isVidzy || !host.equals(destination.host, true)) return target
            if (!destination.path.orEmpty().let { it.startsWith("/hls2/") || it.startsWith("/v/") }) return target
            val query = destination.rawQuery.orEmpty().split('&')
            if (query.any { it.substringBefore('=') == "gk" }) return target
            val gate = source.rawQuery.orEmpty().split('&').firstOrNull { it.startsWith("gk=") && it.length > 3 }
                ?: return target
            val fragment = target.substringAfter('#', "")
            target.substringBefore('#') + (if (destination.rawQuery.isNullOrEmpty()) "?" else "&") + gate +
                (if (fragment.isNotEmpty()) "#$fragment" else "")
        }.getOrDefault(target)
    }

    fun hlsChildren(text: String, base: String): List<String> {
        if (!text.trimStart('\uFEFF', ' ', '\r', '\n').startsWith("#EXTM3U")) return emptyList()
        return text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull { absolute(base, it) }.toList()
    }

    fun season(title: String): Int? = Regex("""(?i)\b(?:saison|season)\s*(\d+)""")
        .find(title)?.groupValues?.get(1)?.toIntOrNull()

    fun catalogueKey(card: Card): String {
        val normalized = java.text.Normalizer.normalize(card.title, java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "").lowercase()
            .replace(Regex("""\b(?:vf|vostfr|french|multi|1080p|720p)\b"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ").trim()
        // Preserve distinct years when the site includes them in a title.
        return (if (card.series) "series:" else "film:") + normalized
    }

    fun cards(doc: Document, forceSeries: Boolean = false): List<Card> =
        doc.select(".ani.items .item").mapNotNull { item ->
            val anchor = item.selectFirst("a.name[href]") ?: return@mapNotNull null
            val title = anchor.text().trim()
            val url = absolute(doc.baseUri(), anchor.attr("href")) ?: return@mapNotNull null
            if (title.isEmpty()) return@mapNotNull null
            val image = item.selectFirst("img")
            val poster = image?.let { absolute(doc.baseUri(), it.attr("data-src").ifEmpty { it.attr("src") }) }
            val version = CoflixLanguage.pageVersion(url)?.name
            val languages = version?.let { setOf(it) } ?: item.select(".version").text()
                .split(Regex("[^A-Za-z]+")).mapNotNull { CoflixLanguage.normalize(it)?.name }.toSet()
            Card(title, url, poster, forceSeries || season(title) != null, languages = languages)
        } .distinctBy { it.url }.groupBy { catalogueKey(it) }.values.map { variants ->
            val ordered = variants.sortedBy { if (it.url.endsWith("-vf") || it.url.endsWith("-french")) 0 else 1 }
            ordered.first().copy(versions = ordered.map { it.url }, languages = variants.flatMap { it.languages }.toSet())
        }

    fun genericEpisodeTitle(value: String): Boolean =
        Regex("""(?i)(?:épisode|episode|ep)[\s.:#-]*\d+""").matches(value.trim())

    private fun metadataText(value: String): String? = Jsoup.parse(value).text().trim()
        .takeIf { it.isNotEmpty() && it != "null" }

    fun episodes(json: String, base: String, title: String): List<Chapter> {
        val response = JSONObject(json)
        check(response.optBoolean("status", true)) { "Liste des épisodes indisponible" }
        val doc = Jsoup.parse(response.optString("html"), base)
        val groups = doc.select(".episodes[data-season]")
        val titleSeason = season(title)
        return doc.select("a.ep-item[href]").mapIndexedNotNull { index, link ->
            val url = absolute(base, link.attr("href")) ?: return@mapIndexedNotNull null
            val label = link.selectFirst(".title")?.text()?.trim().orEmpty().ifEmpty { link.text().trim() }
            val number = link.attr("data-num").toIntOrNull()
                ?: Regex("""\d+""").find(label)?.value?.toIntOrNull() ?: index + 1
            // The site numbers the only list "1" even on pages titled "Saison 2".
            val season = if (groups.size <= 1 && titleSeason != null) titleSeason
                else link.parents().firstOrNull { it.hasAttr("data-season") }
                    ?.attr("data-season")?.toIntOrNull() ?: titleSeason ?: 1
            // Restrict metadata to this entry; never reuse the season synopsis or poster.
            val entry = link.closest("li") ?: link
            val episodeTitle = listOf(link.attr("data-title"), entry.attr("data-title"),
                link.attr("title"), label).mapNotNull(::metadataText)
                .firstOrNull { !genericEpisodeTitle(it) }
                ?: label.ifEmpty { "Épisode $number" }
            val description = listOf(link.attr("data-description"), link.attr("data-synopsis"),
                entry.attr("data-description"), entry.attr("data-synopsis"),
                entry.selectFirst(".description, .synopsis, .overview")?.text().orEmpty())
                .firstNotNullOfOrNull(::metadataText)
            val image = entry.selectFirst("img")
            val imageUrl = listOf(link.attr("data-image"), link.attr("data-poster"),
                entry.attr("data-image"), entry.attr("data-poster"),
                image?.attr("data-src").orEmpty(), image?.attr("src").orEmpty())
                .firstNotNullOfOrNull { absolute(base, it) }
            Chapter(url, episodeTitle, number, season, description, imageUrl)
        }.distinctBy { it.url }.sortedWith(compareBy({ it.season }, { it.number }))
    }

    fun servers(json: String, base: String): List<Server> {
        val response = JSONObject(json)
        check(response.optBoolean("status", false)) { "Lecteurs indisponibles" }
        val list = response.optJSONArray("message") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val item = list.optJSONObject(i) ?: return@mapNotNull null
            val raw = item.opt("server_link")
            val value = when (raw) { is String -> raw; is JSONObject -> raw.optString("url"); else -> "" }
            val url = absolute(base, value) ?: return@mapNotNull null
            val label = item.optString("server_name").takeUnless { it.isBlank() || it == "false" || it == "null" }
                ?: "Lecteur ${i + 1}"
            Server(url, label, item.optString("version").takeUnless { it == "null" }.orEmpty())
        }.distinctBy { it.url }
    }

    fun media(html: String, base: String): List<Media> {
        // Match actual player sources; unrelated HLS strings can be decoys or adverts.
        val pattern = Regex("""(?i)(?:\bfile|\bsrc)\s*:\s*["']((?:https?:)?//[^"'\s]+\.(?:m3u8|mp4|mpd)(?:\?[^"'\s]*)?)["']""")
        val urls = pattern.findAll(html.replace("\\/", "/")).map { it.groupValues[1] }.toMutableList()
        Jsoup.parse(html, base).select("video[src], video source[src], source[type*=mpegURL]")
            .mapTo(urls) { it.attr("src") }
        return urls.mapNotNull { raw -> absolute(base, org.jsoup.parser.Parser.unescapeEntities(raw, false)) }
            .distinct().map { Media(it, it.substringBefore('?').endsWith(".m3u8", true)) }
    }
}
