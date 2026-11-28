package com.example.cartoon

import android.app.ActivityOptions
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.MediaStore
import android.view.Display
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Records a drive to a CSV file: one row every half second with the chosen sensors (always in metric
 * units, so any spreadsheet or log viewer reads it the same way). The file stays in the app and a copy is
 * saved to Downloads/CarToon when you stop.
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
    var files by mutableStateOf(listFiles())
        private set

    private var writer: BufferedWriter? = null
    private var current: File? = null
    private var channels: List<ObdPid> = emptyList()
    private var startedAt = 0L

    fun setEverything(v: Boolean) {
        everything = v
        prefs.edit().putBoolean("everything", v).apply()
    }

    private fun listFiles(): List<File> =
        dir.listFiles { f -> f.extension == "csv" }?.sortedByDescending { it.lastModified() }.orEmpty()

    fun start(scope: CoroutineScope) {
        scope.launch {
            while (true) {
                delay(500)
                if (recording) tick()
            }
        }
    }

    fun begin() {
        if (recording) return
        if (obd.state != ObdManager.State.CONNECTED) {
            message = "Connect to the car first."
            return
        }
        val all = ObdPids.everything.filter { it.key in obd.supported }
        val essentials = setOf("0C", "0D", "11", "04", "0B", "10", "05", "0F", "0E", "06", "07", "08", "09", "42", "ATRV", "46", "5C", "2F", "G1940", "G11A6")
        channels = if (everything) all else all.filter { it.key in essentials }
        if (channels.isEmpty()) {
            message = "No sensors available yet. Wait a moment and try again."
            return
        }
        dir.mkdirs()
        val name = "drive_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".csv"
        val f = File(dir, name)
        val w = runCatching { f.bufferedWriter() }.getOrNull() ?: run {
            message = "Couldn't create the file."
            return
        }
        w.write("time,elapsed_s," + channels.joinToString(",") { csvName(it) })
        w.newLine()
        writer = w
        current = f
        rows = 0
        seconds = 0
        channelCount = channels.size
        startedAt = SystemClock.elapsedRealtime()
        scheduler.require("rec", channels.map { it.key }.toSet())
        message = null
        recording = true
    }

    private fun csvName(p: ObdPid) = (p.name + " (" + p.unitFor(true) + ")").replace(",", " ")

    private fun tick() {
        val w = writer ?: return
        seconds = ((SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()
        if (obd.state != ObdManager.State.CONNECTED) return // skip rows while the link is down
        val elapsed = (SystemClock.elapsedRealtime() - startedAt) / 1000f
        val sb = StringBuilder()
        sb.append(SimpleDateFormat("HH:mm:ss.S", Locale.US).format(Date())).append(',').append("%.1f".format(Locale.US, elapsed))
        for (p in channels) {
            sb.append(',')
            obd.values[p.key]?.let { sb.append("%.2f".format(Locale.US, it)) }
        }
        runCatching {
            w.write(sb.toString())
            w.newLine()
            rows++
            if (rows % 10 == 0) w.flush()
        }
    }

    fun end() {
        if (!recording) return
        recording = false
        scheduler.require("rec", emptySet())
        runCatching { writer?.flush(); writer?.close() }
        writer = null
        val f = current
        current = null
        files = listFiles()
        message = if (f != null && rows > 0) {
            if (exportToDownloads(f)) "Saved ${f.name}. A copy is in Downloads/CarToon." else "Saved ${f.name}."
        } else {
            f?.delete()
            files = listFiles()
            "Nothing was recorded."
        }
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
        files = listFiles()
    }

    fun share(f: File): Boolean {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", f)
        val send = Intent(Intent.ACTION_SEND).setType("text/csv")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, f.name)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, f.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = runCatching {
            ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY).toBundle()
        }.getOrNull()
        return runCatching { app.startActivity(chooser, options) }
            .recoverCatching { app.startActivity(chooser) }
            .isSuccess
    }
}

private fun clock(s: Int) = "%d:%02d".format(s / 60, s % 60)

/* ------------------------------ Screen ------------------------------ */

@Composable
fun RecordView(recorder: DriveRecorder) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    var viewing by remember { mutableStateOf<File?>(null) }

    viewing?.let { f ->
        LogViewer(f) { viewing = null }
        return
    }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(cs.surface).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(if (recorder.recording) Color(0xFFFF5449) else cs.onSurfaceVariant))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (recorder.recording) "Recording  ${clock(recorder.seconds)}" else "Drive recorder",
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
                    Text("${recorder.rows} rows · ${recorder.channelCount} sensors · two readings a second", fontSize = ui.small, color = cs.onSurfaceVariant)
                } else {
                    Text(
                        "Saves a CSV file of your sensors while you drive. It keeps recording with the screen off and in other tabs.",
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

private class LogData(val names: List<String>, val time: FloatArray, val cols: List<FloatArray>)

private fun parseLog(f: File): LogData? = runCatching {
    val lines = f.readLines()
    if (lines.size < 3) return@runCatching null
    val header = lines[0].split(",")
    val names = header.drop(2)
    val data = lines.drop(1).map { it.split(",") }.filter { it.size >= 2 }
    val time = FloatArray(data.size) { data[it][1].toFloatOrNull() ?: 0f }
    val cols = names.indices.map { c -> FloatArray(data.size) { r -> data[r].getOrNull(c + 2)?.toFloatOrNull() ?: Float.NaN } }
    LogData(names, time, cols)
}.getOrNull()

private val VIEW_COLORS = listOf(Color(0xFFFFB547), Color(0xFF7FD4FF), Color(0xFFFF6B8A))

@Composable
private fun LogViewer(file: File, onBack: () -> Unit) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val data by produceState<LogData?>(null, file) { value = withContext(Dispatchers.IO) { parseLog(file) } }
    var picked by remember { mutableStateOf(listOf(0, 1)) }
    var cursor by remember { mutableStateOf<Float?>(null) }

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
                        Text(
                            (idx?.let { col[it].takeIf { v -> !v.isNaN() }?.let { v -> "%.1f".format(v) } } ?: "max " + (valid.maxOrNull()?.let { "%.1f".format(it) } ?: "--")),
                            fontSize = ui.body, fontWeight = FontWeight.Bold,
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
        Text("Each line is scaled to its own range. Drag to read values.", fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}
