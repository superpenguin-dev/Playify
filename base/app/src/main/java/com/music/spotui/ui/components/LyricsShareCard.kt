package com.music.spotui.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.myspoti.engine.R
import com.bumptech.glide.Glide
import com.music.spotui.data.entity.Lyrics
import com.music.spotui.di.Graph
import com.music.spotui.di.SongPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL

/**
 * Long-press lyrics share as an image: the picked lines on a story card (blurred cover,
 * cover, title, artist), optionally with the Spotify Code and/or the Apify name.
 * The options sheet also keeps the plain text share.
 */
@Composable
fun LyricsShareOptions(lyrics: Lyrics, range: IntRange, title: String, artist: String, onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var withCode by remember { mutableStateOf(true) }
    var withAppName by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    // Keep the dialog (and its coroutine scope) alive while the card renders:
    // dismissing first cancelled the render, so no share sheet ever appeared.
    AlertDialog(
        onDismissRequest = { if (!busy) onDone() },
        title = { Text(stringResource(R.string.lyrics_share)) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.lyrics_share_spotify_code), Modifier.weight(1f))
                    Switch(checked = withCode, onCheckedChange = { withCode = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.lyrics_share_app_name), Modifier.weight(1f))
                    Switch(checked = withAppName, onCheckedChange = { withAppName = it })
                }
                if (busy) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator()
                        Spacer(Modifier.padding(horizontal = 8.dp))
                        Text(stringResource(R.string.lyrics_share_image))
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(enabled = !busy, onClick = { shareLyricLines(context, lyrics, range, title, artist); onDone() }) {
                    Text(stringResource(R.string.lyrics_share_text))
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    val ok = shareLyricsImage(context, lyrics, range, title, artist, withCode, withAppName)
                    busy = false
                    if (!ok) Toast.makeText(context, R.string.lyrics_share_failed, Toast.LENGTH_LONG).show()
                    onDone()
                }
            }) { Text(stringResource(R.string.lyrics_share_image)) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDone) { Text(stringResource(android.R.string.cancel)) } },
    )
}

private suspend fun shareLyricsImage(
    context: Context, lyrics: Lyrics, range: IntRange, title: String, artist: String,
    withCode: Boolean, withAppName: Boolean,
): Boolean {
    val lines = range.mapNotNull { lyrics.lines.getOrNull(it)?.text?.trim() }
        .filter { it.isNotEmpty() && it != "♪" }
    if (lines.isEmpty()) return false
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val cover = loadBitmap(context, Graph.currentSongState.coverUri.value)
            val code = if (withCode) loadSpotifyCode(SongPlayer.currentTrackId) else null
            val card = renderLyricsCard(lines, title, artist, cover, code, withAppName)
            try {
                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                File(dir, "apify_lyrics.png").also { f ->
                    f.outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            } finally { card.recycle() }
        }.getOrNull()
    } ?: return false
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"; putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.lyrics_share)).apply {
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    chooser.clipData = android.content.ClipData.newRawUri("apify_lyrics", uri)
    return runCatching { context.startActivity(chooser) }.isSuccess
}

private fun loadBitmap(context: Context, uri: String): Bitmap? {
    if (uri.isBlank()) return null
    val bmp = runCatching {
        Glide.with(context.applicationContext).asBitmap()
            .load(app.myspoti.host.android.Covers.large(uri)).submit(1000, 1000).get(10, java.util.concurrent.TimeUnit.SECONDS)
    }.getOrNull() ?: return null
    return if (bmp.config == Bitmap.Config.HARDWARE) bmp.copy(Bitmap.Config.ARGB_8888, false) else bmp
}

/** Spotify's scannable code for the track; null when offline or not a Spotify track. */
private fun loadSpotifyCode(trackId: String): Bitmap? {
    if (trackId.isBlank()) return null
    return runCatching {
        val url = "https://scannables.scdn.co/uri/plain/png/FFFFFF/black/640/spotify:track:$trackId"
        val conn = URL(url).openConnection().apply { connectTimeout = 5000; readTimeout = 5000 }
        conn.getInputStream().use { BitmapFactory.decodeStream(it) }
    }.getOrNull()
}

private fun renderLyricsCard(
    lines: List<String>, title: String, artist: String,
    cover: Bitmap?, code: Bitmap?, withAppName: Boolean,
): Bitmap {
    val w = 1080; val h = 1920
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    c.drawColor(Color.rgb(18, 18, 18))
    if (cover != null) {
        val tiny = Bitmap.createScaledBitmap(cover, 16, 16, true)
        try { c.drawBitmap(tiny, null, RectF(-200f, -200f, w + 200f, h + 200f), paint) }
        finally { if (tiny !== cover) tiny.recycle() }
    }
    paint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(),
        intArrayOf(Color.argb(140, 0, 0, 0), Color.argb(190, 0, 0, 0), Color.argb(235, 0, 0, 0)),
        null, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint); paint.shader = null

    // Cover small at the top, title and artist beside it.
    val side = 220f; val left = 90f; val top = 140f
    val box = RectF(left, top, left + side, top + side)
    if (cover != null) {
        val layer = c.saveLayer(box, null)
        c.drawRoundRect(box, 28f, 28f, paint.apply { color = Color.BLACK })
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        c.drawBitmap(cover, null, box, paint); paint.xfermode = null; c.restoreToCount(layer)
    } else {
        paint.color = Color.rgb(40, 40, 40); c.drawRoundRect(box, 28f, 28f, paint)
    }
    val headW = w - 90 - (left + side + 44).toInt()
    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 56f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val titleLayout = StaticLayout.Builder.obtain(title, 0, title.length, titlePaint, headW)
        .setMaxLines(2).setEllipsize(TextUtils.TruncateAt.END).build()
    c.save(); c.translate(left + side + 44f, top + 24f); titleLayout.draw(c); c.restore()
    val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(205, 255, 255, 255); textSize = 44f }
    val artistLayout = StaticLayout.Builder.obtain(artist, 0, artist.length, artistPaint, headW)
        .setMaxLines(1).setEllipsize(TextUtils.TruncateAt.END).build()
    c.save(); c.translate(left + side + 44f, top + 24f + titleLayout.height + 14f); artistLayout.draw(c); c.restore()

    // The picked lines, large.
    val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = 72f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val text = lines.joinToString("\n")
    val lyricLayout = StaticLayout.Builder.obtain(text, 0, text.length, lyricPaint, w - 180)
        .setLineSpacing(0f, 1.25f).build()
    c.save(); c.translate(90f, top + side + 110f); lyricLayout.draw(c); c.restore()

    // Spotify Code and/or the app name at the bottom.
    var bottom = h - 140f
    if (withAppName) {
        val mark = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 255, 255, 255); textSize = 44f; textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); letterSpacing = 0.12f
        }
        c.drawText("Apify", w / 2f, bottom, mark); bottom -= 90f
    }
    if (code != null) {
        val codeW = 640f; val codeH = codeW * code.height / code.width
        val codeBox = RectF((w - codeW) / 2f, bottom - codeH, (w + codeW) / 2f, bottom)
        paint.color = Color.WHITE
        c.drawRoundRect(RectF(codeBox.left - 24f, codeBox.top - 24f, codeBox.right + 24f, codeBox.bottom + 24f), 36f, 36f, paint)
        c.drawBitmap(code, null, codeBox, paint)
    }
    return out
}
