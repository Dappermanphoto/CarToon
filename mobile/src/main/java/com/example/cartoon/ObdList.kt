package com.example.cartoon

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** What the sensor list shows and how, kept across launches. */
object ListPrefs {
    private var prefs: android.content.SharedPreferences? = null

    var hidden by mutableStateOf<Set<String>>(emptySet())
        private set
    var pinned by mutableStateOf<List<String>>(emptyList())
        private set
    var collapsed by mutableStateOf<Set<String>>(emptySet())
        private set
    /** 0 = automatic, otherwise the number of columns. */
    @set:JvmName("assign_columns") var columns by mutableIntStateOf(0)
        private set
    @set:JvmName("assign_compact") var compact by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("cartoon_list", Context.MODE_PRIVATE)
        prefs = p
        hidden = p.getStringSet("hidden", emptySet()).orEmpty().toSet()
        pinned = p.getString("pinned", "").orEmpty().split(",").filter { it.isNotBlank() }
        collapsed = p.getStringSet("collapsed", emptySet()).orEmpty().toSet()
        columns = p.getInt("columns", 0)
        compact = p.getBoolean("compact", false)
    }

    fun toggleHidden(key: String) {
        hidden = if (key in hidden) hidden - key else hidden + key
        prefs?.edit()?.putStringSet("hidden", hidden)?.apply()
    }

    fun togglePinned(key: String) {
        pinned = if (key in pinned) pinned - key else pinned + key
        prefs?.edit()?.putString("pinned", pinned.joinToString(","))?.apply()
    }

    fun toggleCollapsed(group: String) {
        collapsed = if (group in collapsed) collapsed - group else collapsed + group
        prefs?.edit()?.putStringSet("collapsed", collapsed)?.apply()
    }

    fun setColumns(n: Int) { columns = n; prefs?.edit()?.putInt("columns", n)?.apply() }
    fun setCompact(v: Boolean) { compact = v; prefs?.edit()?.putBoolean("compact", v)?.apply() }
    fun showAll() {
        hidden = emptySet()
        prefs?.edit()?.putStringSet("hidden", hidden)?.apply()
    }
}

private class Group(val name: String, val color: Color)

private val G_ENGINE = Group("Engine", Color(0xFFFFB547))
private val G_TEMPS = Group("Temperatures", Color(0xFFFF7A59))
private val G_FUEL = Group("Fuel & air", Color(0xFF7FD4FF))
private val G_ELEC = Group("Electrical", Color(0xFFFFE066))
private val G_EMIS = Group("Emissions & O2", Color(0xFF6EE7B7))
private val G_TRANS = Group("GM extras", Color(0xFFC4A1FF))
private val G_CUSTOM = Group("Custom", Color(0xFFFF8AD8))
private val G_OTHER = Group("Other", Color(0xFFB0B7C3))
private val GROUP_ORDER = listOf(G_ENGINE, G_TEMPS, G_FUEL, G_ELEC, G_EMIS, G_TRANS, G_CUSTOM, G_OTHER)

private fun groupOf(key: String): Group = when {
    key.startsWith("X") -> G_CUSTOM
    key.startsWith("G") -> if (key == "G1940") G_TEMPS else G_TRANS
    key in setOf("04", "0C", "0D", "11", "0E", "45", "47", "49", "4A", "4C", "5A", "61", "62", "63", "1F") -> G_ENGINE
    key in setOf("05", "0F", "46", "5C", "3C", "3D", "3E", "3F") -> G_TEMPS
    key in setOf("06", "07", "08", "09", "0A", "0B", "10", "22", "23", "2F", "33", "52", "5E", "43", "44") -> G_FUEL
    key == "42" || key == "ATRV" -> G_ELEC
    key.toIntOrNull(16)?.let { it in 0x14..0x1B || it in 0x24..0x2B || it in 0x34..0x3B || it in 0x2C..0x2E } == true -> G_EMIS
    else -> G_OTHER
}

