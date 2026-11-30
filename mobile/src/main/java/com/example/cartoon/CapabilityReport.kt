package com.example.cartoon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/* =====================================================================================
 * Capability discovery: after the car is connected (and parked), asks what it supports,
 * compares that with what CarToon knows, and offers to send the difference to GitHub.
 * Nothing is sent without a tap. Nothing personal is included: the VIN is cut to 10
 * characters and the adapter's Bluetooth address is never read into the report.
 * ===================================================================================== */

data class UnknownCap(val id: String, val sample: String)

data class CapabilitySnapshot(
    val vehicleId: String,
    val maskedVin: String,
    val adapterId: String,
    val elmVersion: String,
    val protocol: String,
    val ecuHeaders: List<String>,
    val bitmaps: Map<String, String>,
    val mode09: String,
    val unknown: List<UnknownCap>,
    /** Answers to a few read-only "read data by identifier" (Mode 22) requests, keyed like "7E0:22F187". */
    val mode22: Map<String, String> = emptyMap(),
    val isTest: Boolean = false,
) {
    val mode22Hits: Int get() = mode22.values.count { it.startsWith("OK") }
}

class CapabilityDiscovery(context: Context, val obd: ObdManager) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("cartoon_capability", Context.MODE_PRIVATE)

    /** Set when there is something to ask the user about. */
    var pending by mutableStateOf<CapabilitySnapshot?>(null)
        private set

    fun start(scope: CoroutineScope) {
        scope.launch {
            var handled = false
            while (true) {
                delay(4_000)
                if (obd.state != ObdManager.State.CONNECTED || obd.inDemo) {
                    handled = false
                    continue
                }
                if (handled || pending != null) continue
                val id = Vehicles.activeId(app)
                if (prefs.getBoolean("never_$id", false)) { handled = true; continue }
                if (System.currentTimeMillis() < prefs.getLong("snooze_$id", 0L)) { handled = true; continue }
                // Never while the vehicle is moving
                val speed = speedKmh()
                if (speed == null || speed > 0f) continue
                handled = true
                runCatching { discover(id) }.getOrNull()
                    ?.takeIf { it.unknown.isNotEmpty() || it.mode22Hits > 0 }?.let { pending = it }
            }
        }
    }

    private suspend fun speedKmh(): Float? {
        val r = obd.sendRaw("010D") ?: return null
        val s = r.replace(" ", "").replace("\r", "").replace("\n", "")
        val i = s.indexOf("410D")
        if (i < 0 || s.length < i + 6) return null
        return s.substring(i + 4, i + 6).toIntOrNull(16)?.toFloat()
    }

    private fun clean(r: String?): String =
        r?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() && !it.startsWith(">") }?.joinToString(" / ").orEmpty()

    private suspend fun discover(id: String): CapabilitySnapshot {
        val elm = clean(obd.sendRaw("ATI"))
        val desc = clean(obd.sendRaw("AT@1"))
        val protocol = clean(obd.sendRaw("ATDP"))

        // Headers on for a moment so we can see which control units answer, then back off again.
        val ecus = LinkedHashSet<String>()
        runCatching {
            obd.sendRaw("ATH1")
            obd.sendRaw("0100")?.lines()?.forEach { l ->
                val s = l.replace(" ", "")
                val i = s.indexOf("4100")
                if (i in 1..8) ecus += s.substring(0, i)
            }
        }
        obd.sendRaw("ATH0")

        val bitmaps = LinkedHashMap<String, String>()
        for (base in listOf("00", "20", "40", "60", "80")) {
            val r = obd.sendRaw("01$base") ?: break
            val line = r.lines().map { it.replace(" ", "") }.firstOrNull { it.contains("41$base") }
            if (line == null) { if (base == "00") break else continue }
            bitmaps["01$base"] = line.substring(line.indexOf("41$base"))
        }
        val m09 = obd.sendRaw("0900")?.lines()?.map { it.replace(" ", "") }?.firstOrNull { it.contains("4900") }
            ?.let { it.substring(it.indexOf("4900")) }.orEmpty()

        // Standard items CarToon can already decode (even if it doesn't draw them) aren't news to anyone
        val known = ObdPids.everything.map { it.key }.toSet()
        val skip = setOf("00", "01", "02", "03", "20", "40", "60", "80", "A0")
        val unknown = ArrayList<UnknownCap>()
        for (k in obd.supported.filter { it.length == 2 && it.all { c -> c in "0123456789ABCDEF" } && it !in known && it !in skip && PidTable.find(it) == null && !StatusPids.has(it) }.sorted().take(40)) {
            val r = obd.sendRaw("01$k").orEmpty().replace(" ", "")
            val i = r.indexOf("41$k")
            unknown += UnknownCap("01$k", if (i >= 0) r.substring(i + 4).take(16).chunked(2).joinToString(" ") else "(no data)")
        }
        // Mode 09 items beyond the standard set (01-0B: VIN, calibration IDs, CVN, performance tracking, ECU name)
        if (m09.length >= 12) {
            val mask = m09.substring(4, 12).toLongOrNull(16) ?: 0L
            for (bit in 0 until 32) if (mask and (1L shl (31 - bit)) != 0L) {
                val pid = bit + 1
                if (pid !in 1..0x0B && pid != 0x20) unknown += UnknownCap("09%02X".format(pid), "(not read)")
            }
        }
        val mode22 = runCatching { probeMode22() }.getOrDefault(emptyMap())
        return CapabilitySnapshot(
            vehicleId = id,
            maskedVin = GitHubReport.maskVin(obd.vin),
            adapterId = listOf(elm, desc).filter { it.isNotBlank() }.joinToString(" | "),
            elmVersion = elm,
            protocol = protocol,
            ecuHeaders = ecus.toList(),
            bitmaps = bitmaps,
            mode09 = m09,
            unknown = unknown,
            mode22 = mode22,
        )
    }

    /**
     * Read-only "read data by identifier" requests (service 22) to the engine and transmission
     * computers on CAN cars. These are standard identifiers that most manufacturers answer. The
     * answers tell us which cars speak the newer manufacturer protocol. The VIN and serial
     * identifiers are only noted as present: their contents are never kept.
     */
    private suspend fun probeMode22(): Map<String, String> {
        val dp = clean(obd.sendRaw("ATDPN")).replace("A", "").trim()
        if (dp.lastOrNull()?.let { it in "6789" } != true) return emptyMap()
        val out = LinkedHashMap<String, String>()
        try {
            for (h in listOf("7E0", "7E1")) {
                obd.sendRaw("ATSH$h")
                for (did in listOf("F190", "F187", "F189", "F18C", "F191", "F194")) {
                    val s = obd.sendRaw("22$did").orEmpty().replace(" ", "").replace("\r", "/").replace("\n", "/").trim('/')
                    out["$h:22$did"] = when {
                        s.isEmpty() -> "no answer"
                        s.contains("62$did") ->
                            if (did == "F190" || did == "F18C") "OK: present (value withheld)" else "OK: " + s.take(80)
                        else -> "NRC/other: " + (Regex("7F22[0-9A-F]{2}").find(s)?.value ?: s.take(40))
                    }
                }
            }
        } finally {
            obd.sendRaw("ATSH7DF") // back to the normal request address
        }
        return out
    }

    /** A fake snapshot so the dialog and the browser handoff can be tried without a car. */
    fun test() {
        pending = CapabilitySnapshot(
            vehicleId = "test",
            maskedVin = GitHubReport.maskVin("1GCCS14W010000000"),
            adapterId = "ELM327 v1.5 (test) | OBDII to RS232 Interpreter",
            elmVersion = "ELM327 v1.5",
            protocol = "SAE J1850 VPW",
            ecuHeaders = listOf("486B10", "486B40"),
            bitmaps = mapOf("0100" to "4100BE3EB811", "0120" to "4120801BA001", "0140" to "414044000000"),
            mode09 = "4900FC000000",
            unknown = listOf(UnknownCap("011F", "01 9C"), UnknownCap("0131", "04 D2"), UnknownCap("017A", "(test only)")),
            mode22 = mapOf("7E0:22F190" to "OK: present (value withheld)", "7E0:22F187" to "OK: (test)", "7E1:22F187" to "NRC/other: 7F2231"),
            isTest = true,
        )
    }

    fun dismissNotNow() {
        val p = pending ?: return
        if (!p.isTest) prefs.edit().putLong("snooze_${p.vehicleId}", System.currentTimeMillis() + 7L * 24 * 60 * 60 * 1000).apply()
        pending = null
    }

    fun neverAskAgain() {
        val p = pending ?: return
        if (!p.isTest) prefs.edit().putBoolean("never_${p.vehicleId}", true).apply()
        pending = null
    }

    fun sent() {
        val p = pending ?: return
        if (!p.isTest) prefs.edit().putLong("snooze_${p.vehicleId}", System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000).apply()
        pending = null
    }
}

