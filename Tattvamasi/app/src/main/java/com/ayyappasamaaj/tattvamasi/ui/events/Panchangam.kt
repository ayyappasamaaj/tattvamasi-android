package com.ayyappasamaaj.tattvamasi.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ayyappasamaaj.tattvamasi.ui.card
import com.ayyappasamaaj.tattvamasi.ui.theme.AppColors
import com.ayyappasamaaj.tattvamasi.util.AppLog
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.time.LocalDate

/**
 * A day's panchangam, as the website publishes it at Firebase `/panchangam/<YYYY-MM-DD>` (website
 * panchangam/summary.py; Pacific time, for the Bay Area, from SVCC Fremont's calendar). Thithi and nakshatram come as
 * ready-made text ("Dashami until 24:54, then Ekaadashi from 24:55"), in 30-hour time (a day runs 06:00 to 06:00).
 */
data class AppPanchangam(
    val date: String,
    val vasaram: String,
    val varsham: String,
    val ayanam: String,
    val rithuSolar: String,
    val rithuLunar: String,
    val masamSolar: String,
    val masamLunar: String,
    val paksham: String,
    val thithi: String,
    val nakshatram: String,
    val rahuKalam: String,      // "10:59 – 12:11", or ""
    val yamaGandam: String,
) {
    /** The rows the website's panel shows, in its order, leaving out empty ones. */
    val rows: List<Pair<String, String>>
        get() = listOf(
            "Varsham" to varsham,
            "Ayanam" to ayanam,
            "Rithu" to both(rithuSolar, rithuLunar),
            "Masam" to both(masamSolar, masamLunar),
            "Paksham" to paksham,
            "Thithi" to thithi,
            "Nakshatram" to nakshatram,
            "Vasaram" to vasaram,
            "Rahu kalam" to rahuKalam,
            "Yama Gandam" to yamaGandam,
        ).filter { it.second.isNotEmpty() }
}

const val PANCHANGAM_NOTE = "Pacific time, for the San Francisco Bay Area. Times after 24:00 are early the next " +
    "morning (25:30 is 1:30 AM); each thithi and nakshatram starts a minute after the one before ends."

/** One value when the solar and lunar ones are the same, else both (as on the website). */
private fun both(solar: String, lunar: String): String = when {
    solar == lunar || lunar.isEmpty() -> solar
    solar.isEmpty() -> lunar
    else -> "$solar (solar), $lunar (lunar)"
}

/** `/panchangam/<date>`'s value as an [AppPanchangam], or null when the day has none. */
fun parsePanchangam(value: Any?): AppPanchangam? {
    val map = value as? Map<*, *> ?: return null
    fun text(key: String) = (map[key] as? String).orEmpty().trim()
    fun span(key: String): String {
        val times = map[key] as? Map<*, *> ?: return ""
        val start = (times["start"] as? String).orEmpty().trim()
        val end = (times["end"] as? String).orEmpty().trim()
        return if (start.isEmpty() || end.isEmpty()) "" else "$start – $end"
    }
    val date = text("date")
    if (date.isEmpty() || (text("thithiText").isEmpty() && text("nakshatramText").isEmpty())) return null
    return AppPanchangam(
        date = date,
        vasaram = text("vasaram"),
        varsham = text("varsham"),
        ayanam = text("ayanam"),
        rithuSolar = text("rithuSolar"),
        rithuLunar = text("rithuLunar"),
        masamSolar = text("masamSolar"),
        masamLunar = text("masamLunar"),
        paksham = text("paksham"),
        thithi = text("thithiText"),
        nakshatram = text("nakshatramText"),
        rahuKalam = span("rahuKalam"),
        yamaGandam = span("yamaGandam"),
    )
}

/** Days read from Firebase this run of the app: a day maps to its panchangam, or null when it has none. */
object PanchangamStore {
    private val _days = mutableStateOf<Map<LocalDate, AppPanchangam?>>(emptyMap())
    val days: State<Map<LocalDate, AppPanchangam?>> = _days
    private val asked = mutableSetOf<LocalDate>()

    fun load(day: LocalDate) {
        if (!asked.add(day)) return
        FirebaseDatabase.getInstance().getReference("panchangam").child(day.toString())
            .addListenerForSingleValueEvent(object : ValueEventListener {
                override fun onDataChange(snapshot: DataSnapshot) {
                    _days.value = _days.value + (day to parsePanchangam(snapshot.value))
                }

                override fun onCancelled(error: DatabaseError) {
                    AppLog.w("PanchangamStore", "$day: " + error.message)
                    asked.remove(day)  // asked again next time the day is chosen
                }
            })
    }
}

/**
 * The chosen day's panchangam under its items: a "Panchangam" row that opens the website's rows and note (as the
 * Panchangam button under the chosen day on the website's phone calendar). Nothing shows for a day without one.
 */
@Composable
fun PanchangamCard(day: LocalDate, open: Boolean, toggle: () -> Unit) {
    LaunchedEffect(day) { PanchangamStore.load(day) }
    val panchangam = PanchangamStore.days.value[day] ?: return
    Column(Modifier.fillMaxWidth().card(padding = 0.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = toggle)
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .semantics(mergeDescendants = true) {
                    contentDescription = "Panchangam"
                    stateDescription = if (open) "Shown" else "Hidden"
                },
        ) {
            Text("Panchangam", style = MaterialTheme.typography.titleMedium, color = AppColors.ink,
                modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, null,
                tint = AppColors.inkSoft)
        }
        if (open) {
            HorizontalDivider(color = AppColors.line)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                panchangam.rows.forEach { (name, value) ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight(600),
                            color = AppColors.ink, modifier = Modifier.width(112.dp))
                        Text(value, style = MaterialTheme.typography.bodyMedium, color = AppColors.inkSoft,
                            modifier = Modifier.weight(1f))
                    }
                }
                Text(PANCHANGAM_NOTE, style = MaterialTheme.typography.bodySmall, color = AppColors.muted,
                    modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}
