package com.coflixgold

import java.net.URI
import java.util.Locale

/** Version metadata only; leaves URLs, extraction and stream transport untouched. */
object CoflixLanguage {
    enum class Preference(val label: String) {
        VF("VF prioritaire"), VOSTFR("VOSTFR prioritaire")
    }
    fun normalize(value: String): Preference? = when (value.trim().uppercase(Locale.ROOT)) {
        "VF", "FRENCH", "TRUEFRENCH" -> Preference.VF
        "VOSTFR" -> Preference.VOSTFR
        else -> null
    }
    fun pageVersion(url: String): Preference? {
        val path = runCatching { URI(url).path }.getOrNull().orEmpty()
            .substringBefore("/ep-").trimEnd('/').substringAfterLast('/')
        val suffix = Regex("""(?i)(?:^|-)(vostfr|truefrench|french|vf)$""").find(path)?.groupValues?.get(1)
        return suffix?.let(::normalize)
    }
    // Migrate the old AUTO setting as well as an unset/corrupt preference to VF.
    fun savedPreference(value: String?): Preference =
        if (value == "VOSTFR") Preference.VOSTFR else Preference.VF

    fun pages(urls: List<String>, preference: Preference): List<String> =
        urls.sortedBy { if (pageVersion(it) == preference) 0 else 1 }

    fun annotate(server: CoflixParser.Server, page: String): CoflixParser.Server =
        pageVersion(page)?.let { server.copy(language = it.name) } ?: server
    fun serverLabel(servers: List<CoflixParser.Server>, embed: String): String = label(servers.firstOrNull {
        CoflixParser.canonicalVidzyEmbed(it.url) == CoflixParser.canonicalVidzyEmbed(embed)
    }?.language.orEmpty())
    /** Keep language groups separate: a cached alternate must not beat a preferred source. */
    fun groups(servers: List<CoflixParser.Server>, preference: Preference): List<List<CoflixParser.Server>> =
        listOf(preference, if (preference == Preference.VF) Preference.VOSTFR else Preference.VF, null)
            .map { version -> servers.filter { normalize(it.language) == version }.distinctBy { it.url } }
            .filter { it.isNotEmpty() }

    fun label(language: String): String = normalize(language)?.name ?: "Version non précisée"
}

/** Try whole language groups in order, stopping only when one actually returns links. */
suspend fun firstCoflixPlayable(
    servers: List<CoflixParser.Server>, preference: CoflixLanguage.Preference,
    attempt: suspend (List<CoflixParser.Server>) -> Boolean
): Boolean {
    for (group in CoflixLanguage.groups(servers, preference)) {
        if (attempt(group)) return true
    }
    return false
}
