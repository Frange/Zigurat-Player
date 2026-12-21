package com.frange.zigurat.presentation.main

import java.io.File
import org.junit.Test

/** No-op unless EVENTS_FILE points at a saved events page. */
class EventPageRealTest {
    @Test
    fun dryRun() {
        val f = System.getenv("EVENTS_FILE")?.let { File(it) }?.takeIf { it.exists() } ?: return
        val items = StreamImporter.parse(f.readText())
        println("EVENTS links=${items.size} channels=${items.map { it.channelName }.distinct().size}")
        items.take(6).forEach { println("EVENTS ${it.channel} | ${it.name}") }
    }
}
