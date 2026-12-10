package com.ayyappasamaaj.tattvamasi.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.ayyappasamaaj.tattvamasi.ui.about.ContactPage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayyappasamaaj.tattvamasi.R
import com.ayyappasamaaj.tattvamasi.ui.AddressFooter
import com.ayyappasamaaj.tattvamasi.ui.DateBlock
import com.ayyappasamaaj.tattvamasi.ui.AppMenu
import com.ayyappasamaaj.tattvamasi.ui.Destination
import com.ayyappasamaaj.tattvamasi.ui.ReadableWidth
import com.ayyappasamaaj.tattvamasi.ui.WebPages
import com.ayyappasamaaj.tattvamasi.ui.card
import com.ayyappasamaaj.tattvamasi.ui.events.AppEvent
import com.ayyappasamaaj.tattvamasi.ui.events.EventsState
import com.ayyappasamaaj.tattvamasi.ui.openWebPage
import com.ayyappasamaaj.tattvamasi.ui.donate.DonateStore
import com.ayyappasamaaj.tattvamasi.ui.theme.AppColors

/**
 * Home: the Live now card while the Samaaj is streaming (LiveNow.kt), otherwise the website's message bar (SiteMessages.kt), today's slides from the website (HomeSlides.kt), the next event, the Sahasranama Yatra, then the app's
 * sections and Donate, then the Community Partners' logos (Partners.kt). As on the iOS app (HomeView.swift). A slide for an event the app has opens its event screen;
 * any other opens its page.
 */
@Composable
fun HomeScreen(
    events: EventsState,
    go: (Destination) -> Unit,
    openEvent: (String) -> Unit = {},
    openYatra: () -> Unit = {},
    slides: List<HomeSlide> = emptyList(),
    live: AppLive? = null,
    watchLive: () -> Unit = {},
) {
    val context = LocalContext.current
    val today = websiteToday()
    val messages by SiteMessagesStore.messages.collectAsState()
    LaunchedEffect(Unit) { SiteMessagesStore.refresh() }
    val partners by PartnersStore.partners.collectAsState()
    LaunchedEffect(Unit) { PartnersStore.start(context) }
    val shown = slides.filter { it.showingOn(today) }
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        ReadableWidth {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    "Swamiye Saranam",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AppColors.ink,
                    modifier = Modifier.semantics { heading() },
                )
                // The stream on now (Firebase /live), above everything else while it lasts; otherwise the website's
                // message bar (SiteMessages.kt), as the website's Live now bar takes the messages' place
                if (live != null) {
                    LiveCard(live, watchLive)
                } else {
                    SiteMessagesBar(messages) { message ->
                        val event = events.events.firstOrNull { it.pageUrl != null && samePage(it.pageUrl, message.link) }
                        if (event != null) openEvent(event.key) else openWebPage(context, message.link)
                    }
                }
                HomeSlides(shown) { slide ->
                    val event = events.events.firstOrNull { it.pageUrl != null && samePage(it.pageUrl, slide.link) }
                    when {
                        event != null -> openEvent(event.key)
                        slide.link.isNotEmpty() -> openWebPage(context, slide.link)
                    }
                }
                NextEvent(events, seeEvents = { go(Destination.Events) }, open = openEvent)
                // The Sahasranama Yatra: across the whole width, above the sections
                TileCard(
                    Tile("Sahasranama Yatra", "Chant the 1000 names of Sri Dharma Shastha through the 41 days of Vratam",
                        painter = painterResource(R.drawable.ic_yatra_lamp), onClick = openYatra),
                    Modifier.fillMaxWidth(),
                )
                Tiles(
                    listOf(
                        Tile("Publications", "Bhajans, shlokas and puja texts", Icons.AutoMirrored.Outlined.MenuBook) {
                            go(Destination.Publications)
                        },
                        Tile("Sabarimala", "Guide, opening dates, Vratam, Virtual Q", Icons.Outlined.Landscape) {
                            go(Destination.Sabarimala)
                        },
                        Tile("Media", "Recordings of our live streams and other videos", Icons.Outlined.VideoLibrary) {
                            AppMenu.open(AppMenu.Page.Media)  // a page over Home, as About (also in the top-right menu)
                        },
                        Tile("About us", "Who we are, our Board, contact", Icons.Outlined.Info) {
                            AppMenu.open(AppMenu.Page.About)  // a page over Home (the top-right menu's About)
                        },
                        Tile("Donate", "Support Lord Ayyappa's seva; tax-deductible", Icons.Outlined.FavoriteBorder) {
                            // In the app when the website has app giving on; otherwise Donate offers the website
                            DonateStore.open()
                        },
                    ),
                )
                // The website's partner strip (Partners.kt), above the address as on the website's home page
                PartnersStrip(
                    partners,
                    open = { openWebPage(context, it.website) },
                    seeAll = { AppMenu.openContact(ContactPage.Website("community-partners")) },
                )
                AddressFooter()
            }
        }
    }
}

