package fr.animesama.cloudstream

import java.net.URI
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

internal data class CatalogueEntry(val title: String, val url: String, val poster: String?, val movie: Boolean, val dubbed: Boolean, val subbed: Boolean)
internal data class SeasonEntry(val title: String, val url: String)
internal data class EpisodeLabel(val title: String, val number: Int?)

/** Parses only literal data. Site JavaScript is never executed. */
internal object AnimeSamaParser {
    private data class Token(val text: String, val string: Boolean = false)
    private val language = Regex("(?:vf[0-9]*|vostfr)", RegexOption.IGNORE_CASE)

    const val DEFAULT_SITE = "https://anime-sama.tv"

    fun siteOrigin(value: String): String? {
        val input = value.trim()
        if (input.isEmpty()) return null
        val uri = runCatching { URI(if ("://" in input) input else "https://$input") }.getOrNull()
            ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (!uri.scheme.equals("https", true) || !host.contains('.') || host.all { it.isDigit() || it == '.' } ||
            uri.userInfo != null || uri.port !in listOf(-1, 443) ||
            uri.rawPath !in listOf("", "/") || uri.rawQuery != null || uri.rawFragment != null) return null
        return "https://$host"
    }

    // Favorites and episode data may still contain the former domain.
    fun catalogueOnSite(value: String, site: String): String? {
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        val path = uri.rawPath ?: return null
        if (!path.startsWith("/catalogue/") || !path.split('/').getOrNull(2).orEmpty().matches(Regex("[a-zA-Z0-9_-]+")) ||
            path != uri.normalize().rawPath || uri.userInfo != null) return null
        return site + path
    }

    fun resolve(base: String, value: String): String? = try {
        URI(base).resolve(value.trim()).let { uri ->
            uri.takeIf { it.scheme in listOf("https", "http") && !it.host.isNullOrBlank() }?.toString()
        }
    } catch (_: Exception) { null }

    fun workUrl(url: String): String? {
        val uri = try { URI(url) } catch (_: Exception) { return null }
        val parts = uri.path.orEmpty().split('/').filter { it.isNotBlank() }
        val index = parts.indexOf("catalogue")
        if (index < 0 || index + 1 >= parts.size) return null
        return URI(uri.scheme, uri.authority, "/catalogue/${parts[index + 1]}/", null, null).toString()
    }

    fun cards(document: Document, base: String): List<CatalogueEntry> =
        document.select(".as-carte").mapNotNull { card(it, base) }.distinctBy { it.url }

    private fun card(element: Element, base: String): CatalogueEntry? {
        val badges = element.select(".as-badge").map { it.text().trim() }
        if (badges.none { it.equals("Anime", true) || it.equals("Film", true) }) return null
        val rawUrl = element.attr("data-url").ifBlank { element.selectFirst("a[href]")?.attr("href").orEmpty() }
        val url = resolve(base, rawUrl)?.let(::workUrl) ?: return null
        val title = element.attr("data-nom").ifBlank { element.selectFirst(".as-carte-titre")?.text().orEmpty() }.trim()
        if (title.isBlank()) return null
        val image = element.attr("data-img").ifBlank { element.selectFirst(".as-carte-image img")?.attr("src").orEmpty() }
        val languages = element.select(".as-drapeau img").map { it.attr("alt").uppercase() }
        return CatalogueEntry(title, url, image.takeIf { it.isNotBlank() }?.let { resolve(base, it) },
            badges.any { it.equals("Film", true) } && badges.none { it.equals("Anime", true) },
            languages.any { it.startsWith("VF") }, languages.any { it == "VOSTFR" })
    }

    fun inlineScript(document: Document): String = document.select("script:not([src])").joinToString("\n") { it.data() }

    fun seasons(document: Document, base: String): List<SeasonEntry> {
        val result = mutableListOf<SeasonEntry>()
        for (a in document.select("a.oe-panneau:not(.oe-panneau-scan)")) {
            val url = resolve(base, a.attr("href")) ?: continue
            if (language.matches(URI(url).path.trimEnd('/').substringAfterLast('/'))) result += SeasonEntry(a.text(), url.trimEnd('/') + "/")
        }
        // A JavaScript literal in another script must not hide these calls.
        for (script in document.select("script:not([src])")) {
            val tokens = tokenize(script.data())
            for (i in 0 until (tokens.size - 5).coerceAtLeast(0)) {
                if (!tokens[i].string && tokens[i].text == "panneauAnime" && tokens[i + 1].text == "(" && tokens[i + 2].string &&
                    tokens[i + 3].text == "," && tokens[i + 4].string && tokens[i + 5].text == ")") {
                    val url = resolve(base, tokens[i + 4].text) ?: continue
                    if (language.matches(URI(url).path.trimEnd('/').substringAfterLast('/'))) {
                        result += SeasonEntry(tokens[i + 2].text, url.trimEnd('/') + "/")
                    }
                }
            }
        }
        return result.distinctBy { it.url }
    }

    fun languages(document: Document, base: String): List<String> =
        (listOf(base) + document.select("a[id^=switch]").mapNotNull { resolve(base, it.attr("href")) })
            .filter { language.matches(URI(it).path.trimEnd('/').substringAfterLast('/')) }
            .map { it.trimEnd('/') + "/" }.distinct()

