package fr.animesama.cloudstream

import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.newExtractorLink

class AnsembedExtractor : ExtractorApi() {
    override var name = "Ansembed"
    override val mainUrl = "https://ansembed.net"
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String, referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val response = app.get(url, headers = mapOf("Referer" to (referer ?: "${AnimeSamaParser.DEFAULT_SITE}/")), timeout = 25)
        if (response.code !in 200..299) return
        mediaUrls(response.text).forEach { media ->
            callback(newExtractorLink(name, name, media,
                if (media.substringBefore('?').endsWith(".m3u8", true)) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
            ) {
                this.referer = url
                headers = mapOf("Origin" to mainUrl)
            })
        }
    }

    companion object {
        internal fun mediaUrls(html: String): List<String> =
            Regex("""(?:file|src)\s*:\s*["'](https?[^"']+\.(?:m3u8|mp4)(?:\?[^"']*)?)["']""", RegexOption.IGNORE_CASE)
                .findAll(html).map { it.groupValues[1].replace("\\/", "/").replace("&amp;", "&") }
                .distinct().toList()
    }
}
