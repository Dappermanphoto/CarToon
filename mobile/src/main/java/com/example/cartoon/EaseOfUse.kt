package com.example.cartoon

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException

/* =====================================================================================
 * Ease-of-use helpers for new users: tab choices, "check my setup" buttons, an Android Auto
 * walkthrough, plain-English errors and a crash report offer.
 * ===================================================================================== */

/* ------------------------------ Tab choices ------------------------------ */

object TabPrefs {
    private var prefs: android.content.SharedPreferences? = null

    /** Names of tabs the user has hidden. Settings can't be hidden. */
    var hidden by mutableStateOf<Set<String>>(emptySet())
        private set

    val choices = listOf(
        "NOW_PLAYING" to "Playing", "SPOTIFY" to "Spotify", "YOUTUBE" to "YouTube", "OBD" to "OBD", "PROFILE" to "Profile",
    )

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences("cartoon_tabs", Context.MODE_PRIVATE)
        prefs = p
        hidden = p.getStringSet("hidden", emptySet())?.toSet().orEmpty()
    }

    fun isHidden(name: String) = name in hidden

    /** Shows or hides a tab. At least one tab always stays visible besides Settings. */
    fun toggle(name: String) {
        val next = if (name in hidden) hidden - name else hidden + name
        if (choices.all { it.first in next }) return
        hidden = next
        prefs?.edit()?.putStringSet("hidden", next)?.apply()
    }
}

@Composable
fun TabsSection() {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    AdvSection("Tabs") {
        Text("Tap a tab to show or hide it. Hidden tabs disappear from the menu, on the phone and in the car.", fontSize = ui.small, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TabPrefs.choices.forEach { (name, label) ->
                val shown = !TabPrefs.isHidden(name)
                Pill(label, selected = shown, color = if (shown) cs.primary else cs.onSurfaceVariant, onClick = { TabPrefs.toggle(name) })
            }
        }
    }
}

/* ------------------------------ Plain-English errors ------------------------------ */

object FriendlyErrors {
    fun youTube(t: Throwable): String {
        if (t is UnknownHostException || t is SocketTimeoutException || t is ConnectException) {
            return "No internet connection. Check your signal and try again."
        }
        return when (Regex("error (\\d+)").find(t.message.orEmpty())?.groupValues?.get(1)) {
            "400" -> "Google doesn't recognise your YouTube key. Open Settings > Check your setup to test it, and re-copy it with no spaces."
            "403" -> "YouTube said no. Either the YouTube Data API isn't turned on for your key, or today's free searches are used up (they reset at midnight Pacific time). Settings > Check your setup can tell which."
            "429" -> "Too many searches in a short time. Wait a minute and try again."
            else -> "Search didn't work. Check your connection and try again."
        }
    }

    fun spotifySignIn(code: String?): String {
        val c = code.orEmpty()
        val msg = when {
            c.contains("INVALID_CLIENT", true) -> "Spotify doesn't recognise that Client ID. Re-copy it from the Spotify dashboard."
            c.contains("redirect", true) -> "The Redirect URI in the Spotify dashboard must be exactly cartoon://callback."
            c.contains("UNAVAILABLE", true) -> "Spotify's sign-in isn't available. Make sure the Spotify app is installed and up to date."
            else -> "Spotify sign-in didn't work. Check the Client ID, package name and SHA1 in the dashboard, and that your email is under User Management."
        }
        return if (c.isBlank()) msg else "$msg\n\n(Spotify code: $c)"
    }
}

/* ------------------------------ Check my setup ------------------------------ */

private suspend fun testYouTubeKey(key: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    if (key.isBlank()) return@withContext false to "Paste your YouTube key into the YouTube box first."
    try {
        val url = URL(
            "https://www.googleapis.com/youtube/v3/videos?part=id&chart=mostPopular&maxResults=1&key=" +
                URLEncoder.encode(key.trim(), "UTF-8")
        )
        val conn = url.openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            if (conn.responseCode in 200..299) return@withContext true to "Your YouTube key works."
            val body = (conn.errorStream ?: conn.inputStream).bufferedReader().use { it.readText() }
            val reason = runCatching {
                JSONObject(body).optJSONObject("error")?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason")
            }.getOrNull().orEmpty()
            false to when {
                reason == "keyInvalid" -> "Google doesn't recognise that key. Re-copy it from the Credentials page with no spaces."
                reason == "accessNotConfigured" || body.contains("has not been used", true) || body.contains("disabled", true) ->
                    "The key is fine, but YouTube Data API v3 isn't turned on. Open the Enable page from the YouTube tab guide and tap Enable."
                reason == "quotaExceeded" || reason == "dailyLimitExceeded" ->
                    "The key works, but today's free searches are used up. They reset at midnight Pacific time."
                body.contains("restrict", true) || body.contains("blocked", true) ->
                    "The key is restricted to something else. In Google Cloud, set restrictions to None or allow YouTube Data API v3."
                else -> "Google refused the key (error ${conn.responseCode})."
            }
        } finally {
            conn.disconnect()
        }
    } catch (e: Exception) {
        false to if (e is UnknownHostException || e is SocketTimeoutException || e is ConnectException)
            "No internet connection, so I couldn't test it." else "Couldn't test the key. Try again."
    }
}

