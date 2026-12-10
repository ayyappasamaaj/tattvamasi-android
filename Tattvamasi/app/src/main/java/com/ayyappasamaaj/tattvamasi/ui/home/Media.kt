package com.ayyappasamaaj.tattvamasi.ui.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ayyappasamaaj.tattvamasi.BuildConfig
import com.ayyappasamaaj.tattvamasi.ui.openWebPage
import com.ayyappasamaaj.tattvamasi.ui.theme.AppColors
import com.ayyappasamaaj.tattvamasi.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Media: recordings of the Samaaj's live streams and older videos, by year, newest first, as the website's /videos/
 * page (website: pages/app_media.py, /videos/app.json). Opens from Home's Media tile and the top-right menu, as a page
 * over any tab (AppMenu). A video opens in the YouTube or Facebook app when installed, else the browser. Kept on the
 * phone, so the last list shows offline. As on the iOS app (MediaView.swift).
 */
data class MediaVideo(
    val title: String,
    val date: LocalDate?,
    val url: String,
    val platform: String,
    val thumbnail: String,
    val facebookUrl: String,
    val eventName: String,
    val eventUrl: String,
) {
    /** "Dec 7, 2026 · YouTube" */
    val meta: String
        get() = listOfNotNull(date?.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)), platform.ifBlank { null })
            .joinToString(" · ")
}

data class MediaYear(val year: Int, val videos: List<MediaVideo>)

private fun JSONObject.https(name: String): String = optString(name).takeIf { it.startsWith("https://") }.orEmpty()

/** The website's /videos/app.json, or null if it isn't usable (another version, or not JSON). */
fun parseMedia(json: String): List<MediaYear>? = runCatching {
    val root = JSONObject(json)
    if (root.optInt("version") != 1) return@runCatching null
    val years = root.getJSONArray("years")
    (0 until years.length()).mapNotNull { years.optJSONObject(it) }.map { y ->
        val list = y.optJSONArray("videos")
        MediaYear(
            y.optInt("year"),
            (0 until (list?.length() ?: 0)).mapNotNull { list?.optJSONObject(it) }.mapNotNull { v ->
                val url = v.https("url").ifEmpty { return@mapNotNull null }
                val event = v.optJSONObject("event")
                MediaVideo(
                    title = v.optString("title"),
                    date = runCatching { LocalDate.parse(v.optString("date")) }.getOrNull(),
                    url = url,
                    platform = v.optString("platform"),
                    thumbnail = v.https("thumbnail"),
                    facebookUrl = v.https("facebook_url"),
                    eventName = event?.optString("name").orEmpty(),
                    eventUrl = event?.https("url").orEmpty(),
                )
            },
        )
    }.filter { it.videos.isNotEmpty() }
}.getOrNull()

/** The videos, kept on the phone; read again from the website each time Media opens. */
object MediaStore {
    private const val TAG = "MediaStore"
    private const val FILE = "media.json"
    private val url = BuildConfig.SITE_URL + "/videos/app.json"

    sealed interface State {
        data object Loading : State
        data class Shown(val years: List<MediaYear>, val offline: Boolean = false) : State
        data object Failed : State
    }

    private val _state = MutableStateFlow<State>(State.Loading)
    val state: StateFlow<State> = _state.asStateFlow()

    suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        val saved = File(context.applicationContext.filesDir, FILE)
        val kept = runCatching { saved.readText() }.getOrNull()?.let(::parseMedia)
        if (_state.value !is State.Shown && kept != null) _state.value = State.Shown(kept, offline = true)
        val text = runCatching { download() }.onFailure { AppLog.w(TAG, "media: " + it.message) }.getOrNull()
        val fresh = text?.let(::parseMedia)
        when {
            fresh != null -> {
                _state.value = State.Shown(fresh)
                runCatching { saved.writeText(text) }.onFailure { AppLog.w(TAG, "save: " + it.message) }
            }
            kept == null && _state.value !is State.Shown -> _state.value = State.Failed
        }
    }

    fun retry() {
        _state.value = State.Loading
    }

    private fun download(): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10000
        connection.readTimeout = 20000
        return try {
            if (connection.responseCode == 200) connection.inputStream.reader().readText() else null
        } finally {
            connection.disconnect()
        }
    }
}

