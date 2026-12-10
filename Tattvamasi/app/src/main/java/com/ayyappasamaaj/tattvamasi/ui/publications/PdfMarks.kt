package com.ayyappasamaaj.tattvamasi.ui.publications

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ayyappasamaaj.tattvamasi.ui.account.AccountApi
import com.ayyappasamaaj.tattvamasi.ui.account.AccountStore
import com.ayyappasamaaj.tattvamasi.ui.openWebPage
import com.ayyappasamaaj.tattvamasi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Marking mistakes on a publication PDF from the reader, for staff who can edit PDFs on the website (website:
 * bhajans/pdf_corrections_api.py, docs/publication-docs.md "Marking mistakes from the PDF window"). As in the website's
 * PDF window: Mark a mistake, tap the mistake, say what's wrong, Save. The website keeps the mark (with a picture of
 * the spot) and comments on the PDF's Google Doc; its open marks show as rings on the pages, and a ring's Fixed or
 * Remove closes it. /api/core/user-info/ says who may ("can_mark_pdfs"). As on the iOS app (PDFMarks.swift).
 */
data class PdfMark(
    val id: Int,
    val page: Int,
    val x: Float,
    val y: Float,
    val word: String,
    val note: String,
    val by: String,
    val at: String,
    val docUrl: String,
    val docProblem: String,
    val onThisFile: Boolean,
)

/** A tap on a page while marking: where (page from 1, x and y 0-1 from the top left), the words the PDF has there
 *  (Android 15 and later; empty before) and a picture of the spot (PNG). */
class MarkDraft(val page: Int, val x: Float, val y: Float, val word: String, val line: String, val picture: ByteArray?)

fun parseCanMark(body: String): Boolean = runCatching { JSONObject(body).optBoolean("can_mark_pdfs") }.getOrDefault(false)

fun parseMark(o: JSONObject) = PdfMark(
    id = o.optInt("id"),
    page = o.optInt("page", 1),
    x = o.optDouble("x", 0.0).toFloat(),
    y = o.optDouble("y", 0.0).toFloat(),
    word = o.optString("word"),
    note = o.optString("note"),
    by = o.optString("by"),
    at = o.optString("at"),
    docUrl = o.optString("doc_url"),
    docProblem = o.optString("doc_problem"),
    onThisFile = o.optBoolean("on_this_file", true),
)

fun parseMarks(body: String): List<PdfMark> = runCatching {
    val list = JSONObject(body).getJSONArray("corrections")
    (0 until list.length()).map { parseMark(list.getJSONObject(it)) }
}.getOrDefault(emptyList())

/** The website's message for a refused request ("Say what's wrong ..."), or null. */
fun parseMarkError(body: String): String? = runCatching { JSONObject(body).optString("error").ifBlank { null } }.getOrNull()

/** What a saved mark's message says: the Doc comment made, or why there isn't one. */
fun savedMessage(mark: PdfMark): String =
    if (mark.docUrl.isNotBlank()) "Saved, and added as a comment on the Google Doc." else "Saved. ${mark.docProblem}".trim()

object PdfMarks {
    private const val API = "/api/bhajans/pdf-corrections/"
    private val _canMark = MutableStateFlow(false)
    val canMark: StateFlow<Boolean> = _canMark
    private var checkedFor: String? = null

    sealed interface Saved {
        data class Done(val mark: PdfMark) : Saved
        data class Failed(val message: String) : Saved
    }

    /** Asks the website once per sign-in whether this person may mark mistakes. */
    suspend fun refresh() {
        val token = AccountStore.sessionToken
        if (token == null) {
            _canMark.value = false
            checkedFor = null
            return
        }
        if (token == checkedFor) return
        val reply = AccountApi.call("GET", "/api/core/user-info/", token)
        if (reply.code == 200) {
            _canMark.value = parseCanMark(reply.body)
            checkedFor = token
        }
    }

    suspend fun list(pdfId: Int): List<PdfMark> {
        val token = AccountStore.sessionToken ?: return emptyList()
        val reply = AccountApi.call("GET", "${API}pdf/$pdfId/", token)
        if (reply.code == 401) AccountStore.ended()
        return if (reply.code == 200) parseMarks(reply.body) else emptyList()
    }

    suspend fun save(pdfId: Int, draft: MarkDraft, note: String): Saved {
        val token = AccountStore.sessionToken ?: return Saved.Failed("Please sign in again.")
        val fields = mapOf(
            "page" to draft.page.toString(), "x" to draft.x.toString(), "y" to draft.y.toString(),
            "word" to draft.word, "line" to draft.line, "note" to note.trim(),
        )
        val reply = multipart("${AccountApi.site}${API}pdf/$pdfId/", token, fields, draft.picture)
        if (reply.code == 401) AccountStore.ended()
        return when {
            reply.code == 201 -> runCatching { Saved.Done(parseMark(JSONObject(reply.body).getJSONObject("correction"))) }
                .getOrElse { Saved.Failed("Couldn't save it.") }
            reply.code == 0 -> Saved.Failed("Couldn't reach the website. Check your connection.")
            else -> Saved.Failed(parseMarkError(reply.body) ?: "Couldn't save it.")
        }
    }

    /** "fixed" or "remove": null when done, otherwise the message to show. */
    suspend fun close(id: Int, action: String): String? {
        val token = AccountStore.sessionToken ?: return "Please sign in again."
        val reply = AccountApi.call("POST", "$API$id/", token, JSONObject().put("action", action))
        if (reply.code == 401) AccountStore.ended()
        return when (reply.code) {
            200, 404 -> null  // 404: already gone
            0 -> "Couldn't reach the website. Check your connection."
            else -> parseMarkError(reply.body) ?: "Couldn't do that."
        }
    }

