package com.frange.zigurat.presentation.main

import kotlin.test.Test

class EpgRealTest {
    @Test fun realGuides() {
        val dir = System.getenv("EPG_DIR") ?: return
        val names = java.io.File(dir, "names.txt").readLines()
        val t0 = System.currentTimeMillis()
        val gs = listOf("epg2.gz", "epg.gz").map { f ->
            java.util.zip.GZIPInputStream(java.io.File(dir, f).inputStream(), 65536).bufferedReader().use { Epg.parse(it) }
        }
        val epg = Epg.fromGuides(*gs.toTypedArray())
        println("EPGREAL parsed in ${System.currentTimeMillis() - t0} ms, channels ${gs.map { it.names.size }} programmed ${gs.map { it.slots.size }}")
        val hit = names.filter { epg.now(it) != null }
        println("EPGREAL now-matched ${hit.size}/${names.size}")
        println("EPGREAL no-now: " + names.filter { epg.now(it) == null }.take(80))
        println("EPGREAL sample: " + hit.take(8).map { it + "=" + epg.now(it)?.title })
    }
}
