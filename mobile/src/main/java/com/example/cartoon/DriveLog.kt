package com.example.cartoon

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Display
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.tan

/** True while CarToon is on screen. Android only lets an app read location then (CarToon never asks for "all the time" access). */
object AppVisibility {
    @Volatile var visible = false
}

private const val LOCATION_NOTE =
    "Drive logs now include where you drove. Anyone you share a log with can see the route, including where it starts and ends."

/**
 * Records a drive to a CSV file: one row every half second with the chosen sensors (always in metric
 * units, so any spreadsheet or log viewer reads it the same way). The file stays in the app and a copy is
 * saved to Downloads/CarToon when you stop.
 *
 * File layout (read by CarToon Desktop, so keep it stable):
 *   # note lines, then a blank line
 *   time,elapsed_s,<Name (unit)>...,lat,lon
 *   one row per reading; blank cell = no value yet; no rows while the adapter is disconnected.
 *
 * With "Record every drive" on, a drive starts by itself (engine running) and ends by itself (engine off,
 * adapter silent, or adapter gone for a while), and works with the screen off through [ObdService].
 */
@Stable
class DriveRecorder(context: Context, private val obd: ObdManager, private val scheduler: PollScheduler) {
    private val app = context.applicationContext
    private val dir = File(app.filesDir, "drives")
    private val prefs = app.getSharedPreferences("cartoon_recorder", Context.MODE_PRIVATE)

    var recording by mutableStateOf(false)
        private set
    var seconds by mutableIntStateOf(0)
        private set
    var rows by mutableIntStateOf(0)
        private set
    var channelCount by mutableIntStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    @set:JvmName("assign_everything") var everything by mutableStateOf(prefs.getBoolean("everything", false))
        private set
    @set:JvmName("assign_auto") var auto by mutableStateOf(prefs.getBoolean("auto", false))
        private set
    /** How many automatic drives to keep: 50, 200, or 0 for all. */
    @set:JvmName("assign_keep") var keep by mutableIntStateOf(prefs.getInt("keep", 50))
        private set
    var files by mutableStateOf(listFiles())
        private set
    var unshared by mutableIntStateOf(0)
        private set
    /** True while the current recording was started by "Record every drive". */
    var automatic by mutableStateOf(false)
        private set
    var locationGranted by mutableStateOf(hasLocationPermission())
        private set
    /** True when the phone screen should show Android's location permission prompt. */
    var askLocation by mutableStateOf(false)
        private set
    /** True when the phone screen should show the one-time "this includes where you drove" notice. */
    var locationNotice by mutableStateOf(false)
        private set
    var hasFix by mutableStateOf(false)
        private set

    private var writer: BufferedWriter? = null
    private var current: File? = null
    private var channels: List<ObdPid> = emptyList()
    private var startedAt = 0L
    private var lastRowSec = 0f

    // Automatic start / stop
    private var rpmSince = 0L
    private var zeroSince = 0L
    private var downSince = 0L
    private var lastSeenReply = 0L
    private var replyChangedAt = SystemClock.elapsedRealtime()
    private var serviceTried = false
    private var watchKeys: Set<String> = emptySet()

    // Location
    private var locListener: LocationListener? = null
    private var locManager: LocationManager? = null
    private var locRetryAt = 0L
    @Volatile private var fixLat = 0.0
    @Volatile private var fixLon = 0.0
    @Volatile private var fixAtNanos = 0L

    init {
        reload()
    }

    fun setEverything(v: Boolean) {
        everything = v
        prefs.edit().putBoolean("everything", v).apply()
    }

    fun setAuto(v: Boolean) {
        auto = v
        prefs.edit().putBoolean("auto", v).apply()
    }

    fun setKeep(n: Int) {
        keep = n
        prefs.edit().putInt("keep", n).apply()
    }

    private fun listFiles(): List<File> =
        dir.listFiles { f -> f.extension == "csv" }?.sortedByDescending { it.lastModified() }.orEmpty()

    private fun reload() {
        val list = listFiles()
        files = list
        val shared = prefs.getStringSet("shared", emptySet()).orEmpty()
        unshared = list.count { it != current && it.name !in shared }
    }

    fun start(scope: CoroutineScope) {
        scope.launch {
            while (true) {
                delay(500)
                runCatching { loop() }
            }
        }
    }

    /* ---------------------------- Main loop (every half second) ---------------------------- */

    private fun loop() {
        val now = SystemClock.elapsedRealtime()
        locationGranted = hasLocationPermission()
        if (locationGranted && !prefs.getBoolean("loc_notice", false) && AppVisibility.visible) locationNotice = true

        // How long since the adapter last answered (only counted while connected)
        if (obd.inDemo || obd.state != ObdManager.State.CONNECTED) {
            replyChangedAt = now
        } else if (obd.lastReply != lastSeenReply) {
            lastSeenReply = obd.lastReply
            replyChangedAt = now
        }

        // Which sensors to keep reading while CarToon is in the background
        val watch = if (auto && !recording) setOf("0C") else emptySet()
        if (watch != watchKeys) {
            watchKeys = watch
            scheduler.require("rec_watch", watch)
        }
        obd.backgroundPids = if (recording) channels.map { it.key }.toSet() else watch

        keepServiceRunning()
        ensureLocation()
        if (recording) {
            tick()
            if (automatic) autoStop(now)
        } else {
            autoStart(now)
        }
    }