    private suspend fun multipart(url: String, token: String, fields: Map<String, String>, png: ByteArray?): AccountApi.Reply =
        withContext(Dispatchers.IO) {
            runCatching {
                val boundary = "----tattvamasi" + UUID.randomUUID().toString().replace("-", "")
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.connectTimeout = 10000
                connection.readTimeout = 30000
                connection.doOutput = true
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("X-Session-Token", token)
                connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
                DataOutputStream(connection.outputStream).use { out ->
                    fields.forEach { (name, value) ->
                        out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray())
                        out.write(value.toByteArray())
                        out.write("\r\n".toByteArray())
                    }
                    if (png != null) {
                        out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"picture\"; filename=\"spot.png\"\r\n" +
                            "Content-Type: image/png\r\n\r\n").toByteArray())
                        out.write(png)
                        out.write("\r\n".toByteArray())
                    }
                    out.write("--$boundary--\r\n".toByteArray())
                }
                try {
                    val code = connection.responseCode
                    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                    AccountApi.Reply(code, stream?.reader()?.readText().orEmpty())
                } finally {
                    connection.disconnect()
                }
            }.getOrElse { AccountApi.Reply(0, "") }
        }
}

/** A picture of the spot: a strip of the page around it (the page's width, a third as tall), with a red ring where it
 *  was tapped; at most 900 pixels wide, as a PNG under the website's 600 KB. */
fun spotPicture(page: Bitmap, x: Float, y: Float): ByteArray? = runCatching {
    val height = minOf(page.height, (page.width * 0.3f).roundToInt()).coerceAtLeast(1)
    val top = (y * page.height - height / 2f).roundToInt().coerceIn(0, page.height - height)
    val strip = Bitmap.createBitmap(page, 0, top, page.width, height)
    val scale = minOf(1f, 900f / page.width)
    val out = if (scale < 1f) Bitmap.createScaledBitmap(strip, (page.width * scale).roundToInt(), (height * scale).roundToInt(), true)
    else strip.copy(Bitmap.Config.ARGB_8888, true)
    val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = android.graphics.Color.rgb(0xD3, 0x2F, 0x2F)
        strokeWidth = 4f
    }
    Canvas(out).drawCircle(x * out.width, (y * page.height - top) * scale, 22f, ring)
    ByteArrayOutputStream().use { bytes ->
        out.compress(Bitmap.CompressFormat.PNG, 100, bytes)
        bytes.toByteArray().takeIf { it.size <= 600 * 1024 }
    }
}.getOrNull()

/** Saying what's wrong at the spot tapped, then Save. */
@Composable
fun MarkDialog(pdfId: Int, draft: MarkDraft, onSaved: (PdfMark) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var note by remember(draft) { mutableStateOf("") }
    var message by remember(draft) { mutableStateOf<String?>(null) }
    var saving by remember(draft) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text(if (draft.word.isNotBlank()) "Page ${draft.page}: “${draft.word}”" else "Page ${draft.page}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(1000) },
                    label = { Text(if (draft.word.isNotBlank()) "What's wrong? (optional)" else "What's wrong?") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AppColors.clayDark) }
            }
        },
        confirmButton = {
            TextButton(enabled = !saving, onClick = {
                if (note.isBlank() && draft.word.isBlank()) {
                    message = "Say what's wrong."
                    return@TextButton
                }
                saving = true
                message = "Saving…"
                scope.launch {
                    when (val saved = PdfMarks.save(pdfId, draft, note)) {
                        is PdfMarks.Saved.Done -> {
                            android.widget.Toast.makeText(context, savedMessage(saved.mark), android.widget.Toast.LENGTH_LONG).show()
                            onSaved(saved.mark)
                        }
                        is PdfMarks.Saved.Failed -> {
                            saving = false
                            message = saved.message
                        }
                    }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A mark's ring tapped: what it says, who marked it, the Doc comment, and Fixed or Remove. */
@Composable
fun MarkDetails(mark: PdfMark, onClosed: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember(mark) { mutableStateOf<String?>(null) }
    var busy by remember(mark) { mutableStateOf(false) }
    fun close(action: String) {
        busy = true
        message = if (action == "fixed") "Marking it fixed…" else "Removing…"
        scope.launch {
            val error = PdfMarks.close(mark.id, action)
            busy = false
            if (error == null) onClosed() else message = error
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (mark.word.isNotBlank()) "Page ${mark.page}: “${mark.word}”" else "Page ${mark.page}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (mark.note.isNotBlank()) Text(mark.note, style = MaterialTheme.typography.bodyLarge)
                Text("Marked by ${mark.by.ifBlank { "someone" }}, ${mark.at}.", style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.inkSoft)
                if (!mark.onThisFile) Text("Marked on an earlier version of this PDF.", style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.inkSoft)
                if (mark.docUrl.isNotBlank()) {
                    TextButton(onClick = { openWebPage(context, mark.docUrl) }) { Text("Open the Doc comment") }
                } else if (mark.docProblem.isNotBlank()) {
                    Text(mark.docProblem, style = MaterialTheme.typography.bodyMedium, color = AppColors.inkSoft)
                }
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = AppColors.clayDark) }
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { close("fixed") }) { Text("Fixed") } },
        dismissButton = {
            Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                TextButton(enabled = !busy, onClick = { close("remove") }) { Text("Remove") }
                TextButton(enabled = !busy, onClick = onDismiss) { Text("Close") }
            }
        },
    )
}
