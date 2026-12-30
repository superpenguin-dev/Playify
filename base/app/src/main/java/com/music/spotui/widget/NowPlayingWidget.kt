package com.music.spotui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import app.myspoti.engine.R
import com.music.spotui.di.SongPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Home screen widget (4x1): the current track with previous, play / pause and next.
 * [WidgetState.show] is called with each now-playing change; the buttons drive [SongPlayer].
 */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        render(context, manager, ids, R.layout.widget_now_playing)
    override fun onReceive(context: Context, intent: Intent) = handle(context, intent) { super.onReceive(context, intent) }
}

/** The large (4x2) glass widget: same track and controls, bigger cover. */
class NowPlayingWidgetLarge : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        render(context, manager, ids, R.layout.widget_now_playing_large)
    override fun onReceive(context: Context, intent: Intent) = handle(context, intent) { super.onReceive(context, intent) }
}

private fun handle(context: Context, intent: Intent, fallback: () -> Unit) {
    when (intent.action) {
        WidgetState.ACTION_PREVIOUS -> SongPlayer.previous()
        WidgetState.ACTION_TOGGLE -> if (SongPlayer.isPlaying()) SongPlayer.pause(by = "widget") else SongPlayer.play(by = "widget")
        WidgetState.ACTION_NEXT -> SongPlayer.next()
        else -> fallback()
    }
}

private fun render(context: Context, manager: AppWidgetManager, ids: IntArray, layout: Int) =
    WidgetState.renderLayout(context, manager, ids, layout)

object WidgetState {

    const val ACTION_PREVIOUS = "app.myspoti.widget.PREVIOUS"
    const val ACTION_TOGGLE = "app.myspoti.widget.TOGGLE"
    const val ACTION_NEXT = "app.myspoti.widget.NEXT"

        private const val COVER_SIZE = 160

        private data class Shown(val title: String, val artist: String, val coverUrl: String?, val playing: Boolean)

        @Volatile private var shown = Shown("", "", null, false)
        @Volatile private var cover: Bitmap? = null
        @Volatile private var coverUrl: String? = null
        @Volatile private var coverJob: Job? = null
        private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val http by lazy { OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build() }

        /** The track on screen changed (or its play state): redraw the widgets, if any. */
        fun show(context: Context, title: String, artist: String, coverUrl: String?, playing: Boolean) {
            val next = Shown(title, artist, coverUrl, playing)
            if (next == shown) return
            shown = next
            if (coverUrl == null) {
                coverJob?.cancel()
                coverJob = null
                cover = null
                this.coverUrl = null
            }
            val app = context.applicationContext
            val manager = AppWidgetManager.getInstance(app)
            val small = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidget::class.java))
            val large = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidgetLarge::class.java))
            if (small.isEmpty() && large.isEmpty()) return
            renderAll(app, manager, small, large)
            if (coverUrl != null && coverUrl != this.coverUrl) {
                coverJob?.cancel()
                coverJob = io.launch {
                    val bmp = runCatching {
                        http.newCall(Request.Builder().url(coverUrl).build()).execute().use { r ->
                            if (!r.isSuccessful) return@use null
                            decodeScaledCover(r.body.bytes())
                        }
                    }.getOrNull() ?: return@launch
                    // A later track may have replaced it meanwhile.
                    if (shown.coverUrl != coverUrl) {
                        bmp.recycle()
                        return@launch
                    }
                    cover = bmp
                    this@WidgetState.coverUrl = coverUrl
                    renderAll(app, manager, small, large)
                }
            }
        }

        private fun decodeScaledCover(bytes: ByteArray): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return null
            var sample = 1
            while (w / (sample * 2) >= COVER_SIZE && h / (sample * 2) >= COVER_SIZE) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            if (decoded.width == COVER_SIZE && decoded.height == COVER_SIZE) return decoded
            val scaled = Bitmap.createScaledBitmap(decoded, COVER_SIZE, COVER_SIZE, true)
            if (scaled !== decoded) decoded.recycle()
            return rounded(scaled)
        }

        /** Apple-like rounded cover corners for the widget. */
        private fun rounded(src: Bitmap): Bitmap {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(out)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            val r = src.width * 0.14f
            canvas.drawRoundRect(0f, 0f, src.width.toFloat(), src.height.toFloat(), r, r, paint)
            paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(src, 0f, 0f, paint)
            src.recycle()
            return out
        }

        fun renderAll(context: Context, manager: AppWidgetManager, small: IntArray, large: IntArray) {
            if (small.isNotEmpty()) renderLayout(context, manager, small, R.layout.widget_now_playing)
            if (large.isNotEmpty()) renderLayout(context, manager, large, R.layout.widget_now_playing_large)
        }

        fun renderLayout(context: Context, manager: AppWidgetManager, ids: IntArray, layout: Int) {
            val s = shown
            val views = RemoteViews(context.packageName, layout).apply {
                setTextViewText(R.id.widget_title, s.title.ifBlank { context.getString(R.string.app_name) })
                setTextViewText(R.id.widget_artist, s.artist)
                val bmp = cover.takeIf { coverUrl == s.coverUrl }
                if (bmp != null) setImageViewBitmap(R.id.widget_cover, bmp) else setImageViewResource(R.id.widget_cover, R.mipmap.ic_launcher)
                setImageViewResource(R.id.widget_play, if (s.playing) app.myspoti.host.android.R.drawable.msp_ic_pause else app.myspoti.host.android.R.drawable.msp_ic_play)
                setOnClickPendingIntent(R.id.widget_previous, action(context, ACTION_PREVIOUS, 1))
                setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 2))
                setOnClickPendingIntent(R.id.widget_next, action(context, ACTION_NEXT, 3))
                val open = context.packageManager.getLaunchIntentForPackage(context.packageName)
                if (open != null) setOnClickPendingIntent(R.id.widget_root,
                    PendingIntent.getActivity(context, 4, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            manager.updateAppWidget(ids, views)
        }

        private fun action(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            context, code, Intent(context, NowPlayingWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