@Composable
private fun NextEvent(events: EventsState, seeEvents: () -> Unit, open: (String) -> Unit) {
    val event = events.nextEvent
    when {
        event != null -> NextEventCard(event, seeEvents) { open(event.key) }
        !events.loaded -> Box(Modifier.fillMaxWidth().heightIn(min = 100.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AppColors.clay)
        }
    }
}

/** The dark green card with the next event. */
@Composable
private fun NextEventCard(event: AppEvent, seeEvents: () -> Unit, open: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClickLabel = "Event details", onClick = open)
            .background(AppColors.forest, RoundedCornerShape(18.dp))
            .padding(18.dp),
    ) {
        DateBlock(event.start, size = 64.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                "NEXT EVENT",
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, letterSpacing = 0.8.sp),
                color = AppColors.saffron,
            )
            Text(event.name, style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp), color = AppColors.onForest)
            Text(
                "${event.timeText} · ${event.shortVenue}",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                color = AppColors.onForest.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(6.dp))
            Button(
                onClick = seeEvents,
                colors = ButtonDefaults.buttonColors(containerColor = AppColors.saffron, contentColor = AppColors.forest),
            ) {
                Text("See events", fontWeight = FontWeight(700))
            }
        }
    }
}

private data class Tile(
    val title: String,
    val note: String,
    val icon: ImageVector? = null,
    val painter: Painter? = null,
    val onClick: () -> Unit,
)

/** The section tiles: two across on a phone, more on a tablet (each at least 160dp wide). */
@Composable
private fun Tiles(tiles: List<Tile>) {
    BoxWithConstraints {
        val columns = homeColumns(maxWidth.value)
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            tiles.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    // A last tile on its own takes the whole row (Donate, after Media made five)
                    val alone = row.size == 1 && columns > 1
                    row.forEach { tile -> TileCard(tile, Modifier.weight(1f)) }
                    if (!alone) repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** How many tiles fit across: 2 on a phone, up to 4 on a tablet. */
fun homeColumns(widthDp: Float): Int = (widthDp / 172f).toInt().coerceIn(2, 4)

@Composable
private fun TileCard(tile: Tile, modifier: Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .heightIn(min = 124.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = tile.onClick)
            .card(),
    ) {
        Box(
            Modifier.size(40.dp).background(AppColors.claySoft, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            tile.icon?.let { Icon(it, contentDescription = null, tint = AppColors.clay) }
            tile.painter?.let { Icon(it, contentDescription = null, tint = AppColors.clay) }
        }
        Text(tile.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), color = AppColors.ink)
        Text(tile.note, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp), color = AppColors.muted)
    }
}

/** The same page on the website, whatever the trailing slash or http/https. */
internal fun samePage(a: String, b: String): Boolean {
    fun key(url: String) = url.lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
    return key(a) == key(b)
}
