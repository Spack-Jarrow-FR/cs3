package com.coflixgold

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.jsoup.Jsoup
import org.json.JSONObject

fun main() = runBlocking {
    val vf = CoflixLanguage.Preference.VF
    val vo = CoflixLanguage.Preference.VOSTFR
    val base = "https://coflix.gold"
    check(CoflixLanguage.Preference.values().size == 2)
    for (old in listOf(null, "AUTO", "VF", "invalid")) check(CoflixLanguage.savedPreference(old) == vf)
    check(CoflixLanguage.savedPreference("VOSTFR") == vo)
    val pages = listOf("$base/film/test-vf/ep-123", "$base/film/test-vostfr/ep-456", "$base/film/test-truefrench", "$base/film/test-multi")
    check(CoflixLanguage.pages(pages, vo).first() == pages[1])
    check(CoflixLanguage.pages(pages, vf).toSet() == pages.toSet()) // no version is discarded
    check(CoflixLanguage.pageVersion("$base/serie/tracker-saison-3-VOSTFR/ep-99?language=VF") == vo)
    check(CoflixLanguage.pageVersion("$base/film/test?version=vostfr") == null)
    check(CoflixLanguage.pageVersion("$base/film/test-vf-remake") == null)
    val french = CoflixParser.Server("https://vidzy.cc/embed-abc123.html", "Serveur 1", "VF")
    val original = CoflixLanguage.annotate(french, pages[1])
    check(original.language == "VOSTFR" && original.url == french.url)
    val unknown = french.copy(url = "https://unknown.example/embed", language = "MULTI")
    val servers = listOf(original, unknown, french)
    val attempts = mutableListOf<String>()
    // Preferred version exists but cannot produce a link: alternate plays.
    check(firstCoflixPlayable(servers, vf) { group ->
        attempts.add(group.first().language)
        group.first().language == "VOSTFR"
    })
    check(attempts == listOf("VF", "VOSTFR"))
    // A usable preferred source stops fallback, even with an alternate earlier in the site list.
    attempts.clear()
    check(firstCoflixPlayable(servers, vo) { group -> attempts.add(group.first().language); true })
    check(attempts == listOf("VOSTFR"))
    // Only the alternate is available: no unavailable-language error.
    check(firstCoflixPlayable(listOf(french), vo) { it.single() == french })
    attempts.clear()
    check(firstCoflixPlayable(servers, vf) { group ->
        attempts.add(group.first().language); group.first().language == "MULTI"
    })
    check(attempts == listOf("VF", "VOSTFR", "MULTI"))
    check(!firstCoflixPlayable(servers, vf) { false })
    check(!firstCoflixPlayable(emptyList(), vf) { error("must not run") })
    // Cancellation must not trigger an unwanted alternate playback.
    attempts.clear()
    try {
        firstCoflixPlayable(servers, vf) { group -> attempts.add(group.first().language); throw CancellationException("cancel") }
        error("Cancellation swallowed")
    } catch (_: CancellationException) { }
    check(attempts == listOf("VF"))
    check(CoflixLanguage.serverLabel(listOf(original), "https://vidzy.org/embed-abc123.html") == "VOSTFR")
    val packed = CoflixParser.packVersions(pages)
    check(CoflixLanguage.pages(CoflixParser.unpackVersions(packed), vo).toSet() == pages.toSet())

    val html = """<div class='ani items'>
        <div class='item'><a class='name' href='/film/test-truefrench'>Test</a></div>
        <div class='item'><a class='name' href='/film/test-vostfr'>Test</a></div>
        <div class='item'><a class='name' href='/film/other'>Other</a><div class='version'>French</div></div>
        <div class='item'><a class='name' href='/film/unknown'>Unknown</a><div class='version'>MULTI</div></div>
        </div>"""
    val cards = CoflixParser.cards(Jsoup.parse(html, base))
    check(cards.size == 3)
    check(cards.first().languages == setOf("VF", "VOSTFR"))
    check(cards[1].languages == setOf("VF"))
    check(cards[2].languages.isEmpty())
    // Display markers do not enter the identity or the playback URL.
    check(cards.first().title == "Test" && cards.first().versions.size == 2)

    val richEpisodes = """<ul class='episodes' data-season='1'>
        <li><a class='ep-item' data-num='1' href='/film/test/ep-1' data-title='Le départ' data-description='Un &lt;b&gt;nouveau&lt;/b&gt; départ.' data-image='/episode1.jpg'><span class='title'>Episode 1</span></a></li>
        <li><a class='ep-item' data-num='2' href='/film/test/ep-2'><div class='title'>Un retour inattendu</div><img data-src='//images.example/ep2.jpg'><p class='synopsis'>Le retour.</p></a></li>
        <li><a class='ep-item' data-num='3' href='/film/test/ep-3'><div class='title'>Episode 3</div></a></li>
        </ul>"""
    val json = JSONObject().put("status", true).put("html", richEpisodes).toString()
    val chapters = CoflixParser.episodes(json, base, "Test - Saison 3")
    check(chapters.map { it.number } == listOf(1, 2, 3) && chapters.all { it.season == 3 })
    check(chapters[0].title == "Le départ" && chapters[0].description == "Un nouveau départ.")
    check(chapters[0].image == "$base/episode1.jpg")
    check(chapters[1].title == "Un retour inattendu" && chapters[1].description == "Le retour.")
    check(chapters[1].image == "https://images.example/ep2.jpg")
    check(chapters[2].title == "Episode 3" && chapters[2].description == null && chapters[2].image == null)
    println("OK : priorités et repli après échec/absence, migration VF par défaut, annulation, repères langues fusionnées, métadonnées d’épisodes facultatives sans contamination entre épisodes.")
}
