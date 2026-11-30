package com.example.cartoon

import android.net.Uri

/**
 * Adapters that are reported to work best (or only) with their own app. CarToon still TRIES them
 * the standard way first; this note only shows if the adapter then doesn't answer.
 * Detected by the Bluetooth name; the link goes to the right app on Google Play.
 */
class UnsupportedAdapter(val brand: String, val appName: String, private val appPackage: String) {
    val storeUri: Uri get() = Uri.parse("https://play.google.com/store/apps/details?id=$appPackage")
    val message: String
        get() = "$brand didn't answer like a standard OBD adapter. Some $brand models only work with " +
            "their own app. CarToon tried the standard way first."
}

object AdapterBrands {
    private val EXPERIMENTAL = listOf(
        Triple("bluedriver", "BlueDriver", UnsupportedAdapter("BlueDriver", "BlueDriver OBD2 Scan Tool", "com.lemurmonitors.bluedriver")),
        Triple("fixd", "FIXD", UnsupportedAdapter("FIXD", "FIXD OBD2 Scanner", "com.fixdapp.two")),
        Triple("carista", "Carista", UnsupportedAdapter("Carista", "Carista OBD2", "com.prizmos.carista")),
    )

    /** A brand that may be locked to its own app. Never blocks a connection attempt. */
    fun detect(bluetoothName: String?): UnsupportedAdapter? {
        val n = bluetoothName?.lowercase().orEmpty()
        if (n.isEmpty()) return null
        return EXPERIMENTAL.firstOrNull { n.contains(it.first) }?.third
    }

    /** Hides anything in the name that looks like part of a hardware address (for reports). */
    fun maskName(name: String?): String =
        (name ?: "(no name)").replace(Regex("[0-9A-Fa-f]{4,}"), "****").take(40)

    private val NAMES = listOf(
        "obd", "elm", "vlink", "v-link", "vgate", "icar", "bafx", "veepeak", "konnwei", "scan", "ios-vlink",
        "carista", "kiwi", "viecar", "lelink", "tonwon", "foseal", "nexas", "panlong", "obdlink",
        "ezobd", "ecolink", "fixd", "bluedriver",
    )

    /** Bonded Bluetooth Classic devices worth listing as possible OBD adapters. */
    fun looksLikeObd(name: String?): Boolean {
        val n = name?.lowercase().orEmpty()
        return NAMES.any { n.contains(it) }
    }
}
