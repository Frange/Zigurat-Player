package com.frange.zigurat.presentation.main

import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class AgendaTest {
    private val page = """<h2 class='fecha'>21/12/2026 (Lunes)</h2><table><tr><td data-label="Hora">15:45</td>
        <td data-label="Deporte"><img src='a.svg'> <span>Fútbol</span></td><td data-label="Competición"><span class='flag'></span> Primera</td>
        <td data-label="Evento">Athletic vs Betis</td><td data-label="Canales"><a href='acestream://86262568aa72b956b06ac67b1c310a32248a0e98'>DAZN --> New Loop</a>
        <a href='acestream://e572a5178ff72eed7d1d751a18b4b3419699f370'>DAZN --> SPORTV</a></td></tr></table>
        <h2 class='fecha'>22/12/2026 (Martes)</h2><table><tr><td data-label="Hora">10:00</td><td data-label="Deporte">Tenis</td><td data-label="Competición">ATP</td>
        <td data-label="Evento">Final</td><td><a href='acestream://86262568aa72b956b06ac67b1c310a32248a0e98'>DAZN --> New Loop</a></td></tr></table>"""

    @Test
    fun readsDaysEventsAndLinks() {
        val ev = Agenda.parse(page)
        assertEquals(2, ev.size)
        assertEquals("Athletic vs Betis", ev[0].title)
        assertEquals("Fútbol", ev[0].sport)
        assertEquals("Primera", ev[0].comp)
        assertEquals(2, ev[0].links.size)
        assertEquals("New Loop", ev[0].links[0].source)
        assertTrue(ev[1].start - ev[0].start > 12 * 3600_000L)   // next day, earlier hour
    }

    @Test
    fun eventsWithoutLinksKeepTheirChannels() {
        val html = """<h2 class='fecha'>21/12/2026 (Lunes)</h2><table><tr><td data-label="Hora">18:00</td><td data-label="Deporte">Fútbol</td>
            <td data-label="Competición">Bundesliga</td><td data-label="Evento">A vs B</td>
            <td data-label="Canales" data-elcano-canales="[&quot;DAZN App Gratis&quot;, &quot;M+ Vamos 2&quot;]"><span>DAZN App Gratis, M+ Vamos 2</span></td></tr></table>"""
        val ev = Agenda.parse(html)
        assertEquals(1, ev.size)
        assertEquals(listOf("DAZN App Gratis", "M+ Vamos 2"), ev[0].links.map { it.channel })
        assertTrue(ev[0].links.all { it.id.isBlank() })
    }

    @Test
    fun finishedEventsAreHidden() {
        val ev = Agenda.parse(page)
        val during = ev[0].start + 30 * 60_000L
        val after = ev[0].start + Agenda.EVENT_MS + 60_000L
        assertEquals(2, Agenda.upcoming(ev, during).size)
        assertEquals(listOf("Final"), Agenda.upcoming(ev, after).map { it.title })
    }

    @Test
    fun realPageDryRun() {
        val f = System.getenv("EVENTS_FILE")?.let { File(it) }?.takeIf { it.exists() } ?: return
        val ev = Agenda.parse(f.readText())
        println("AGENDA events=${ev.size} playable=${ev.sumOf { e -> e.links.count { it.id.isNotBlank() } }} noLink=${ev.count { e -> e.links.none { it.id.isNotBlank() } }}")
    }
}

/** No-op unless ELCANO_DIR holds live.html, w.json, map.txt and eq.json (a saved copy of the page and its data). */
class ElcanoRealTest {
    @org.junit.Test
    fun matchesPageScript() {
        val d = System.getenv("ELCANO_DIR")?.let { File(it) }?.takeIf { it.exists() } ?: return
        val ev = Agenda.parse(File(d, "live.html").readText())
        val rules = Elcano.rules(File(d, "map.txt").readText())
        val el = Elcano(Elcano.dictionary(File(d, "w.json").readText(), rules), Elcano.equivalences(File(d, "eq.json").readText()))
        val out = ev.mapIndexed { i, e -> "$i " + el.linksFor(e.declared).joinToString(",") { it.id } }
        File(d, "kt.txt").writeText(out.joinToString("\n") + "\n")
    }
}

/** No-op unless ELCANO_URL names a live agenda page: runs the whole download path. */
class ElcanoLiveTest {
    @org.junit.Test
    fun loadsFromThePage() {
        val url = System.getenv("ELCANO_URL") ?: return
        val page = httpGet(url) ?: error("page not reachable")
        val el = Elcano.load(url, page) ?: error("no extra links found")
        val ev = el.extend(Agenda.parse(page))
        println("ELCANO events=${ev.size} playable=${ev.sumOf { e -> e.links.count { it.id.isNotBlank() } }} noLink=${ev.count { e -> e.links.none { it.id.isNotBlank() } }}")
        println("ELCANO first=" + ev.first().links.joinToString { it.channel + "/" + it.source })
    }
}