/* ------------------------------ Report + browser handoff ------------------------------ */

object GitHubReport {
    const val LABEL = "obd-discovery"
    const val MAX_URL = 5_500

    /** First 10 characters only (year, make, model, engine), never the serial number. */
    fun maskVin(vin: String?): String {
        val v = vin?.trim().orEmpty()
        return if (v.length < 10) "(not read)" else v.take(10) + "*".repeat((v.length - 10).coerceAtLeast(0))
    }

    private fun appVersion(context: Context): String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()

    fun json(context: Context, s: CapabilitySnapshot): String = JSONObject().apply {
        put("app_version", appVersion(context))
        put("android", "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        put("adapter", s.adapterId)
        put("elm_version", s.elmVersion)
        put("protocol", s.protocol)
        put("vin_masked", s.maskedVin)
        put("ecu_headers", JSONArray(s.ecuHeaders))
        put("pid_bitmaps", JSONObject(s.bitmaps as Map<*, *>))
        put("mode09_support", s.mode09)
        put("unknown", JSONArray().apply {
            s.unknown.forEach { put(JSONObject().put("id", it.id).put("sample", it.sample)) }
        })
        if (s.mode22.isNotEmpty()) put("mode22_probe", JSONObject(s.mode22 as Map<*, *>))
        if (s.isTest) put("test_report", true)
    }.toString(2)

    private fun body(json: String, note: String) =
        "## OBD capability report\n$note\n\n```json\n$json\n```\n"

    /**
     * Opens the phone's browser on a pre-filled GitHub issue. If the text is too long for a link,
     * the full text goes to the clipboard and the issue holds a short note to paste it under.
     */
    fun openIssue(context: Context, label: String, title: String, fullBody: String, shortBody: String): Boolean {
        fun url(b: String) = "https://github.com/$GITHUB_REPO/issues/new?labels=$label" +
            "&title=" + Uri.encode(title) + "&body=" + Uri.encode(b)
        var link = url(fullBody)
        if (link.length > MAX_URL) {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("CarToon report", fullBody))
            }
            Toast.makeText(context, "Full report copied to clipboard—paste it into the GitHub issue", Toast.LENGTH_LONG).show()
            link = url(shortBody)
        }
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
    }

    /** Opens the capability report. Returns true if a browser opened. */
    fun open(context: Context, s: CapabilitySnapshot): Boolean {
        if (s.isTest) return false // test reports never reach GitHub
        val full = json(context, s)
        val title = "OBD discovery: ${s.maskedVin} (${s.unknown.size} unknown, ${s.mode22Hits} mode-22)"
        val short = "Paste the full report from your clipboard below.\n\n" +
            "Unknown PIDs: " + s.unknown.joinToString { it.id }.take(300) + "\nVIN (masked): ${s.maskedVin}\n"
        return openIssue(
            context, LABEL, title,
            body(full, "Pre-filled by CarToon. Nothing personal is included (VIN cut to 10 characters)."), short,
        )
    }

    /* ---- Connection reports (adapter or car wouldn't answer) ---- */

    const val COMPAT_LABEL = "obd-compat"

    fun connectJson(context: Context, d: ConnectDiag): String = JSONObject().apply {
        put("app_version", appVersion(context))
        put("android", "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        put("phone", "${Build.MANUFACTURER} ${Build.MODEL}")
        put("adapter_bluetooth_name", d.btName)
        put("adapter_brand_note", d.brand ?: "")
        put("adapter_answered_at_all", d.adapterAnswered)
        put("link", d.transport)
        put("open_failed", JSONArray(d.openFailed))
        put("serial_channels_tried", d.candidatesTried)
        put("ble_services", JSONArray(d.gatt))
        put("reset_reply", d.reset)
        put("ati", d.info)
        put("sti", d.stn)
        put("adapter_voltage", d.voltage)
        put("protocols_tried", JSONArray().apply {
            d.probes.forEach { (p, r) ->
                put(JSONObject().put("protocol", p).put("name", ObdManager.protocolName(p)).put("reply", r))
            }
        })
        if (d.isTest) put("test_report", true)
    }.toString(2)

    private fun connectBody(json: String) =
        "## Connection report\n" +
            "Pre-filled by CarToon. No Bluetooth address and no VIN are included. Please fill in the two lines below.\n\n" +
            "**Car (year / make / model / engine):** \n\n" +
            "**Anything else (ignition on? worked in another app?):** \n\n" +
            "```json\n$json\n```\n"

    fun connectPreview(context: Context, d: ConnectDiag): String = connectBody(connectJson(context, d))

    fun openConnect(context: Context, d: ConnectDiag): Boolean {
        if (d.isTest) return false // test reports never reach GitHub
        val title = "Connection report: ${d.btName}" + if (d.adapterAnswered) " (car not answering)" else " (adapter not answering)"
        val short = "Paste the full report from your clipboard below.\n\n" +
            "Adapter: ${d.btName}\n**Car (year / make / model / engine):** \n"
        return openIssue(context, COMPAT_LABEL, title, connectBody(connectJson(context, d)), short)
    }
}