    private fun silenceMs(now: Long): Long = if (obd.inDemo) 0L else now - replyChangedAt

    /** True while the connection service needs to stay alive for this feature. */
    val needsService: Boolean get() = recording || (auto && obd.state == ObdManager.State.CONNECTED)

    private fun keepServiceRunning() {
        if (obd.state != ObdManager.State.CONNECTED) {
            serviceTried = false
            return
        }
        if (obd.inDemo || (!auto && !recording) || serviceTried || ObdService.running) return
        serviceTried = true
        ObdService.start(app)
    }

    private fun autoStart(now: Long) {
        if (!auto || obd.inDemo || obd.state != ObdManager.State.CONNECTED) {
            rpmSince = 0
            return
        }
        val rpm = obd.values["0C"]
        if (rpm == null || rpm <= 0f || silenceMs(now) > 10_000) {
            rpmSince = 0
            return
        }
        if (rpmSince == 0L) rpmSince = now
        if (now - rpmSince >= 5_000 && begin(automatic = true)) rpmSince = 0
    }

    private fun autoStop(now: Long) {
        if (obd.state != ObdManager.State.CONNECTED) {
            // A short drop-out keeps the same file; a long one ends the drive.
            if (downSince == 0L) downSince = now
            if (now - downSince >= 120_000) finish()
            return
        }
        downSince = 0
        val rpm = obd.values["0C"]
        if (rpm != null && rpm <= 0f && silenceMs(now) < 5_000) {
            if (zeroSince == 0L) zeroSince = now
            if (now - zeroSince >= 10_000) finish()
        } else {
            zeroSince = 0
        }
        if (silenceMs(now) >= 30_000) finish()
    }

    private fun finish() {
        zeroSince = 0
        downSince = 0
        end()
    }

    /* ---------------------------- Recording ---------------------------- */

