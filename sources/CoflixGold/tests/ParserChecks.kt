package com.coflixgold

import org.jsoup.Jsoup
import java.io.File

fun main(args: Array<String>) {
    val fixtures = File(args.firstOrNull() ?: ".")
    fun text(name: String) = File(fixtures, name).readText()
    val base = "https://coflix.gold"
    val movies = CoflixParser.cards(Jsoup.parse(text("https-movies.html"), base))
    check(movies.size >= 10) { "Catalogue de films incomplet : ${movies.size}" }
    check(movies.none { it.series })
    check(movies.all { "/film/" in it.url && "/ep-" !in it.url && it.poster?.startsWith("https://") == true })
    val page2 = CoflixParser.cards(Jsoup.parse(text("https-movies-page2.html"), base))
    check(page2.size >= 10 && page2.map { it.url } != movies.map { it.url })
    val search = CoflixParser.cards(Jsoup.parse(text("https-search.html"), base))
    check(search.any { it.title == "Matrix" })
    check(search.first { it.title.contains("Teen Titans") }.series)
    val accent = CoflixParser.cards(Jsoup.parse(text("https-search-accent.html"), base))
    check(accent.isNotEmpty())
    val duplicateHtml = """<div class='ani items'>
        <div class='item'><img src='/a.jpg'><a class='name' href='/film/test-vostfr'>Test</a></div>
        <div class='item'><img src='/a.jpg'><a class='name' href='/film/test-vf'>Test</a></div>
        <div class='item'><img src='/b.jpg'><a class='name' href='/film/remake-vf'>Test</a></div>
        </div>"""
    val groupedCards = CoflixParser.cards(Jsoup.parse(duplicateHtml, base))
    check(groupedCards.size == 1 && groupedCards.first().versions.size == 3)
    check(groupedCards.first().url.endsWith("-vf"))
    check(CoflixParser.catalogueKey(CoflixParser.Card("Film VF", "https://test/film-vf", null, false)) == CoflixParser.catalogueKey(CoflixParser.Card("Film VOSTFR", "https://test/film-vostfr", null, false)))
    check(CoflixParser.catalogueKey(CoflixParser.Card("Film (1980)", "https://test/a", null, false)) != CoflixParser.catalogueKey(CoflixParser.Card("Film (2020)", "https://test/b", null, false)))
    val filmVersions = listOf("https://coflix.gold/film/gintama-vf", "https://coflix.gold/film/gintama-vostfr")
    val packed = CoflixParser.packVersions(filmVersions)
    check(packed.startsWith(filmVersions.first() + "#"))
    check(CoflixParser.unpackVersions(packed) == filmVersions)
    check(CoflixParser.unpackVersions(CoflixParser.packVersions(listOf(filmVersions.first()))) == listOf(filmVersions.first()))
    val loop = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1400000\nindex.m3u8\n"
    check(CoflixParser.hlsChildren(loop, "https://test.example/index.m3u8").single() == "https://test.example/index.m3u8")
    check(!loop.contains("#EXTINF:"))
    check(CoflixParser.scriptRedirect("<title>Redirecting...</title><script>window.location.href = 'https://next.example/e/test';</script>", base) == "https://next.example/e/test")
    check(CoflixParser.scriptRedirect("<title>Ad</title><script>window.location.href = 'https://ads.example/';</script>", base) == null)
    if (args.size > 1) {
        val voe = CoflixParser.voeSources(File(args[1]).readText(), "https://shanelocaldog.com/e/test") {
            String(java.util.Base64.getDecoder().decode(it), Charsets.UTF_8)
        }
        check(voe.isNotEmpty() && voe.first().hls)
        println("VOE : décodage de la page réelle Pat’ Patrouille validé, ${voe.size} source(s).")
    }
    val signed = "https://u14.vidzy.cc/hls2/a/master.m3u8?t=signature&gk=test%2Btoken"
    check(CoflixParser.authenticatedVidzyUrl(signed, "https://u14.vidzy.cc/hls2/a/child.m3u8?t=signature") == "https://u14.vidzy.cc/hls2/a/child.m3u8?t=signature&gk=test%2Btoken")
    check(CoflixParser.authenticatedVidzyUrl(signed, "https://u14.vidzy.cc/hls2/a/segment.ts") == "https://u14.vidzy.cc/hls2/a/segment.ts?gk=test%2Btoken")
    check(CoflixParser.authenticatedVidzyUrl(signed, signed) == signed)
    check(CoflixParser.authenticatedVidzyUrl(signed, "https://other.example/hls2/a/segment.ts") == "https://other.example/hls2/a/segment.ts")
    check(CoflixParser.authenticatedVidzyUrl(signed, "https://u14.vidzy.cc/ads/test.ts") == "https://u14.vidzy.cc/ads/test.ts")
    check(CoflixParser.authenticatedVidzyUrl(signed, "https://u14.vidzy.cc/hls2/a/child.m3u8?gk=existing") == "https://u14.vidzy.cc/hls2/a/child.m3u8?gk=existing")
    check(CoflixParser.canonicalVidzyEmbed("https://vidzy.org/embed-vcklx3t5eove.html?autoplay=no") == "https://vidzy.cc/embed-vcklx3t5eove.html?autoplay=no")
    check(CoflixParser.canonicalVidzyEmbed("https://outside.example/embed-test.html") == "https://outside.example/embed-test.html")
    check(CoflixParser.preferredVidzy(listOf("https://vidzy.live/embed-a.html", "https://vidzy.org/embed-b.html", "https://vidzy.cc/embed-c.html")).first() == "https://vidzy.cc/embed-c.html")
    val redacted = CoflixParser.redactDiagnostic("CORS https://u14.vidzy.cc/hls2/test.m3u8?gk=privateToken from https://vidzy.cc/")
    check(!redacted.contains("privateToken") && !redacted.contains("https://"))
    val chapters = CoflixParser.episodes(text("api-series-episodes.json"), base, "R.J. Decker - Saison 2")
    check(chapters.size == 1 && chapters.single().season == 2 && chapters.single().number == 1)
    val many = CoflixParser.episodes(text("api-series-many.json"), base, "Indéfendable - Saison 5")
    check(many.size > 5 && many.all { it.season == 5 })
    check(many.map { it.number } == many.map { it.number }.sorted())
    val servers = CoflixParser.servers(text("api-film-player.json"), base)
    check(servers.size == 4 && servers.first().label == "Lecteur 1" && servers.all { it.language == "VF" })
    check(CoflixParser.servers("""{"status":true,"message":[{"server_link":{"url":"//test.example/embed"},"server_name":"Test"}]}""", base).single().url == "https://test.example/embed")
    check(CoflixParser.servers("""{"status":true,"message":[{"server_link":"javascript:bad()"}]}""", base).isEmpty())
    check(runCatching { CoflixParser.servers("""{"status":false,"message":"Indisponible"}""", base) }.isFailure)
    val media = CoflixParser.media(text("host-vidzy.html"), "https://vidzy.cc/embed-f1godong5j0e.html")
    check(media.size == 1 && media.single().hls)
    check("f1godong5j0e" in media.single().url && "/troll/" !in media.single().url)
    check(CoflixParser.media("""<script>var bait="https://ads.example/troll.m3u8";</script>""", base).isEmpty())
    check(CoflixParser.media("""<video><source src="//cdn.example/video.mp4?a=1&amp;b=2"></video>""", base).single().url == "https://cdn.example/video.mp4?a=1&b=2")
    val grouped = """{"html":"<ul class='episodes' data-season='1'><li><a class='ep-item' href='/film/test/ep-1' data-num='1'>Episode 1</a></li></ul><ul class='episodes' data-season='2'><li><a class='ep-item' href='/film/test/ep-2' data-num='1'>Episode 1</a></li></ul>"}"""
    check(CoflixParser.episodes(grouped, base, "Test").map { it.season } == listOf(1, 2))
    println("OK : catalogue (${movies.size}), pagination (${page2.size}), recherche (${search.size}), accents (${accent.size}), épisodes (${many.size}), saisons, 4 lecteurs, source HLS et liens invalides.")
}