/** The live sensor list: grouped, pinnable, hideable, with a bar showing where each value sits in its range. */
@Composable
fun SensorList(obd: ObdManager, metric: Boolean, breached: Set<String>) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    var customize by remember { mutableStateOf(false) }
    val available = remember(obd.supported) { ObdPids.everything.filter { it.key in obd.supported } }
    val hidden = ListPrefs.hidden
    val pinned = ListPrefs.pinned
    val collapsed = ListPrefs.collapsed

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Pill(if (customize) "Done" else "Customize", selected = customize, onClick = { customize = !customize })
            listOf(0 to "Auto", 1 to "1 col", 2 to "2 col", 3 to "3 col").forEach { (n, label) ->
                Pill(label, selected = ListPrefs.columns == n, color = if (ListPrefs.columns == n) cs.primary else cs.onSurfaceVariant, onClick = { ListPrefs.setColumns(n) })
            }
            Pill(if (ListPrefs.compact) "Compact" else "Roomy", color = cs.onSurfaceVariant, onClick = { ListPrefs.setCompact(!ListPrefs.compact) })
            if (hidden.isNotEmpty()) Pill("Show ${hidden.size} hidden", color = cs.onSurfaceVariant, onClick = { ListPrefs.showAll() })
        }
        if (customize) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Tap ★ to pin a sensor to the top. Tap the eye to hide it. Tap a section title to fold it.",
                fontSize = ui.small, color = cs.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val cols = when {
                ListPrefs.columns > 0 -> ListPrefs.columns
                maxWidth >= 1000.dp -> 3
                maxWidth >= 600.dp || ui.wide -> 2
                else -> 1
            }
            val shown = available.filter { customize || it.key !in hidden }
            val pinnedPids = pinned.mapNotNull { k -> shown.firstOrNull { it.key == k } }
            val rest = shown.filter { it.key !in pinned }
            val grouped = GROUP_ORDER.mapNotNull { g ->
                val items = rest.filter { groupOf(it.key) === g }
                if (items.isEmpty()) null else g to items
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(if (ListPrefs.compact) 5.dp else 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (pinnedPids.isNotEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) { Header("Pinned", Color(0xFFFFD166), pinnedPids.size, false, null) }
                    items(pinnedPids, key = { "p${it.key}" }) { SensorRow(it, obd, metric, breached, customize, ListPrefs.compact, groupOf(it.key).color) }
                }
                grouped.forEach { (g, list) ->
                    val folded = g.name in collapsed && !customize
                    item(span = { GridItemSpan(maxLineSpan) }, key = "h${g.name}") {
                        Header(g.name, g.color, list.size, folded) { ListPrefs.toggleCollapsed(g.name) }
                    }
                    if (!folded) items(list, key = { it.key }) { SensorRow(it, obd, metric, breached, customize, ListPrefs.compact, g.color) }
                }
                if (shown.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("No sensors yet. Connect to your car and they will show up here.", fontSize = ui.body, color = cs.onSurfaceVariant, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(title: String, color: Color, count: Int, folded: Boolean, onClick: (() -> Unit)?) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(title.uppercase(), fontSize = ui.small, fontWeight = FontWeight.Bold, color = color, modifier = Modifier.weight(1f))
        Text(if (onClick != null && folded) "$count  ▸" else if (onClick != null) "$count  ▾" else "$count", fontSize = ui.small, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun SensorRow(pid: ObdPid, obd: ObdManager, metric: Boolean, breached: Set<String>, customize: Boolean, compact: Boolean, accent: Color) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val raw = obd.values[pid.key]
    val alert = pid.key in breached
    val hidden = pid.key in ListPrefs.hidden
    val pinned = pid.key in ListPrefs.pinned
    val (lo, hi) = pid.rangeFor(metric)
    val fraction = if (raw == null || hi <= lo) 0f else ((pid.value(raw, metric) - lo) / (hi - lo)).coerceIn(0f, 1f)
    val bar = if (alert) AlertRed else accent

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (alert) AlertRed.copy(alpha = 0.22f).compositeOver(cs.surface) else cs.surface)
            .padding(horizontal = 14.dp, vertical = if (compact) 8.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                pid.name, fontSize = ui.small, color = if (hidden) cs.onSurfaceVariant.copy(alpha = 0.5f) else cs.onSurfaceVariant,
                maxLines = 1,
            )
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    pid.format(raw, metric),
                    fontSize = if (compact) ui.body else ui.title,
                    fontWeight = FontWeight.Black,
                    color = if (alert) AlertRed else cs.onSurface,
                    maxLines = 1,
                )
                Spacer(Modifier.width(5.dp))
                Text(pid.unitFor(metric), fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp), maxLines = 1)
            }
            Spacer(Modifier.height(5.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(cs.onSurface.copy(alpha = 0.10f))) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(fraction).clip(RoundedCornerShape(2.dp)).background(bar))
            }
        }
        if (customize) {
            Spacer(Modifier.width(8.dp))
            Pill(if (pinned) "★" else "☆", selected = pinned, onClick = { ListPrefs.togglePinned(pid.key) })
            Spacer(Modifier.width(6.dp))
            Pill(if (hidden) "Show" else "Hide", color = cs.onSurfaceVariant, onClick = { ListPrefs.toggleHidden(pid.key) })
        }
    }
}