    fun begin(automatic: Boolean = false): Boolean {
        if (recording) return false
        if (obd.state != ObdManager.State.CONNECTED) {
            if (!automatic) message = "Connect to the car first."
            return false
        }
        val all = ObdPids.everything.filter { it.key in obd.supported }
        val essentials = setOf("0C", "0D", "11", "04", "0B", "10", "05", "0F", "0E", "06", "07", "08", "09", "42", "ATRV", "46", "5C", "2F", "G1940", "G11A6")
        channels = if (everything) all else all.filter { it.key in essentials }
        if (channels.isEmpty()) {
            if (!automatic) message = "No sensors available yet. Wait a moment and try again."
            return false
        }
        dir.mkdirs()
        val name = "drive_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".csv"
        val f = File(dir, name)
        val w = runCatching { f.bufferedWriter() }.getOrNull() ?: run {
            if (!automatic) message = "Couldn't create the file."
            return false
        }
        // Note lines first (never the VIN or the Bluetooth address), then a blank line, then the column row.
        w.write("# CarToon drive log: 2"); w.newLine()
        w.write("# app: " + appVersion()); w.newLine()
        w.write("# started: " + SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US).format(Date())); w.newLine()
        w.write("# vehicle: " + vehicleName()); w.newLine()
        w.write("# units: metric"); w.newLine()
        w.newLine()
        w.write("time,elapsed_s," + channels.joinToString(",") { csvName(it) } + ",lat,lon")
        w.newLine()
        writer = w
        current = f
        rows = 0
        seconds = 0
        lastRowSec = 0f
        channelCount = channels.size
        startedAt = SystemClock.elapsedRealtime()
        fixAtNanos = 0L
        hasFix = false
        zeroSince = 0
        downSince = 0
        this.automatic = automatic
        scheduler.require("rec", channels.map { it.key }.toSet())
        message = null
        recording = true
        if (!locationGranted && AppVisibility.visible && !prefs.getBoolean("loc_asked", false)) askLocation = true
        return true
    }

    private fun csvName(p: ObdPid) = (p.name + " (" + p.unitFor(true) + ")").replace(",", " ")

    private fun appVersion(): String = runCatching {
        app.packageManager.getPackageInfo(app.packageName, 0).versionName
    }.getOrNull().orEmpty().ifBlank { "unknown" }

    private fun vehicleName(): String {
        if (obd.inDemo) return obd.demoName
        val p = app.getSharedPreferences("cartoon_profile", Context.MODE_PRIVATE)
        val id = Vehicles.activeId(app)
        fun get(k: String) = p.getString(if (id == Vehicles.FIRST) k else "${id}_$k", "").orEmpty()
        return listOf(get("YEAR"), get("MAKE"), get("MODEL")).filter { it.isNotBlank() }.joinToString(" ")
            .ifBlank { "My vehicle" }.replace('\n', ' ').replace('\r', ' ')
    }

    private fun tick() {
        val w = writer ?: return
        val now = SystemClock.elapsedRealtime()
        seconds = ((now - startedAt) / 1000).toInt()
        if (obd.state != ObdManager.State.CONNECTED) return // skip rows while the link is down
        if (silenceMs(now) > 10_000) return // and while the adapter has gone quiet
        val elapsed = (now - startedAt) / 1000f
        val sb = StringBuilder()
        sb.append(SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())).append(',').append("%.1f".format(Locale.US, elapsed))
        for (p in channels) {
            sb.append(',')
            obd.values[p.key]?.let { sb.append("%.2f".format(Locale.US, it)) }
        }
        val fix = currentFix()
        hasFix = fix != null
        sb.append(',')
        if (fix != null) sb.append("%.6f".format(Locale.US, fix.first))
        sb.append(',')
        if (fix != null) sb.append("%.6f".format(Locale.US, fix.second))
        runCatching {
            w.write(sb.toString())
            w.newLine()
            rows++
            lastRowSec = elapsed
            if (rows % 10 == 0) w.flush()
        }
    }

    /** The newest position, if it is under 5 seconds old. Never (0, 0). */
    private fun currentFix(): Pair<Double, Double>? {
        val at = fixAtNanos
        if (at == 0L || SystemClock.elapsedRealtimeNanos() - at > 5_000_000_000L) return null
        val lat = fixLat
        val lon = fixLon
        if (lat.isNaN() || lon.isNaN() || (lat == 0.0 && lon == 0.0)) return null
        return lat to lon
    }

    fun end() {
        if (!recording) return
        val wasAuto = automatic
        recording = false
        automatic = false
        scheduler.require("rec", emptySet())
        obd.backgroundPids = watchKeys
        stopLocation()
        runCatching { writer?.flush(); writer?.close() }
        writer = null
        val f = current
        current = null
        val tooShort = wasAuto && lastRowSec < 60f
        if (f == null || rows == 0 || tooShort) {
            f?.delete()
            reload()
            message = if (tooShort) null else "Nothing was recorded."
            return
        }
        if (wasAuto) {
            val names = prefs.getStringSet("auto_names", emptySet()).orEmpty() + f.name
            prefs.edit().putStringSet("auto_names", names).apply()
            pruneAuto()
        }
        reload()
        message = if (wasAuto) {
            "Saved ${f.name}."
        } else if (exportToDownloads(f)) {
            "Saved ${f.name}. A copy is in Downloads/CarToon."
        } else {
            "Saved ${f.name}."
        }
        if (wasAuto) notifySaved(f)
    }

    /** Removes the oldest automatic drives past the "keep" limit. Drives you recorded yourself are never removed. */
    private fun pruneAuto() {
        if (keep <= 0) return
        val names = prefs.getStringSet("auto_names", emptySet()).orEmpty()
        val autos = listFiles().filter { it.name in names }
        autos.drop(keep).forEach { it.delete() }
        val alive = listFiles().map { it.name }.toSet()
        prefs.edit().putStringSet("auto_names", names.filter { it in alive }.toSet()).apply()
    }

    private fun exportToDownloads(f: File): Boolean = runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, f.name)
            put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/CarToon")
        }
        val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        app.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } } ?: return false
        true
    }.getOrDefault(false)

    fun exportAgain(f: File) {
        message = if (exportToDownloads(f)) "Copied ${f.name} to Downloads/CarToon." else "Couldn't copy to Downloads."
    }

    fun delete(f: File) {
        f.delete()
        reload()
    }

    /* ---------------------------- Sharing ---------------------------- */

    private fun openChooser(chooser: Intent): Boolean {
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = runCatching {
            ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
        }.getOrNull()
        return runCatching { app.startActivity(chooser, options) }
            .recoverCatching { app.startActivity(chooser) }
            .isSuccess
    }

    private fun markShared(list: List<File>) {
        val all = prefs.getStringSet("shared", emptySet()).orEmpty() + list.map { it.name }
        prefs.edit().putStringSet("shared", all).apply()
        reload()
    }

    fun share(f: File): Boolean {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, f.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val ok = openChooser(Intent.createChooser(send, f.name))
        if (ok) markShared(listOf(f))
        return ok
    }

    /** Opens the share sheet with every drive that hasn't been shared yet, then marks them shared. */
    fun shareNew() {
        val shared = prefs.getStringSet("shared", emptySet()).orEmpty()
        val list = listFiles().filter { it != current && it.name !in shared }.sortedBy { it.name }
        if (list.isEmpty()) {
            message = "No new drives to share."
            return
        }
        val uris = ArrayList<Uri>(list.map { FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", it) })
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("text/csv")
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (openChooser(Intent.createChooser(send, "Share ${list.size} drive${if (list.size == 1) "" else "s"}"))) {
            markShared(list)
            message = "Shared ${list.size} drive${if (list.size == 1) "" else "s"}."
        } else {
            message = "Couldn't open the share sheet."
        }
    }

    /** Opens the share sheet for the drive named in a "Drive saved" notification. */
    fun shareByName(name: String) {
        val f = File(dir, name)
        if (f.exists() && f.parentFile == dir) share(f)
    }

    private fun notifySaved(f: File) {
        if (Build.VERSION.SDK_INT >= 33 &&
            app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        runCatching {
            val nm = app.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel("drives", "Saved drives", NotificationManager.IMPORTANCE_LOW))
            val open = PendingIntent.getActivity(
                app, 1, Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val shareIntent = Intent(app, MainActivity::class.java).setAction(ACTION_SHARE_DRIVE)
                .putExtra("drive", f.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            val share = PendingIntent.getActivity(
                app, f.name.hashCode(), shareIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val n = NotificationCompat.Builder(app, "drives")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Drive saved")
                .setContentText(prettyName(f) + " · " + clock(lastRowSec.toInt()))
                .setContentIntent(open)
                .addAction(0, "Share", share)
                .setAutoCancel(true)
                .build()
            nm.notify(1000 + (f.name.hashCode() and 0xFFFF), n)
        }
    }

    /* ---------------------------- Location ---------------------------- */

    fun hasLocationPermission(): Boolean =
        app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            app.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    val askedLocation: Boolean get() = prefs.getBoolean("loc_asked", false)

    /** The phone screen is about to show Android's prompt (or already did): never ask by itself again. */
    fun markLocationAsked() {
        askLocation = false
        prefs.edit().putBoolean("loc_asked", true).apply()
    }

    fun dismissLocationNotice() {
        locationNotice = false
        prefs.edit().putBoolean("loc_notice", true).apply()
    }

    private fun ensureLocation() {
        val want = recording && locationGranted
        if (want && locListener == null) startLocation()
        if (!want && locListener != null) stopLocation()
    }

    @SuppressLint("MissingPermission")
    private fun startLocation() {
        val now = SystemClock.elapsedRealtime()
        if (now < locRetryAt) return
        val mgr = app.getSystemService(LocationManager::class.java) ?: return
        val l = LocationListener { loc ->
            fixLat = loc.latitude
            fixLon = loc.longitude
            fixAtNanos = loc.elapsedRealtimeNanos
        }
        val fine = app.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val providers = if (fine) listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        else listOf(LocationManager.NETWORK_PROVIDER)
        for (p in providers) {
            val ok = runCatching { mgr.requestLocationUpdates(p, 1000L, 0f, l, Looper.getMainLooper()) }.isSuccess
            if (ok) {
                locListener = l
                locManager = mgr
                return
            }
        }
        locRetryAt = now + 10_000
    }

    private fun stopLocation() {
        val l = locListener
        if (l != null) runCatching { locManager?.removeUpdates(l) }
        locListener = null
        locManager = null
        fixAtNanos = 0L
        hasFix = false
    }

    companion object {
        const val ACTION_SHARE_DRIVE = "com.slowcd7.cartoon.SHARE_DRIVE"
    }
}

/* ------------------------------ Location prompts (phone screen) ------------------------------ */

/** Asks for Android's location permission when a recording starts with CarToon on screen, and shows the one-time notice. */
@Composable
fun LocationPrompts(recorder: DriveRecorder) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(recorder.askLocation) {
        if (recorder.askLocation) {
            recorder.markLocationAsked()
            runCatching {
                launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        }
    }
    if (recorder.locationNotice) {
        AlertDialog(
            onDismissRequest = { recorder.dismissLocationNotice() },
            title = { Text("Where you drove") },
            text = { Text(LOCATION_NOTE) },
            confirmButton = { TextButton(onClick = { recorder.dismissLocationNotice() }) { Text("OK") } },
        )
    }
}

/* ------------------------------ Settings > Drive logs ------------------------------ */

@Composable
fun DriveLogSection(recorder: DriveRecorder) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val backgroundConnect = remember { ConnectionCache(context).backgroundConnect }
    var openSettingsIfDenied by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        if (res.values.none { it } && openSettingsIfDenied) {
            runCatching {
                context.startActivity(
                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    AdvSection("Drive logs") {
        AdvSwitchRow(
            "Record every drive",
            "Starts by itself when the engine is running and stops when you park. Works with the screen off. Drives under 1 minute are thrown away.",
            recorder.auto,
        ) { recorder.setAuto(it) }
        if (recorder.auto && !backgroundConnect) {
            Text(
                "To record with CarToon closed, also turn on \"Connect when I get in the car\" under OBD adapter.",
                fontSize = ui.small, color = cs.primary, modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text("Keep", fontSize = ui.body, fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Last 50", selected = recorder.keep == 50, onClick = { recorder.setKeep(50) })
            Pill("Last 200", selected = recorder.keep == 200, onClick = { recorder.setKeep(200) })
            Pill("All drives", selected = recorder.keep == 0, onClick = { recorder.setKeep(0) })
        }
        Text(
            "Applies to automatic drives. Older ones are removed when a new one is saved. Drives you record yourself are never removed. " +
                "Uses the Key sensors / Everything choice from OBD > Record.",
            fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
        if (!ui.car) {
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(
                    if (recorder.unshared > 0) "Share new drives (${recorder.unshared})" else "Share new drives",
                    selected = true,
                    onClick = { recorder.shareNew() },
                )
            }
            Text(
                "Share to a OneDrive, Google Drive or Dropbox folder. CarToon Desktop can watch that folder on your PC.",
                fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
            )
            recorder.message?.let { Text(it, fontSize = ui.small, color = cs.primary, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(14.dp))
            if (recorder.locationGranted) {
                Text("Location is on", fontSize = ui.body, fontWeight = FontWeight.SemiBold)
                Text(
                    "Each drive log gets lat and lon columns while it records. CarToon only reads location during a recording, and only while Android allows it (CarToon never asks for \"all the time\" access).",
                    fontSize = ui.small, color = cs.onSurfaceVariant,
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Turn on location", fontSize = ui.body, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Adds where you drove to each log so the drive viewer can draw a route map. Without it, logs have empty lat and lon columns.",
                            fontSize = ui.small, color = cs.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Pill("Turn on", selected = true, onClick = {
                        openSettingsIfDenied = recorder.askedLocation
                        recorder.markLocationAsked()
                        runCatching {
                            launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    })
                }
            }
        }
    }
}

private fun clock(s: Int) = "%d:%02d".format(s / 60, s % 60)

/* ------------------------------ Screen ------------------------------ */

@Composable
fun RecordView(recorder: DriveRecorder, metric: Boolean = true) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    var viewing by remember { mutableStateOf<File?>(null) }

    viewing?.let { f ->
        LogViewer(f, metric) { viewing = null }
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(cs.surface).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(if (recorder.recording) Color(0xFFFF5449) else cs.onSurfaceVariant))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (recorder.recording) "Recording  ${clock(recorder.seconds)}" + (if (recorder.automatic) "  (automatic)" else "") else "Drive recorder",
                        fontSize = ui.title, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f),
                    )
                    Pill(
                        if (recorder.recording) "Stop & save" else "Start recording",
                        selected = !recorder.recording,
                        color = if (recorder.recording) Color(0xFFFF5449) else cs.primary,
                        onClick = { if (recorder.recording) recorder.end() else recorder.begin() },
                    )
                }
                Spacer(Modifier.height(6.dp))
                if (recorder.recording) {
                    val gps = when {
                        !recorder.locationGranted -> "location off"
                        recorder.hasFix -> "GPS on"
                        else -> "waiting for GPS"
                    }
                    Text("${recorder.rows} rows · ${recorder.channelCount} sensors · two readings a second · $gps", fontSize = ui.small, color = cs.onSurfaceVariant)
                } else {
                    Text(
                        "Saves a CSV file of your sensors while you drive. It keeps recording with the screen off and in other tabs." +
                            (if (recorder.auto) " Record every drive is on, so drives also start and stop by themselves." else ""),
                        fontSize = ui.small, color = cs.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Key sensors", selected = !recorder.everything, onClick = { recorder.setEverything(false) })
                        Pill("Everything the car has", selected = recorder.everything, onClick = { recorder.setEverything(true) })
                    }
                    Text(
                        if (recorder.everything) "More columns, but each one updates a little slower."
                        else "RPM, speed, throttle, load, MAP, MAF, temperatures, fuel trims, timing, battery and more.",
                        fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
                    )
                }
                recorder.message?.let { Text(it, fontSize = ui.small, color = cs.primary, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
        item {
            Text("RECORDINGS", fontSize = ui.small, fontWeight = FontWeight.Bold, color = cs.primary, modifier = Modifier.padding(start = 6.dp, top = 4.dp))
        }
        if (recorder.files.isEmpty()) {
            item { Text("None yet.", fontSize = ui.body, color = cs.onSurfaceVariant, modifier = Modifier.padding(6.dp)) }
        }
        items(recorder.files, key = { it.name }) { f ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface).padding(14.dp)) {
                Text(prettyName(f), fontSize = ui.body, fontWeight = FontWeight.SemiBold)
                Text("${f.length() / 1024} KB · ${f.name}", fontSize = ui.small, color = cs.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("View", selected = true, onClick = { viewing = f })
                    if (!ui.car) Pill("Share", onClick = { recorder.share(f) })
                    Pill("To Downloads", color = cs.onSurfaceVariant, onClick = { recorder.exportAgain(f) })
                    Pill("Delete", color = cs.onSurfaceVariant, onClick = { recorder.delete(f) })
                }
            }
        }
        item {
            Text(
                "Open the CSV in Excel or Google Sheets for charts, or in any free datalog viewer that imports CSV. " +
                    "You can also view it right here.",
                fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(6.dp),
            )
        }
    }
}

private fun prettyName(f: File): String {
    val m = Regex("drive_(\\d{8})_(\\d{6})").find(f.name) ?: return f.name
    return runCatching {
        val d = SimpleDateFormat("yyyyMMddHHmmss", Locale.US).parse(m.groupValues[1] + m.groupValues[2])!!
        SimpleDateFormat("EEE MMM d, h:mm a", Locale.US).format(d)
    }.getOrDefault(f.name)
}

/* ------------------------------ Viewer ------------------------------ */

private class LogData(
    val names: List<String>,
    val units: List<String>,
    val time: FloatArray,
    val cols: List<FloatArray>,
    /** Per-row position; NaN where the log has none. Null when the drive has no usable GPS. */
    val lat: DoubleArray?,
    val lon: DoubleArray?,
)

/**
 * Reads a recorded drive. The file itself is always metric (the header says so, e.g. "Speed (km/h)").
 * Here the values are converted to the units chosen in Settings so the chart matches the dashboard.
 * Lines starting with # are notes and are skipped; the lat and lon columns are kept apart from the sensors.
 */
private fun parseLog(f: File, metric: Boolean): LogData? = runCatching {
    val lines = f.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
    if (lines.size < 3) return@runCatching null
    val header = lines[0].split(",").map { it.trim() }
    val latI = header.indexOf("lat")
    val lonI = header.indexOf("lon")
    val sensorCols = header.indices.filter { it >= 2 && it != latI && it != lonI }
    val data = lines.drop(1).map { it.split(",") }.filter { it.size >= 2 }
    val time = FloatArray(data.size) { data[it][1].toFloatOrNull() ?: 0f }
    val pids = ObdPids.everything.associateBy { (it.name + " (" + it.unitFor(true) + ")").replace(",", " ") }
    val names = sensorCols.map { header[it] }
    val units = ArrayList<String>()
    val cols = sensorCols.mapIndexed { k, c ->
        val pid = pids[names[k]]
        units += pid?.unitFor(metric) ?: names[k].substringAfterLast("(", "").removeSuffix(")")
        FloatArray(data.size) { r ->
            val raw = data[r].getOrNull(c)?.trim()?.toFloatOrNull() ?: Float.NaN
            if (pid == null || raw.isNaN()) raw else pid.value(raw, metric)
        }
    }
    var lat: DoubleArray? = null
    var lon: DoubleArray? = null
    if (latI >= 2 && lonI >= 2) {
        val la = DoubleArray(data.size) { data[it].getOrNull(latI)?.trim()?.toDoubleOrNull() ?: Double.NaN }
        val lo = DoubleArray(data.size) { data[it].getOrNull(lonI)?.trim()?.toDoubleOrNull() ?: Double.NaN }
        val any = la.indices.any { !la[it].isNaN() && !lo[it].isNaN() && !(la[it] == 0.0 && lo[it] == 0.0) }
        if (any) { lat = la; lon = lo }
    }
    LogData(names, units, time, cols, lat, lon)
}.getOrNull()

private val VIEW_COLORS = listOf(Color(0xFFFFB547), Color(0xFF7FD4FF), Color(0xFFFF6B8A))

@Composable
private fun LogViewer(file: File, metric: Boolean, onBack: () -> Unit) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val data by produceState<LogData?>(null, file) { value = withContext(Dispatchers.IO) { parseLog(file, metric) } }
    var picked by remember { mutableStateOf(listOf(0, 1)) }
    var cursor by remember { mutableStateOf<Float?>(null) }
    var showMap by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("‹ Back", onClick = onBack)
            Text(prettyName(file), fontSize = ui.body, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        val d = data
        if (d == null) {
            Text("Loading…", fontSize = ui.body, color = cs.onSurfaceVariant)
            return@Column
        }
        if (!ui.car) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Charts", selected = !showMap, onClick = { showMap = false })
                Pill("Map", selected = showMap, onClick = { showMap = true })
            }
            Spacer(Modifier.height(8.dp))
        }
        if (showMap && !ui.car) {
            val lat = d.lat
            val lon = d.lon
            if (lat == null || lon == null) {
                Text("No GPS in this drive", fontSize = ui.body, color = cs.onSurfaceVariant, modifier = Modifier.padding(6.dp))
            } else {
                RouteMap(lat, lon, d.time, cursor, { cursor = it }, Modifier.weight(1f).fillMaxWidth())
            }
            return@Column
        }
        Text(
            "${clock(d.time.lastOrNull()?.toInt() ?: 0)} long · ${d.time.size} readings · pick up to 3 sensors",
            fontSize = ui.small, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            d.names.forEachIndexed { i, n ->
                val on = i in picked
                Pill(n.substringBefore(" ("), selected = on, color = if (on) cs.primary else cs.onSurfaceVariant, onClick = {
                    picked = if (on) picked - i else (picked + i).takeLast(3)
                })
            }
        }
        Spacer(Modifier.height(8.dp))

        // Legend with min / max / value at the cursor
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            picked.forEachIndexed { k, i ->
                val col = d.cols[i]
                val valid = col.filter { !it.isNaN() }
                val idx = cursor?.let { (it * (col.size - 1)).toInt().coerceIn(0, col.lastIndex) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(VIEW_COLORS[k % 3]))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(d.names[i].substringBefore(" ("), fontSize = ui.small, color = cs.onSurfaceVariant, maxLines = 1)
                        val u = d.units[i].let { if (it.isBlank()) "" else " $it" }
                        Text(
                            (idx?.let { col[it].takeIf { v -> !v.isNaN() }?.let { v -> "%.1f".format(v) + u } }
                                ?: ("max " + (valid.maxOrNull()?.let { "%.1f".format(it) } ?: "--") + u)),
                            fontSize = ui.body, fontWeight = FontWeight.Bold,
                        )
                        Text(
                            valid.minOrNull()?.let { lo -> "range %.0f to %.0f".format(lo, valid.max()) } ?: "",
                            fontSize = ui.small, color = cs.onSurfaceVariant, maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cs.surface).padding(10.dp)) {
            val grid = cs.surfaceVariant
            val cursorColor = cs.onSurfaceVariant
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectDragGestures(onDragStart = { cursor = (it.x / size.width).coerceIn(0f, 1f) }) { change, _ ->
                        cursor = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
            ) {
                for (i in 0..4) drawLine(grid, Offset(0f, size.height * i / 4f), Offset(size.width, size.height * i / 4f), 1f)
                picked.forEachIndexed { k, i ->
                    val col = d.cols[i]
                    val valid = col.filter { !it.isNaN() }
                    if (valid.size < 2) return@forEachIndexed
                    val lo = valid.min()
                    var hi = valid.max()
                    if (hi - lo < 0.001f) hi = lo + 1f
                    val stepX = size.width / (col.size - 1)
                    val every = (col.size / 800).coerceAtLeast(1)
                    val path = Path()
                    var started = false
                    var j = 0
                    while (j < col.size) {
                        val v = col[j]
                        if (!v.isNaN()) {
                            val x = j * stepX
                            val y = size.height * (1f - (v - lo) / (hi - lo))
                            if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                        }
                        j += every
                    }
                    drawPath(path, VIEW_COLORS[k % 3], style = Stroke(width = 4f, cap = StrokeCap.Round))
                }
                cursor?.let { c -> drawLine(cursorColor, Offset(size.width * c, 0f), Offset(size.width * c, size.height), 2f) }
            }
        }
        Text("Each line fills the chart height, so compare the numbers, not the heights. Drag to read values. Shown in ${if (metric) "metric" else "US"} units (the file itself stays metric).", fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

/* ------------------------------ Route map ------------------------------ */

/**
 * OpenStreetMap pictures ("tiles"). Follows OSM's tile usage policy: a real User-Agent, the
 * "© OpenStreetMap contributors" credit on the map, a disk cache (7 days) and only the pictures the
 * screen needs. Nothing else is downloaded.
 */
private object OsmTiles {
    private const val UA = "CarToon/2.6.4 (Android drive log viewer; https://github.com/Dappermanphoto/CarToon)"
    private const val FRESH_MS = 7L * 24 * 3600 * 1000
    private val mem = android.util.LruCache<String, ImageBitmap>(96)
    private val failedAt = HashMap<String, Long>()
    private var cleaned = false

    fun key(z: Int, x: Int, y: Int) = "$z/$x/$y"
    fun cached(k: String): ImageBitmap? = mem.get(k)
    fun recentlyFailed(k: String): Boolean = (failedAt[k] ?: 0L).let { it != 0L && System.currentTimeMillis() - it < 60_000 }

    suspend fun load(context: Context, z: Int, x: Int, y: Int) = withContext(Dispatchers.IO) {
        val k = key(z, x, y)
        runCatching {
            val dir = File(context.cacheDir, "osm").apply { mkdirs() }
            if (!cleaned) {
                cleaned = true
                dir.listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 30L * 24 * 3600 * 1000 }?.forEach { it.delete() }
            }
            val file = File(dir, "${z}_${x}_$y.png")
            val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < FRESH_MS
            var bytes: ByteArray? = if (fresh) file.readBytes() else null
            if (bytes == null) {
                bytes = runCatching {
                    val c = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
                    c.setRequestProperty("User-Agent", UA)
                    c.connectTimeout = 8000
                    c.readTimeout = 8000
                    try {
                        if (c.responseCode == 200) c.inputStream.use { it.readBytes() } else null
                    } finally {
                        c.disconnect()
                    }
                }.getOrNull()
                if (bytes != null) runCatching { file.writeBytes(bytes) }
                else if (file.exists()) bytes = file.readBytes() // an old copy beats nothing
            }
            val bmp = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            if (bmp != null) {
                mem.put(k, bmp.asImageBitmap())
                failedAt.remove(k)
            } else {
                failedAt[k] = System.currentTimeMillis()
            }
        }.onFailure { failedAt[k] = System.currentTimeMillis() }
        Unit
    }
}

private fun mercX(lon: Double, z: Int, tile: Double) = (lon + 180.0) / 360.0 * (1 shl z) * tile

private fun mercY(lat: Double, z: Int, tile: Double): Double {
    val r = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
    return (1.0 - ln(tan(r) + 1.0 / cos(r)) / PI) / 2.0 * (1 shl z) * tile
}

private class MapView(val z: Int, val left: Double, val top: Double)

/**
 * The drive's route as a line on an OpenStreetMap background (a plain background when offline),
 * with Start and End markers and a dot at the chart's read-out position. Drag on the map or the bar
 * under it to move the dot.
 */
@Composable
private fun RouteMap(
    lat: DoubleArray,
    lon: DoubleArray,
    time: FloatArray,
    cursor: Float?,
    onCursor: (Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val density = LocalDensity.current.density.coerceIn(1f, 3f)
    val tile = 256.0 * density
    val measurer = rememberTextMeasurer()
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    var loaded by remember { mutableIntStateOf(0) }

    val idx = remember(lat, lon) {
        lat.indices.filter { !lat[it].isNaN() && !lon[it].isNaN() && !(lat[it] == 0.0 && lon[it] == 0.0) }
    }
    val view = remember(idx, mapSize) {
        if (idx.isEmpty() || mapSize.width == 0 || mapSize.height == 0) null else {
            var minLat = 90.0; var maxLat = -90.0; var minLon = 180.0; var maxLon = -180.0
            for (i in idx) {
                minLat = min(minLat, lat[i]); maxLat = max(maxLat, lat[i])
                minLon = min(minLon, lon[i]); maxLon = max(maxLon, lon[i])
            }
            val w = mapSize.width.toDouble()
            val h = mapSize.height.toDouble()
            val ex = mercX(maxLon, 0, tile) - mercX(minLon, 0, tile)
            val ey = mercY(minLat, 0, tile) - mercY(maxLat, 0, tile)
            val zx = if (ex > 1e-9) ln(w * 0.8 / ex) / ln(2.0) else 17.0
            val zy = if (ey > 1e-9) ln(h * 0.8 / ey) / ln(2.0) else 17.0
            val z = floor(min(zx, zy)).toInt().coerceIn(1, 17)
            val cx = (mercX(minLon, z, tile) + mercX(maxLon, z, tile)) / 2
            val cy = (mercY(minLat, z, tile) + mercY(maxLat, z, tile)) / 2
            MapView(z, cx - w / 2, cy - h / 2)
        }
    }
    val wanted = remember(view) {
        val v = view
        if (v == null) emptyList<Triple<Int, Int, Int>>() else {
            val n = 1 shl v.z
            val x0 = floor(v.left / tile).toInt(); val x1 = floor((v.left + mapSize.width) / tile).toInt()
            val y0 = floor(v.top / tile).toInt(); val y1 = floor((v.top + mapSize.height) / tile).toInt()
            val out = ArrayList<Triple<Int, Int, Int>>()
            for (ty in y0..y1) for (tx in x0..x1) if (tx in 0 until n && ty in 0 until n) out += Triple(v.z, tx, ty)
            out
        }
    }
    LaunchedEffect(wanted) {
        for ((z, x, y) in wanted) {
            val k = OsmTiles.key(z, x, y)
            if (OsmTiles.cached(k) == null && !OsmTiles.recentlyFailed(k)) {
                OsmTiles.load(context, z, x, y)
                loaded++
            }
        }
    }

    val bg = cs.surfaceVariant
    val routeColor = Color(0xFFFF6D00)
    Column(modifier) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg)) {
            Canvas(
                Modifier.fillMaxSize().onSizeChanged { mapSize = it }.pointerInput(idx, view) {
                    val v = view ?: return@pointerInput
                    fun nearest(p: Offset) {
                        var best = -1
                        var bestD = Double.MAX_VALUE
                        for (i in idx) {
                            val dx = mercX(lon[i], v.z, tile) - v.left - p.x
                            val dy = mercY(lat[i], v.z, tile) - v.top - p.y
                            val dd = dx * dx + dy * dy
                            if (dd < bestD) { bestD = dd; best = i }
                        }
                        if (best >= 0) onCursor(best.toFloat() / max(1, lat.size - 1))
                    }
                    detectDragGestures(onDragStart = { nearest(it) }) { change, _ -> nearest(change.position) }
                },
            ) {
                @Suppress("UNUSED_VARIABLE") val redrawWhenPictureArrives = loaded
                val v = view ?: return@Canvas
                val t = tile.roundToInt() + 1
                for ((z, x, y) in wanted) {
                    val img = OsmTiles.cached(OsmTiles.key(z, x, y)) ?: continue
                    drawImage(
                        img,
                        dstOffset = IntOffset((x * tile - v.left).roundToInt(), (y * tile - v.top).roundToInt()),
                        dstSize = IntSize(t, t),
                    )
                }
                fun pt(i: Int) = Offset((mercX(lon[i], v.z, tile) - v.left).toFloat(), (mercY(lat[i], v.z, tile) - v.top).toFloat())
                val path = Path()
                var first = true
                val step = (idx.size / 1500).coerceAtLeast(1)
                var n = 0
                for (i in idx) {
                    if (n++ % step != 0 && i != idx.last()) continue
                    val p = pt(i)
                    if (first) { path.moveTo(p.x, p.y); first = false } else path.lineTo(p.x, p.y)
                }
                drawPath(path, Color.White, style = Stroke(width = 12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, routeColor, style = Stroke(width = 7f, cap = StrokeCap.Round, join = StrokeJoin.Round))

                fun marker(i: Int, color: Color, label: String) {
                    val p = pt(i)
                    drawCircle(Color.White, 15f, p)
                    drawCircle(color, 10f, p)
                    drawText(
                        measurer, label, Offset(p.x + 18f, p.y - 34f),
                        style = TextStyle(color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Bold, background = Color(0xCCFFFFFF)),
                    )
                }
                marker(idx.first(), Color(0xFF2E7D32), "Start")
                marker(idx.last(), Color(0xFFC62828), "End")

                cursor?.let { c ->
                    val row = (c * (lat.size - 1)).toInt().coerceIn(0, lat.lastIndex)
                    val at = idx.minByOrNull { abs(it - row) } // nearest row that has a position
                    if (at != null) {
                        val p = pt(at)
                        drawCircle(Color.White, 17f, p)
                        drawCircle(Color(0xFF1E88E5), 12f, p)
                    }
                }
            }
            Text(
                "© OpenStreetMap contributors",
                fontSize = 10.sp, color = Color.Black,
                modifier = Modifier.align(Alignment.BottomEnd).background(Color(0xCCFFFFFF)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        // Scrub bar: same position as the chart's read-out
        Box(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(12.dp)).background(cs.surface)) {
            val track = cs.onSurfaceVariant
            Canvas(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    detectDragGestures(onDragStart = { onCursor((it.x / size.width).coerceIn(0f, 1f)) }) { change, _ ->
                        onCursor((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                },
            ) {
                drawLine(track, Offset(12f, this.size.height / 2), Offset(this.size.width - 12f, this.size.height / 2), 4f, StrokeCap.Round)
                cursor?.let { c -> drawCircle(routeColor, 12f, Offset(12f + (this.size.width - 24f) * c, this.size.height / 2)) }
            }
        }
        val c = cursor
        Text(
            if (c == null) "Drag on the map or the bar to move the dot."
            else clock(time.getOrNull((c * (time.size - 1)).toInt().coerceIn(0, max(0, time.lastIndex)))?.toInt() ?: 0) + " into the drive",
            fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
        )
    }
}
