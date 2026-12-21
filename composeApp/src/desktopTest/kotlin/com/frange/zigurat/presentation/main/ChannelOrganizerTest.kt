package com.frange.zigurat.presentation.main

import com.frange.zigurat.shared.domain.model.StreamItem
import kotlin.test.Test
import kotlin.test.assertEquals

class ChannelOrganizerTest {
    private fun run(vararg names: Pair<String, String>): List<Pair<String, String>> {
        val lib = names.mapIndexed { i, (g, n) -> StreamItem(id = "%040d".format(i + 1), name = n, group = g) }
        return ChannelOrganizer.organize(lib).items.map { it.group to it.channel }
    }

    @Test fun variantsOfTheSameChannelJoin() {
        val r = run(
            "LA LIGA" to "M+ LaLiga 720p *", "LA LIGA" to "M+ LaLiga 1080p **", "Movistar+ LaLiga" to "M+ LALIGA (Opción 1)",
            "Movistar+ LaLiga" to "Movistar+ LaLiga", "LA LIGA" to "M+ LaLiga 2 720p **", "Movistar+ LaLiga" to "M+ LALIGA 2 (Opción 2)"
        )
        assertEquals(setOf("M+ LaLiga 1", "M+ LaLiga 2"), r.map { it.second }.toSet())
        assertEquals(setOf("LA LIGA"), r.map { it.first }.toSet())
    }

    @Test fun championsAndDazn() {
        val r = run(
            "C" to "M+ Liga de Campeones 1080p *", "C" to "M+ L. de Campeones (Opción 1)", "C" to "M+ L. de Campeones 2 (Opción 1)",
            "D" to "DAZN 1 720p *", "D" to "DAZN 2 - Opción 2", "D" to "DAZN 2 1080p **", "D" to "Dazn MotoGP 720p **", "D" to "DAZN MotoGP (Opción 2)"
        )
        assertEquals(listOf("M+ L. de Campeones 1", "M+ L. de Campeones 1", "M+ L. de Campeones 2"), r.take(3).map { it.second })
        assertEquals(listOf("DAZN 1", "DAZN 2", "DAZN 2"), r.drop(3).take(3).map { it.second })
        assertEquals(1, r.drop(6).map { it.second }.distinct().size)
    }

    @Test fun singleChannelsKeepPlainName() {
        val r = run("T" to "Antena 3 - Opción 1", "T" to "Antena 3", "T" to "Teledeporte 1080p *", "T" to "Teledeporte")
        assertEquals(listOf("Antena 3", "Antena 3", "Teledeporte", "Teledeporte"), r.map { it.second })
    }

    @Test fun broadcasterAndQualitySuffixAreTheSameChannel() {
        val r = run(
            "TDT - Tele" to "La 2 TVE 1080p *", "TDT - Tele" to "La 2 TVE 1080p **", "Generalistas" to "La 2", "Generalistas" to "La 2",
            "TDT - Tele" to "La 1 TVE", "Generalistas" to "La 1", "Canarias" to "La 1 Canarias", "Generalistas" to "Cuatro HD", "TDT - Tele" to "Cuatro"
        )
        assertEquals(listOf("La 2 TVE", "La 2 TVE", "La 2 TVE", "La 2 TVE", "La 1 TVE", "La 1 TVE", "La 1 Canarias", "Cuatro HD", "Cuatro HD"), r.map { it.second })
        assertEquals(listOf("TDT - Tele", "TDT - Tele", "TDT - Tele", "TDT - Tele", "TDT - Tele", "TDT - Tele", "Canarias", "Generalistas", "Generalistas"), r.map { it.first })
    }

    @Test fun realLibraryDryRun() {
        val f = System.getenv("LIB_FILE") ?: return
        val arr = kotlinx.serialization.json.Json.parseToJsonElement(java.io.File(f).readText()) as kotlinx.serialization.json.JsonArray
        fun s(o: kotlinx.serialization.json.JsonObject, k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
        val lib = arr.map { val o = it as kotlinx.serialization.json.JsonObject; StreamItem(id = s(o, "id"), name = s(o, "name"), group = s(o, "group"), channel = s(o, "channel")) }
        val out = ChannelOrganizer.organize(lib).items
        lib.zip(out).filter { (a, b) -> a.channelName != b.channelName || a.group != b.group }
            .map { (a, b) -> "${a.channelName} [${a.group}] -> ${b.channelName} [${b.group}]" }.distinct().forEach { println("ORGREAL $it") }
        println("ORGREAL channels ${lib.channelCount()} -> ${out.channelCount()}")
    }
}
