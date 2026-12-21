package com.frange.zigurat.presentation.main

object AppInfo {
    /** Keep in sync with the release tag (without the leading "v"). */
    const val VERSION = "0.9.814"
    const val REPO = "Frange/Zigurat-Player"
}

internal val IsAndroid: Boolean =
    System.getProperty("java.vm.name").orEmpty().contains("Dalvik", true) ||
        System.getProperty("java.vendor").orEmpty().contains("Android", true)