@Composable
fun SetupCheckSection(settings: AppSettings, spotify: SpotifyController) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    var yt by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var ytBusy by remember { mutableStateOf(false) }
    var sp by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    val ok = Color(0xFF4CAF50)

    AdvSection("Check your setup") {
        Text("Not sure if you set things up right? Tap a button and it tells you what's missing.", fontSize = ui.small, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(if (ytBusy) "Testing…" else "Test YouTube key", selected = true, onClick = {
                if (!ytBusy) {
                    ytBusy = true
                    scope.launch { yt = testYouTubeKey(settings.youtubeKey); ytBusy = false }
                }
            })
            Pill("Test Spotify setup", selected = true, onClick = {
                val id = settings.spotifyClientId.trim()
                sp = when {
                    !spotify.installed -> false to "The Spotify app isn't installed on this phone."
                    id.isEmpty() -> false to "No Client ID yet. Paste it into the Spotify box."
                    !Regex("[0-9a-fA-F]{32}").matches(id) -> false to "That doesn't look like a Client ID. It should be 32 letters and numbers."
                    !spotify.signedIn -> true to "Client ID looks right. Now open the Spotify tab and tap Sign in."
                    else -> true to "Signed in to Spotify. If playback fails, open the Spotify app once and start a song."
                }
            })
        }
        yt?.let { (good, msg) -> Text(msg, fontSize = ui.small, color = if (good) ok else cs.error, modifier = Modifier.padding(top = 8.dp)) }
        sp?.let { (good, msg) -> Text(msg, fontSize = ui.small, color = if (good) ok else cs.error, modifier = Modifier.padding(top = 6.dp)) }
    }
}

/* ------------------------------ Android Auto walkthrough ------------------------------ */

@Composable
fun AndroidAutoHelpSection() {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    AdvSection("Show CarToon in Android Auto") {
        Text("Android Auto hides apps from outside the Play Store until you allow it. One time only:", fontSize = ui.small, color = cs.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        listOf(
            "Open Android Auto's settings (button below).",
            "Scroll to the bottom and tap Additional settings in the app.",
            "Tap Version about 10 times until it says developer mode is on.",
            "Tap the ⋮ menu at the top right > Developer settings, and tick Unknown sources.",
            "Unplug and reconnect your phone to the car. CarToon appears in the app list.",
        ).forEachIndexed { i, s -> Text("${i + 1}. $s", fontSize = ui.body, modifier = Modifier.padding(bottom = 4.dp)) }
        Spacer(Modifier.height(6.dp))
        Pill("Open Android Auto settings", selected = true, onClick = {
            val opened = runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:com.google.android.projection.gearhead"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.isSuccess
            if (!opened) runCatching {
                context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        })
        Text("If the car says an update turned it off, repeat step 4.", fontSize = ui.small, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
    }
}

/* ------------------------------ Crash report offer ------------------------------ */

object CrashReporter {
    private const val PREFS = "cartoon_crash"

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString("trace", scrub(Log.getStackTraceString(error)).take(2500))
                    .putLong("time", System.currentTimeMillis())
                    .commit()
            }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("trace", null)?.takeIf { it.isNotBlank() }

    fun clear(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()

    /** Removes anything that could identify a person or car: Bluetooth addresses and full VINs. */
    fun scrub(s: String): String = s
        .replace(Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}"), "XX:XX:XX:XX:XX:XX")
        .replace(Regex("\\b[A-HJ-NPR-Z0-9]{17}\\b")) { it.value.take(10) + "*******" }

    fun uri(context: Context, trace: String): Uri {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
        var t = trace.take(1500)
        fun build(tr: String): Uri {
            val body = "**What were you doing when it closed?**\n\n\n\n---\n_Added automatically:_\n" +
                "CarToon V$version\nAndroid ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT})\n" +
                "Device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n\n```\n$tr\n```"
            return Uri.parse(
                "https://github.com/$GITHUB_REPO/issues/new?labels=crash" +
                    "&title=" + Uri.encode("Crash: ") + "&body=" + Uri.encode(body)
            )
        }
        var u = build(t)
        while (u.toString().length > 5500 && t.length > 200) { t = t.take(t.length - 300); u = build(t) }
        return u
    }
}

@Composable
fun CrashPrompt() {
    val context = LocalContext.current
    var trace by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        delay(6_000)
        trace = CrashReporter.pending(context)
    }
    val t = trace ?: return
    AlertDialog(
        onDismissRequest = { CrashReporter.clear(context); trace = null },
        title = { Text("CarToon had a problem") },
        text = {
            Column {
                Text("It closed unexpectedly last time. Want to send a report so it can be fixed?")
                Spacer(Modifier.height(8.dp))
                Text(
                    "Your browser opens a GitHub page you can read and edit first. Nothing is sent until you submit it, " +
                        "and any VIN or Bluetooth address is hidden.",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, CrashReporter.uri(context, t)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                CrashReporter.clear(context)
                trace = null
            }) { Text("Send report") }
        },
        dismissButton = { TextButton(onClick = { CrashReporter.clear(context); trace = null }) { Text("No thanks") } },
    )
}
