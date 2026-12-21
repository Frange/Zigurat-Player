package com.frange.zigurat.presentation.main

import java.io.StringReader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EpgTest {
    private val xml = """<?xml version='1.0'?><tv>
	<channel id="La 1 HD">
		<display-name>La 1</display-name>
		<display-name>La 1.TV</display-name>
	</channel>
	<channel id="24Horas.TV"><display-name>24Horas.TV</display-name></channel>
	<channel id="M+ Liga de Campeones"><display-name>M+ Liga de Campeones</display-name></channel>
	<programme start="20261213100000 +0100" stop="20261213110000 +0100" channel="La 1 HD">
		<title lang="es">Informativo &amp; más</title>
		<desc>x</desc>
	</programme>
	<programme start="20261213110000 +0100" stop="20261213120000 +0100" channel="La 1 HD">
		<title lang="es">Cine</title>
	</programme>
	<programme channel="24Horas.TV" start="20261213090000 +0000" stop="20261213110000 +0000"><title>Noticias</title></programme>
	<programme start="20261213090000 +0000" stop="20261213110000 +0000" channel="M+ Liga de Campeones"><title>Champions</title></programme></tv>"""
    private val t = java.text.SimpleDateFormat("yyyyMMddHHmmss Z")
    private val now = t.parse("20261213103000 +0100")!!.time
    private val epg = Epg.fromGuides(Epg.parse(java.io.BufferedReader(StringReader(xml)), now))

    @Test fun matchesByNameIgnoringTagsAndAliases() {
        assertEquals("Informativo & más", epg.now("La 1", now)?.title)
        assertEquals("Informativo & más", epg.now("LA1 HD", now)?.title)
        assertEquals("Informativo & más", epg.now("La 1 TVE", now)?.title)
        assertEquals("Cine", epg.next("la1", now)?.title)
        assertEquals("Noticias", epg.now("Canal 24h", now)?.title)
        assertEquals("Noticias", epg.now("24h (Opción 2)", now)?.title)
        assertEquals("Champions", epg.now("M+ L. de Campeones 1", now)?.title)
        assertNull(epg.now("Otro canal", now))
    }
}
