package com.ayyappasamaaj.tattvamasi.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.ayyappasamaaj.tattvamasi.BuildConfig
import com.ayyappasamaaj.tattvamasi.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/**
 * The website's message bar (the gold bar under its menu: "Donate by Dec 31…", "RSVP for…") at the top of Home, the
 * same messages from /api/core/site-messages/ (website: core/api/views.py SiteMessagesAPI, pages/site_messages.py;
 * edited in the website's admin, Pages > Site messages), so they change without an app release. One at a time, moving
 * on every few seconds until the person swipes; a tap opens its link (an event the app has opens its event screen).
 * Hidden while the Live now card shows, as the website's Live now bar takes its place. Not kept on the phone: each
 * message has its own last day. As on the iOS app (SiteMessages in HomeView.swift).
 */
data class SiteMessage(val text: String, val link: String, val linkText: String)

/** /api/core/site-messages/'s messages, links made whole on [site]; null if it isn't that JSON. */
fun parseSiteMessages(json: String, site: String): List<SiteMessage>? = runCatching {
    val list = JSONObject(json).getJSONArray("messages")
    (0 until list.length()).mapNotNull { list.optJSONObject(it) }.mapNotNull { m ->
        val text = m.optString("text").trim().ifEmpty { return@mapNotNull null }
        val link = m.optString("link").trim().let { raw ->
            when {
                raw.isEmpty() -> ""
                raw.startsWith("https://") -> raw
                raw.startsWith("/") && !raw.startsWith("//") -> runCatching { URI(site).resolve(raw).toString() }.getOrDefault("")
                else -> ""  // javascript:, http:, mailto: and the like aren't followed
            }
        }
        SiteMessage(text, link, if (link.isEmpty()) "" else m.optString("link_text").trim())
    }
}.getOrNull()

object SiteMessagesStore {
    private const val TAG = "SiteMessages"
    private const val FRESH_MS = 10 * 60 * 1000L
    private val url = BuildConfig.SITE_URL + "/api/core/site-messages/"

    private val _messages = MutableStateFlow<List<SiteMessage>>(emptyList())
    val messages: StateFlow<List<SiteMessage>> = _messages.asStateFlow()
    private var readAt = 0L

    /** Read again when Home shows, at most every 10 minutes; offline, the last read stays. */
    suspend fun refresh() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (now - readAt < FRESH_MS) return@withContext
        val text = runCatching { download() }.onFailure { AppLog.w(TAG, "messages: " + it.message) }.getOrNull()
        val fresh = text?.let { parseSiteMessages(it, BuildConfig.SITE_URL) } ?: return@withContext
        readAt = now
        _messages.value = fresh
    }

    private fun download(): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 10000
        connection.readTimeout = 20000
        connection.setRequestProperty("Accept", "application/json")
        return try {
            if (connection.responseCode == 200) connection.inputStream.reader().readText() else null
        } finally {
            connection.disconnect()
        }
    }
}

private val Gold = Color(0xFFF6C445)      // the website's bar ($sm-gold), in both modes
private val GoldEdge = Color(0xFFD9A521)
private val OnGold = Color(0xFF2A2620)

@Composable
fun SiteMessagesBar(messages: List<SiteMessage>, open: (SiteMessage) -> Unit) {
    if (messages.isEmpty()) return
    val pager = rememberPagerState { messages.size }
    var swiped by remember { mutableStateOf(false) }
    LaunchedEffect(pager.isScrollInProgress) { if (pager.isScrollInProgress) swiped = true }
    LaunchedEffect(messages.size, swiped) {
        if (messages.size < 2 || swiped) return@LaunchedEffect
        while (true) {
            delay(5000)
            if (swiped) break
            pager.animateScrollToPage((pager.currentPage + 1) % messages.size)
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Gold)
            .border(1.dp, GoldEdge, RoundedCornerShape(14.dp)),
    ) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth()) { page ->
            val message = messages[page]
            val words = buildAnnotatedString {
                append(message.text)
                if (message.linkText.isNotEmpty()) {
                    append("  ")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) {
                        append(message.linkText)
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .then(if (message.link.isNotEmpty()) Modifier.clickable(onClickLabel = message.linkText.ifEmpty { "Open" }) { open(message) } else Modifier)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics { contentDescription = "${message.text}. ${message.linkText}".trimEnd(' ', '.') },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(words, style = MaterialTheme.typography.bodyMedium, color = OnGold)
            }
        }
        if (messages.size > 1) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                repeat(messages.size) { i ->
                    Box(Modifier.size(6.dp).background(if (i == pager.currentPage) OnGold else OnGold.copy(alpha = 0.3f), CircleShape))
                }
            }
        }
    }
}
