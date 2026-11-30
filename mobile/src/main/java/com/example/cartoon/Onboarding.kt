package com.example.cartoon

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/* ------------------------------ Step-by-step setup card ------------------------------ */

data class GuideLink(val label: String, val url: String)

/** A readable how-to for first-time users: numbered steps, buttons that open the right web page, copy buttons. */
@Composable
fun SetupGuide(
    title: String,
    intro: String,
    steps: List<String>,
    links: List<GuideLink>,
    copies: List<Pair<String, String>>,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ui = LocalUi.current
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, fontSize = ui.title, fontWeight = FontWeight.Bold)
        Text(intro, fontSize = ui.body, color = cs.onSurfaceVariant)
        steps.forEachIndexed { i, s ->
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier.size(26.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) { Text("${i + 1}", fontSize = ui.small, fontWeight = FontWeight.Bold, color = cs.primary) }
                Spacer(Modifier.width(10.dp))
                Text(s, fontSize = ui.body, modifier = Modifier.weight(1f))
            }
        }
        if (ui.car) {
            Text(
                "Do these steps on your phone. Open CarToon there and come back here when you're done.",
                fontSize = ui.small, color = cs.primary,
            )
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                links.forEach { l -> Pill(l.label, selected = true, onClick = { openLink(context, l.url) }) }
            }
            if (copies.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    copies.forEach { (label, value) ->
                        Pill("Copy $label", color = cs.onSurfaceVariant, onClick = { copyText(context, label, value) })
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        BigButton("Open Settings", onOpenSettings)
    }
}

private fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun copyText(context: Context, label: String, value: String) {
    runCatching {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
            .setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun SpotifySetupGuide(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) = SetupGuide(
    title = "Set up Spotify (about 3 minutes)",
    intro = "Spotify needs you to register a free app of your own. Premium is required. Nothing is shared with anyone else.",
    steps = listOf(
        "Open the Spotify developer dashboard and log in.",
        "Tap Create app. Use any name. For Redirect URI use cartoon://callback and tick Android.",
        "In the app's settings, add an Android package: name com.slowcd7.cartoon and the SHA1 shown in CarToon Settings > Spotify.",
        "Under User Management, add the email of your Spotify account.",
        "Copy the app's Client ID, paste it into CarToon Settings > Spotify, then come back here and tap Sign in.",
    ),
    links = listOf(GuideLink("Open Spotify dashboard", "https://developer.spotify.com/dashboard")),
    copies = listOf("redirect URI" to "cartoon://callback", "package name" to "com.slowcd7.cartoon"),
    onOpenSettings = onOpenSettings,
    modifier = modifier,
)

@Composable
fun YouTubeSetupGuide(onOpenSettings: () -> Unit, modifier: Modifier = Modifier) = SetupGuide(
    title = "Set up YouTube (about 3 minutes)",
    intro = "YouTube search needs a free key from Google. It allows about 100 searches a day. Keep it private.",
    steps = listOf(
        "Open Google Cloud and create a project (any name).",
        "Open the YouTube Data API v3 page and tap Enable.",
        "Open Credentials, tap Create credentials > API key, then copy the key.",
        "Paste it into CarToon Settings > YouTube, then come back here.",
    ),
    links = listOf(
        GuideLink("1. Google Cloud", "https://console.cloud.google.com/projectcreate"),
        GuideLink("2. Enable YouTube API", "https://console.cloud.google.com/apis/library/youtube.googleapis.com"),
        GuideLink("3. Create key", "https://console.cloud.google.com/apis/credentials"),
    ),
    copies = emptyList(),
    onOpenSettings = onOpenSettings,
    modifier = modifier,
)

/* ------------------------------ "Recommended for you" ------------------------------ */

/**
 * YouTube has no public "recommended for you" feed and CarToon doesn't sign in to Google. So this builds
 * suggestions from what you search for and watch in CarToon, stored only on the phone.
 */
object YtHistory {
    private const val PREFS = "cartoon_yt_history"
    private const val MAX_WATCHED = 30
    private const val MAX_SEARCHES = 10

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun watched(c: Context, v: YtVideo) {
        val list = watchedList(c).filter { it.id != v.id }.toMutableList()
        list.add(0, v)
        val arr = JSONArray()
        list.take(MAX_WATCHED).forEach {
            arr.put(JSONObject().put("id", it.id).put("t", it.title).put("c", it.channel).put("th", it.thumbnail))
        }
        prefs(c).edit().putString("watched", arr.toString()).apply()
    }

    fun searched(c: Context, q: String) {
        val list = searches(c).filter { !it.equals(q, true) }.toMutableList()
        list.add(0, q)
        prefs(c).edit().putString("searches", JSONArray(list.take(MAX_SEARCHES)).toString()).apply()
    }

    fun watchedList(c: Context): List<YtVideo> = runCatching {
        val arr = JSONArray(prefs(c).getString("watched", "[]"))
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            YtVideo(o.getString("id"), o.optString("t"), o.optString("c"), o.optString("th"))
        }
    }.getOrDefault(emptyList())

    fun searches(c: Context): List<String> = runCatching {
        val arr = JSONArray(prefs(c).getString("searches", "[]"))
        (0 until arr.length()).map { arr.getString(it) }
    }.getOrDefault(emptyList())

    fun clear(c: Context) = prefs(c).edit().clear().apply()

    /** Up to three things to look for: your latest search and the channels you watched most recently. */
    fun seeds(c: Context): List<String> {
        val out = LinkedHashSet<String>()
        searches(c).firstOrNull()?.let { out += it }
        watchedList(c).map { it.channel }.filter { it.isNotBlank() }.distinct().take(2).forEach { out += it }
        return out.take(3)
    }
}

object YtRecommend {
    /** Returns suggestions, or an empty list when there's no history yet (the screen then shows what's popular). */
    suspend fun load(c: Context, key: String): List<YtVideo> = withContext(Dispatchers.IO) {
        val seeds = YtHistory.seeds(c)
        if (seeds.isEmpty()) return@withContext emptyList()
        val seen = YtHistory.watchedList(c).map { it.id }.toSet()
        val lists = seeds.mapNotNull { YouTubeApi.search(key, it).getOrNull() }
        val out = LinkedHashMap<String, YtVideo>()
        var i = 0
        while (out.size < 24 && lists.any { i < it.size }) {
            lists.forEach { l -> l.getOrNull(i)?.takeIf { it.id !in seen }?.let { out.putIfAbsent(it.id, it) } }
            i++
        }
        out.values.toList()
    }
}
