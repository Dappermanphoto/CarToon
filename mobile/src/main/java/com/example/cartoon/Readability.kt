package com.example.cartoon

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Keeps text readable on top of a wallpaper: a dark "backdrop panel" behind the main screens, and an
 * opacity for the cards drawn on top of it. Both can be tuned (or turned off) in Settings.
 */
object PanelPrefs {
    private var prefs: android.content.SharedPreferences? = null

    @set:JvmName("assign_backdropOn") var backdropOn by mutableStateOf(true)
        private set
    @set:JvmName("assign_backdropOpacity") var backdropOpacity by mutableFloatStateOf(0.55f)
        private set
    @set:JvmName("assign_cardOpacity") var cardOpacity by mutableFloatStateOf(0.92f)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("cartoon_panels", Context.MODE_PRIVATE)
        prefs = p
        backdropOn = p.getBoolean("backdrop_on", true)
        backdropOpacity = p.getFloat("backdrop_a", 0.55f)
        cardOpacity = p.getFloat("card_a", 0.92f)
    }

    fun setBackdropOn(v: Boolean) { backdropOn = v; prefs?.edit()?.putBoolean("backdrop_on", v)?.apply() }
    fun setBackdropOpacity(v: Float) { backdropOpacity = v; prefs?.edit()?.putFloat("backdrop_a", v)?.apply() }
    fun setCardOpacity(v: Float) { cardOpacity = v; prefs?.edit()?.putFloat("card_a", v)?.apply() }
    fun reset() { setBackdropOn(true); setBackdropOpacity(0.55f); setCardOpacity(0.92f) }
}

/** A rounded dark box behind a whole screen so text on a busy wallpaper stays readable. */
fun Modifier.readableBackdrop(): Modifier {
    if (!PanelPrefs.backdropOn) return this
    val shape = RoundedCornerShape(28.dp)
    return this
        .clip(shape)
        .background(Color.Black.copy(alpha = PanelPrefs.backdropOpacity))
        .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
        .padding(horizontal = 8.dp)
}

@Composable
fun ReadabilitySection() {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    AdvSection("Readability over wallpaper") {
        Text(
            "A dark box behind each screen and see-through cards that you can tune, so text stays easy to read on a busy photo.",
            fontSize = ui.small, color = cs.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Backdrop box on", selected = PanelPrefs.backdropOn, onClick = { PanelPrefs.setBackdropOn(true) })
            Pill("Off", selected = !PanelPrefs.backdropOn, color = cs.onSurfaceVariant, onClick = { PanelPrefs.setBackdropOn(false) })
            Pill("Reset", color = cs.onSurfaceVariant, onClick = { PanelPrefs.reset() })
        }
        if (PanelPrefs.backdropOn) {
            Spacer(Modifier.height(10.dp))
            Text("Backdrop darkness  ${(PanelPrefs.backdropOpacity * 100).toInt()}%", fontSize = ui.small, color = cs.onSurfaceVariant)
            AdvSlider(PanelPrefs.backdropOpacity, 0.1f..0.95f) { PanelPrefs.setBackdropOpacity(it) }
        }
        Text("Card opacity  ${(PanelPrefs.cardOpacity * 100).toInt()}%", fontSize = ui.small, color = cs.onSurfaceVariant)
        AdvSlider(PanelPrefs.cardOpacity, 0.4f..1f) { PanelPrefs.setCardOpacity(it) }
    }
}