    fun episodeToken(script: String): String? {
        val tokens = tokenize(script)
        return tokens.windowed(3).firstNotNullOfOrNull { (name, equals, value) ->
            value.text.takeIf {
                !name.string && name.text == "epsJeton" && !equals.string &&
                    equals.text == "=" && value.string && it.isNotBlank()
            }
        }
    }

    fun linkId(slot: String): String? =
        slot.removePrefix("lien:").takeIf { slot.startsWith("lien:") && it.isNotEmpty() && it.all { c -> c in '0'..'9' } }

    /** Keep empty slots: removing one would shift every following episode. */
    fun mirrors(script: String): Map<Int, List<String?>> {
        val tokens = tokenize(script)
        val result = linkedMapOf<Int, List<String?>>()
        val aliases = mutableListOf<Pair<Int, Int>>()
        for (i in 0 until (tokens.size - 2).coerceAtLeast(0)) {
            if (tokens[i].string || tokens[i + 1].text != "=") continue
            val number = Regex("eps([0-9]+)").matchEntire(tokens[i].text)?.groupValues?.get(1)?.toIntOrNull() ?: continue
            val alias = Regex("eps([0-9]+)").matchEntire(tokens[i + 2].text)?.groupValues?.get(1)?.toIntOrNull()
            if (alias != null) { aliases += number to alias; continue }
            if (tokens[i + 2].text != "[") continue
            val values = mutableListOf<String?>()
            var slot: String? = null
            var hasValue = false
            var j = i + 3
            while (j < tokens.size && (tokens[j].string || tokens[j].text != "]")) {
                val token = tokens[j]
                when {
                    token.text == "," && !token.string -> { values += slot; slot = null; hasValue = false }
                    token.string -> { slot = token.text.takeIf { it.isNotBlank() }; hasValue = true }
                    else -> hasValue = true
                }
                j++
            }
            if (hasValue) values += slot
            if (j < tokens.size) result[number] = values
        }
        repeat(aliases.size) { for ((target, source) in aliases) result[source]?.let { result[target] = it } }
        return result
    }

    fun labels(script: String, count: Int): List<EpisodeLabel> {
        val size = count.coerceIn(0, 10000)
        val tokens = tokenize(script)
        val labels = mutableListOf<EpisodeLabel>()
        var specials = 0
        fun add(number: Int) { if (labels.size < size) labels += EpisodeLabel("Épisode $number", number) }
        for (i in 0 until (tokens.size - 2).coerceAtLeast(0)) {
            if (tokens[i].string || tokens[i + 1].text != "(") continue
            val value = tokens[i + 2]
            when (tokens[i].text) {
                "resetListe" -> if (value.text == ")") { labels.clear(); specials = 0 }
                "creerListe" -> {
                    val first = value.text.toIntOrNull() ?: continue
                    val last = tokens.getOrNull(i + 4)?.text?.toIntOrNull() ?: continue
                    if (last >= first) for (n in first..last.coerceAtMost(first + size)) add(n)
                }
                "newSP", "newSPF" -> if (value.string || value.text.toDoubleOrNull() != null) {
                    if (labels.size < size) labels += EpisodeLabel(if (tokens[i].text == "newSP") "Épisode ${value.text}" else value.text, null)
                    specials++
                }
                "finirListe" -> {
                    val first = value.text.toIntOrNull() ?: continue
                    if (first <= size - specials) for (n in first..(size - specials)) add(n)
                }
            }
        }
        while (labels.size < size) add(labels.size + 1)
        return labels
    }

    // String-aware lexer: comment markers inside URLs and quoted titles remain intact.
    private fun tokenize(source: String): List<Token> {
        val out = mutableListOf<Token>()
        var i = 0
        while (i < source.length) {
            val c = source[i]
            when {
                c.isWhitespace() -> i++
                source.startsWith("//", i) -> { i = source.indexOf('\n', i).takeIf { it >= 0 } ?: source.length }
                source.startsWith("/*", i) -> { i = source.indexOf("*/", i + 2).takeIf { it >= 0 }?.plus(2) ?: source.length }
                c == '\'' || c == '"' -> {
                    val quote = c; val text = StringBuilder(); i++
                    while (i < source.length && source[i] != quote) {
                        if (source[i] == '\\' && i + 1 < source.length) {
                            i++; val escaped = source[i++]
                            when (escaped) {
                                'n' -> text.append('\n'); 'r' -> text.append('\r'); 't' -> text.append('\t')
                                '\n' -> Unit
                                'u', 'x' -> {
                                    val length = if (escaped == 'u') 4 else 2
                                    val code = source.substring(i, (i + length).coerceAtMost(source.length)).toIntOrNull(16)
                                    if (code != null) { text.append(code.toChar()); i += length } else text.append(escaped)
                                }
                                else -> text.append(escaped)
                            }
                        } else text.append(source[i++])
                    }
                    if (i < source.length) i++
                    out += Token(text.toString(), true)
                }
                c.isLetterOrDigit() || c == '_' || c == '$' -> {
                    val start = i++
                    while (i < source.length && (source[i].isLetterOrDigit() || source[i] == '_' || source[i] == '$' || source[i] == '.')) i++
                    out += Token(source.substring(start, i))
                }
                else -> { out += Token(c.toString()); i++ }
            }
        }
        return out
    }
}
