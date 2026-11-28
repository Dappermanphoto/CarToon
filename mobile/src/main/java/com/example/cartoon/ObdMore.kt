package com.example.cartoon

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Calibration settings that adjust what the OBD port reports. */
object CalPrefs {
    private var prefs: android.content.SharedPreferences? = null

    /** Added to the adapter's voltage reading so it matches a multimeter on the battery. */
    @set:JvmName("assign_voltageOffset")
    var voltageOffset by mutableFloatStateOf(0f)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("cartoon_cal", Context.MODE_PRIVATE)
        prefs = p
        voltageOffset = p.getFloat("volt_offset", 0f)
    }

    fun setVoltageOffset(v: Float) {
        val r = Math.round(v * 10f) / 10f
        voltageOffset = r
        prefs?.edit()?.putFloat("volt_offset", r)?.apply()
    }
}

@Composable
fun CalibrationSection() {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    AdvSection("Voltage calibration") {
        Text(
            "Adapters often read a little low. Measure the battery with a meter, then set the offset so the app matches it.",
            fontSize = ui.small, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        val o = CalPrefs.voltageOffset
        Text("Offset  " + (if (o >= 0) "+" else "") + "%.1f V".format(o), fontSize = ui.body)
        AdvSlider(o, -2f..2f) { CalPrefs.setVoltageOffset(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("+0.1", onClick = { CalPrefs.setVoltageOffset(CalPrefs.voltageOffset + 0.1f) })
            Pill("-0.1", onClick = { CalPrefs.setVoltageOffset(CalPrefs.voltageOffset - 0.1f) })
            Pill("Reset", color = cs.onSurfaceVariant, onClick = { CalPrefs.setVoltageOffset(0f) })
        }
    }
}