@Composable
fun MediaScreen() {
    val context = LocalContext.current
    val state by MediaStore.state.collectAsState()
    LaunchedEffect(state is MediaStore.State.Loading) { MediaStore.load(context) }
    when (val shown = state) {
        MediaStore.State.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.clay)
        }
        MediaStore.State.Failed -> Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("The videos couldn't be loaded. Check your connection and try again.",
                style = MaterialTheme.typography.bodyLarge, color = AppColors.inkSoft, textAlign = TextAlign.Center)
            Button(onClick = { MediaStore.retry() },
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.button, contentColor = AppColors.onButton)) {
                Text("Try again")
            }
        }
        is MediaStore.State.Shown -> MediaList(shown.years)
    }
}

@Composable
private fun MediaList(years: List<MediaYear>) {
    val context = LocalContext.current
    // At most 820dp wide on a tablet, centered, as the app's other pages (ReadableWidth)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        modifier = Modifier.fillMaxSize().widthIn(max = 820.dp),
    ) {
        item {
            Text(
                "Recordings of our live streams and other videos of pujas, bhajans and festivals, by year.",
                style = MaterialTheme.typography.bodyLarge,
                color = AppColors.inkSoft,
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            )
        }
        if (years.isEmpty()) {
            item {
                Text("No recordings yet. When we stream a puja or bhajans, its recording is kept here.",
                    style = MaterialTheme.typography.bodyLarge, color = AppColors.ink)
            }
        }
        years.forEach { year ->
            item(key = "year-${year.year}") {
                Text(
                    year.year.toString(),
                    style = MaterialTheme.typography.headlineSmall,
                    color = AppColors.ink,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() },
                )
            }
            items(year.videos, key = { it.url + it.date }) { video ->
                VideoCard(video, open = { openOutside(context, video.url) }, openUrl = { openWebPage(context, it) },
                    openFacebook = { openOutside(context, video.facebookUrl) })
            }
        }
    }
    }
}

@Composable
private fun VideoCard(video: MediaVideo, open: () -> Unit, openUrl: (String) -> Unit, openFacebook: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.card)
            .clickable(onClickLabel = "Play on ${video.platform.ifBlank { "the web" }}", onClick = open)
            .padding(10.dp),
    ) {
        Box(
            Modifier.width(132.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(10.dp)).background(AppColors.forest),
            contentAlignment = Alignment.Center,
        ) {
            if (video.thumbnail.isNotEmpty()) {
                AsyncImage(model = video.thumbnail, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize())
                Box(Modifier.size(34.dp).background(Color.Black.copy(alpha = 0.6f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                }
            } else {
                Text(video.platform.ifBlank { "Video" }, color = AppColors.saffron, fontWeight = FontWeight(700))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(video.title, style = MaterialTheme.typography.titleMedium, color = AppColors.ink)
            if (video.meta.isNotEmpty()) {
                Text(video.meta, style = MaterialTheme.typography.bodyMedium, color = AppColors.inkSoft)
            }
            if (video.eventName.isNotEmpty() && video.eventUrl.isNotEmpty()) {
                Text(video.eventName, style = MaterialTheme.typography.bodyMedium, color = AppColors.clayDark,
                    modifier = Modifier.clickable(onClickLabel = "Open the event") { openUrl(video.eventUrl) })
            }
            if (video.facebookUrl.isNotEmpty()) {
                Text("Also on Facebook", style = MaterialTheme.typography.bodyMedium, color = AppColors.clayDark,
                    modifier = Modifier.clickable(onClickLabel = "Open on Facebook", onClick = openFacebook))
            }
        }
    }
}