/* ------------------------------ UI ------------------------------ */

@Composable
fun CapabilityPrompt(discovery: CapabilityDiscovery) {
    ConnectFailPrompt(discovery.obd)
    val s = discovery.pending ?: return
    val context = LocalContext.current
    var preview by remember(s) { mutableStateOf(false) }
    if (s.isTest && preview) {
        AlertDialog(
            onDismissRequest = { preview = false },
            title = { Text("Test report preview") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Test only. Nothing was sent to GitHub. This is what a real report would contain:", fontSize = 13.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(GitHubReport.json(context, s), fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            },
            confirmButton = { TextButton(onClick = { preview = false; discovery.dismissNotNow() }) { Text("Close") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = { discovery.dismissNotNow() },
        title = { Text(if (s.isTest) "Unsupported vehicle data (test)" else "Unsupported vehicle data found") },
        text = {
            Column {
                Text(
                    (if (s.unknown.isNotEmpty())
                        "Your car reports ${s.unknown.size} sensor${if (s.unknown.size == 1) "" else "s"} or feature" +
                            "${if (s.unknown.size == 1) "" else "s"} that CarToon doesn't know yet. "
                    else
                        "Your car answers some manufacturer-specific requests that CarToon doesn't use yet. ") +
                        "Want to send a technical snapshot to GitHub so support can be added in a future update?",
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Nothing is sent automatically. Your browser opens a ready-made GitHub issue you can read " +
                        "and edit first. The VIN is shortened to 10 characters and no Bluetooth address is included.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { discovery.neverAskAgain() }) { Text("Don't Ask Again for This Vehicle") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (s.isTest) preview = true
                else { GitHubReport.open(context, s); discovery.sent() }
            }) { Text(if (s.isTest) "Preview report" else "Yes, Open GitHub") }
        },
        dismissButton = { TextButton(onClick = { discovery.dismissNotNow() }) { Text("Not Now") } },
    )
}

@Composable
fun CapabilitySection(discovery: CapabilityDiscovery) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    AdvSection("Vehicle report") {
        Text(
            "After connecting in the driveway, CarToon can notice sensors it doesn't know yet and offer to " +
                "open a GitHub issue about them. You always choose first.",
            fontSize = ui.small, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Test the report (nothing is sent)", onClick = { discovery.test() })
            Pill("Test the connection report", onClick = { discovery.obd.testConnectDiag() })
        }
    }
}


/** Shown when a manual connection fails. Offers a retry and an optional report to GitHub. */
@Composable
fun ConnectFailPrompt(obd: ObdManager) {
    val d = obd.connectDiag ?: return
    val context = LocalContext.current
    var preview by remember(d) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { obd.dismissConnectDiag() },
        title = { Text(if (d.isTest) "Connection problem (test)" else if (d.adapterAnswered) "Your car didn't answer" else "Your adapter didn't answer") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (d.adapterAnswered)
                        "The adapter connected, but the car didn't reply on any of the nine standard OBD-II " +
                            "protocols. First check that the ignition is on (the engine can be off) and the " +
                            "adapter is pushed in fully. If it still fails, send a report so support for " +
                            "your car can be added."
                    else
                        "The adapter connected, but it didn't reply to standard OBD commands. Some adapters " +
                            "only work with their own app. Send a report so we can learn which adapters work.",
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Nothing is sent automatically. Your browser opens a ready-made GitHub issue you can read " +
                        "and edit first. It has the adapter's name, the phone model and the adapter's replies. " +
                        "No Bluetooth address and no VIN.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { preview = !preview }) { Text(if (preview) "Hide report" else "See what would be sent") }
                if (preview) {
                    Text(GitHubReport.connectPreview(context, d), fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
                TextButton(onClick = { obd.dismissConnectDiag() }) { Text("Not Now") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (d.isTest) { preview = true } else { GitHubReport.openConnect(context, d); obd.dismissConnectDiag() }
            }) { Text(if (d.isTest) "Preview report" else "Yes, Open GitHub") }
        },
        dismissButton = { TextButton(onClick = { if (d.isTest) obd.dismissConnectDiag() else obd.retry() }) { Text(if (d.isTest) "Close" else "Try Again") } },
    )
}
