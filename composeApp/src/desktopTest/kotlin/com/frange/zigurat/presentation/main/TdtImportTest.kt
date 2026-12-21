package com.frange.zigurat.presentation.main

import kotlin.test.Test
import kotlin.test.assertEquals

class TdtImportTest {
    @Test
    fun readsOnlyPlayableHlsOptions() {
        val json = """{"countries":[{"name":"X","ambits":[{"name":"Generalistas","channels":[
            {"name":"Canal Uno","logo":"https://example.com/l.png","options":[
              {"format":"m3u8","url":"https://example.com/a.m3u8"},
              {"format":"m3u8","url":"https://example.com/b.m3u8?id=[DEVICE_ID]"},
              {"format":"youtube","url":"https://example.com/yt"}]}]}]}]}"""
        val items = StreamImporter.parse(json)
        assertEquals(2, items.size)
        assertEquals("https://example.com/a.m3u8", items[0].id)
        assertEquals("Canal Uno", items[0].channel)
        assertEquals("Generalistas", items[0].group)
        assertEquals("https://example.com/a.m3u8", cleanContentId(items[0].id))
        val r = resolveStreamUrl("https://example.com/p.m3u8?a=[LMT]&did=[DEVICE_ID]&ip=[IP]")
        assert(r.startsWith("https://example.com/p.m3u8?a=0&did=") && r.endsWith("&ip=") && '[' !in r)
    }
}

class ExportRoundTripTest {
    @Test
    fun webLinksSurviveExportAndImport() {
        val items = listOf(
            com.frange.zigurat.shared.domain.model.StreamItem(id = "a".repeat(40), name = "Ace", channel = "Ace", group = "G"),
            com.frange.zigurat.shared.domain.model.StreamItem(id = "https://example.com/live/playlist.m3u8?x=1", name = "Web", channel = "Web", group = "G")
        )
        val back = StreamImporter.parse(StreamExporter.toJson(items, listOf("G")))
        kotlin.test.assertEquals(items.map { it.id }, back.map { it.id })
    }
}

class WebLinksImportTest {
    private fun ids(text: String) = StreamImporter.parse(text).map { it.id }

    @Test fun bareAddressIsRecognised() {
        assertEquals(listOf("https://stream.ads.ottera.tv/playlist.m3u8?network_id=15618"), ids("https://stream.ads.ottera.tv/playlist.m3u8?network_id=15618"))
        val item = StreamImporter.parse("https://stream.ads.ottera.tv/playlist.m3u8?network_id=15618").single()
        assertEquals("stream.ads.ottera.tv · network_id=15618", item.name)
    }

    @Test fun mixedListWithNamesAndAce() {
        val hash = "a".repeat(40)
        val text = """
            La 2 - https://stream.ads.ottera.tv/playlist.m3u8?network_id=15618
            https://example.com/live/a.m3u8
            acestream://$hash
            https://www.youtube.com/watch?v=abc
        """.trimIndent()
        val items = StreamImporter.parse(text)
        assertEquals(listOf("https://stream.ads.ottera.tv/playlist.m3u8?network_id=15618", "https://example.com/live/a.m3u8", hash), items.map { it.id })
        assertEquals("La 2", items.first().name)
    }

    @Test fun m3uWithExtinfAnyAddress() {
        val text = "#EXTM3U\n#EXTINF:-1 group-title=\"G\" tvg-logo=\"http://l/x.png\",Mi Canal\nhttp://host:8080/live/user/pass/123\n"
        val it = StreamImporter.parse(text).single()
        assertEquals("http://host:8080/live/user/pass/123", it.id); assertEquals("Mi Canal", it.name); assertEquals("G", it.group); assertEquals("http://l/x.png", it.logo)
    }

    @Test fun tdtStreamLabelledPlaylistsAreKept() {
        val json = """{"countries":[{"name":"X","ambits":[{"name":"A","channels":[{"name":"Visión 6","options":[
            {"format":"stream","url":"https://streaming.proceso.info:8888/vision6-web/stream.m3u8"},
            {"format":"stream","url":"https://player.twitch.tv/?channel=x"}]}]}]}]}"""
        assertEquals(listOf("https://streaming.proceso.info:8888/vision6-web/stream.m3u8"), ids(json))
    }
}

class EventPageImportTest {
    @org.junit.Test
    fun eventsPageGivesChannelsAndLinks() {
        val html = """<table><tr><td data-label="Hora">15:45</td><td data-label="Evento">Al-Riyadh SC <img src='x.png'> vs Al-Hilal</td>
            <td data-label="Canales"><div class="popup"><a href='acestream://86262568aa72b956b06ac67b1c310a32248a0e98'>Vamos --> NEW ERA III</a><br>
            <a href='acestream://e572a5178ff72eed7d1d751a18b4b3419699f370'>Vamos --> New Loop</a></div></td></tr></table>"""
        val items = StreamImporter.parse(html)
        kotlin.test.assertEquals(2, items.size)
        kotlin.test.assertEquals("Vamos", items[0].channel)
        kotlin.test.assertEquals("15:45 Al-Riyadh SC vs Al-Hilal · NEW ERA III", items[0].name)
    }
}
