package com.frange.zigurat.presentation.main

import kotlin.test.Test

class TdtRealTest {
    @Test fun real() {
        val f = System.getenv("TDT_FILE") ?: return
        val items = StreamImporter.parse(java.io.File(f).readText())
        println("TDTREAL items ${items.size} ottera15618=${items.any { it.id.endsWith("network_id=15618") }} vision6=${items.any { it.id.contains("vision6-web") }} calamocha=${items.any { it.id.contains("calamochatv") }}")
    }
}
