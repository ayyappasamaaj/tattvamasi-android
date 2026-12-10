package com.ayyappasamaaj.tattvamasi.ui.home

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.ayyappasamaaj.tattvamasi.BuildConfig
import com.ayyappasamaaj.tattvamasi.ui.theme.AppColors
import com.ayyappasamaaj.tattvamasi.util.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * "Our Community Partners" at the foot of Home, as at the foot of the website's home page: the partners' logos in a
 * row that scrolls sideways, each opening the partner's website, and "See all" opening the Community partners page
 * (About > Contact's). From /community-partners/app.json (website: pages/app_partners.py; admin: Pages > Community
 * partners), so partners change without an app release; none, no strip. Kept on the phone, read again once per app
 * run. As on the iOS app (PartnersStrip in HomeView.swift).
 */
data class Partner(val name: String, val logo: String, val ratio: Float, val website: String)

/** The website's /community-partners/app.json, or null if it isn't usable (another version, or not JSON). */
fun parsePartners(json: String): List<Partner>? = runCatching {
    val root = JSONObject(json)
    if (root.optInt("version") != 1) return@runCatching null
    val list = root.getJSONArray("partners")
    (0 until list.length()).mapNotNull { list.optJSONObject(it) }.mapNotNull { p ->
        val logo = p.optString("logo").takeIf { it.startsWith("https://") } ?: return@mapNotNull null
        val website = p.optString("website").takeIf { it.startsWith("https://") || it.startsWith("http://") }.orEmpty()
        val width = p.optInt("width"); val height = p.optInt("height")
        // Shown in a box of this width to height; an unknown size gets a wide box, as most logos are
        val ratio = if (width > 0 && height > 0) (width.toFloat() / height).coerceIn(0.8f, 4f) else 2.5f
        Partner(p.optString("name"), logo, ratio, website)
    }
}.getOrNull()

object PartnersStore {
    private const val TAG = "PartnersStore"
    private const val FILE = "community-partners.json"
    private val url = BuildConfig.SITE_URL + "/community-partners/app.json"

    private val _partners = MutableStateFlow<List<Partner>>(emptyList())
    val partners: StateFlow<List<Partner>> = _partners.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var started = false

    fun start(context: Context) {
        if (started) return
        started = true
        val app = context.applicationContext
        scope.launch {
            val saved = File(app.filesDir, FILE)
            runCatching { saved.readText() }.getOrNull()?.let(::parsePartners)?.let { _partners.value = it }
            val text = runCatching { download() }.onFailure { AppLog.w(TAG, "partners: " + it.message) }.getOrNull()
            val fresh = text?.let(::parsePartners) ?: return@launch
            _partners.value = fresh
            runCatching { saved.writeText(text) }.onFailure { AppLog.w(TAG, "save: " + it.message) }
        }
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
fun PartnersStrip(partners: List<Partner>, open: (Partner) -> Unit, seeAll: () -> Unit) {
    if (partners.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Our Community Partners",
                style = MaterialTheme.typography.titleLarge,
                color = AppColors.ink,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(onClick = seeAll) { Text("See all", color = AppColors.clayDark, fontWeight = FontWeight(700)) }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(end = 4.dp)) {
            items(partners, key = { it.logo }) { partner ->
                // White behind every logo in both modes: logos are made for a light page
                Box(
                    Modifier
                        .height(72.dp)
                        .width(72.dp * partner.ratio + 20.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .then(if (partner.website.isNotEmpty()) Modifier.clickable(onClickLabel = "Open ${partner.name}'s website") { open(partner) } else Modifier)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(model = partner.logo, contentDescription = partner.name, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize())
                }
            }
        }
    }
}
