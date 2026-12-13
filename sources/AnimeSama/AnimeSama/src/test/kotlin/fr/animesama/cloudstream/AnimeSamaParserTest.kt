package fr.animesama.cloudstream

import org.jsoup.Jsoup
import org.junit.Assert.*
import org.junit.Test

class AnimeSamaParserTest {
    @Test fun validatesAndNormalizesSiteSetting() {
        assertEquals("https://anime-sama.tv", AnimeSamaParser.siteOrigin(" Anime-Sama.TV/ "))
        assertEquals("https://anime-sama.to", AnimeSamaParser.siteOrigin("https://anime-sama.to:443"))
        for (invalid in listOf("", "http://example.org", "https://user@example.org", "example.org/path",
            "example.org?x=1", "example.org#x", "example.org:8443", "127.0.0.1")) {
            assertNull(invalid, AnimeSamaParser.siteOrigin(invalid))
        }
    }

    @Test fun reusesSavedCatalogueAndEpisodePathsOnTheNewSite() {
        val site = AnimeSamaParser.DEFAULT_SITE
        val old = "https://anime-sama.to/catalogue/one-piece/saison1/vostfr/"
        assertEquals("$site/catalogue/one-piece/saison1/vostfr/", AnimeSamaParser.catalogueOnSite(old, site))
        assertEquals("$site/catalogue/one-piece/", AnimeSamaParser.catalogueOnSite("/catalogue/one-piece/", site))
        assertNull(AnimeSamaParser.catalogueOnSite("https://anime-sama.to/api/lien.php", site))
        assertNull(AnimeSamaParser.catalogueOnSite("/catalogue/one-piece/../../api/", site))
    }

    @Test fun ignoresCommentedSeasonsAndScans() {
        val doc = Jsoup.parse("""<script>
            /* panneauAnime("Fausse saison", "saison99/vostfr"); */
            function panneauAnime(nom, url) {}
            panneauAnime("L'île du héros", "saison1/vostfr");
            panneauScan("Manga", "scan/vf");
            panneauAnime('L\'autre saison', 'saison2/vostfr');
        </script>""")
        val result = AnimeSamaParser.seasons(doc, "https://anime-sama.to/catalogue/exemple/")
        assertEquals(2, result.size)
        assertEquals("L'autre saison", result[1].title)
        assertTrue(result[1].url.endsWith("/saison2/vostfr/"))
    }

    @Test fun parsesSeasonScriptsIndependently() {
        val doc = Jsoup.parse("""<script>var apostrophe = /'/g;</script>
            <script>
                /* panneauAnime("Masquée", "saison99/vostfr"); */
                panneauAnime("Saison 1", "saison1/vostfr");
                panneauAnime("Saison 2", "saison2/vostfr");
                panneauScan("Scans", "scan/vf");
            </script>""")
        val seasons = AnimeSamaParser.seasons(doc, "https://anime-sama.to/catalogue/ao-ashi/")
        assertEquals(listOf("Saison 1", "Saison 2"), seasons.map { it.title })
        assertTrue(seasons.last().url.endsWith("/saison2/vostfr/"))
    }

    @Test fun keepsSparseMirrorIndicesAndAliases() {
        val arrays = AnimeSamaParser.mirrors("""
            // var eps9 = ['https://wrong.test'];
            const eps1 = ['https://video.test/a?x=1,2', '', null, , 'https:\/\/video.test\/e',];
            var eps2 = eps1;
            var eps3 = ["https://video.test/other"];
        """)
        assertEquals(5, arrays.getValue(1).size)
        assertNull(arrays.getValue(1)[2])
        assertNull(arrays.getValue(1)[3])
        assertEquals("https://video.test/e", arrays.getValue(1)[4])
        assertEquals(arrays[1], arrays[2])
        assertFalse(arrays.containsKey(9))
    }

    @Test fun numberingUsesTheLastResetAndPreservesSpecials() {
        val result = AnimeSamaParser.labels("""
            resetListe(); finirListe(1);
            /* resetListe(); creerListe(1, 999); */
            resetListe(); creerListe(62, 63); newSP("63.5"); creerListe(64, 65);
        """, 5)
        assertEquals(listOf(62, 63, null, 64, 65), result.map { it.number })
        assertEquals("Épisode 63.5", result[2].title)
    }

    @Test fun readsInlineEpisodeReferencesAndThePageToken() {
        val doc = Jsoup.parse("""<script>
            /* var epsJeton = "obsolete"; */
            var eps1 = ["lien:101", "", "lien:103"];
            var eps2 = ["lien:201", "lien:202"];
            var epsJeton = "test+token/=";
            resetListe(); finirListe(1);
        </script>""")
        val script = AnimeSamaParser.inlineScript(doc)
        val mirrors = AnimeSamaParser.mirrors(script)
        assertEquals(listOf("lien:101", null, "lien:103"), mirrors[1])
        assertEquals("202", AnimeSamaParser.linkId(mirrors.getValue(2)[1]!!))
        assertNull(AnimeSamaParser.linkId("lien:3&param=value"))
        assertEquals("test+token/=", AnimeSamaParser.episodeToken(script))
        assertEquals(listOf(1, 2, 3), AnimeSamaParser.labels(script, 3).map { it.number })
    }

    @Test fun numbersNormalSeasonsAndNamedFilms() {
        assertEquals(listOf(1, 2, 3), AnimeSamaParser.labels("", 3).map { it.number })
        val result = AnimeSamaParser.labels("""resetListe(); newSPF('Film : l\'aventure');""", 1)
        assertEquals("Film : l'aventure", result.single().title)
    }

    @Test fun resolvesLanguageSwitchesFromDirectoryUrls() {
        val doc = Jsoup.parse("""<a id="switchVF" href="../vf">VF</a><a id="switchVF2" href="../vf2">VF2</a><a id="switchVA" href="../va">VA</a>""")
        val urls = AnimeSamaParser.languages(doc, "https://anime-sama.to/catalogue/titre/saison1/vostfr/")
        assertEquals(3, urls.size)
        assertEquals("https://anime-sama.to/catalogue/titre/saison1/vf/", urls[1])
    }

    @Test fun normalizesCardsAndExcludesScanOnlyWorks() {
        val doc = Jsoup.parse("""
            <div class="as-carte" data-nom="Titre" data-url="/catalogue/titre/">
              <span class="as-badge">Anime</span><span class="as-badge">Scans</span>
              <span class="as-drapeau"><img alt="VF"></span>
            </div>
            <div class="as-carte" data-nom="Scan" data-url="/catalogue/scan/"><span class="as-badge">Scans</span></div>
        """)
        val cards = AnimeSamaParser.cards(doc, "https://anime-sama.to/")
        assertEquals(1, cards.size)
        assertTrue(cards.single().dubbed)
        assertEquals("https://anime-sama.to/catalogue/titre/", AnimeSamaParser.workUrl("https://anime-sama.to/catalogue/titre/saison3/vf/?x=y#episode=4"))
    }
}
