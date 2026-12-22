package app.lipovka.work

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import app.lipovka.MainActivity
import app.lipovka.R
import app.lipovka.container
import app.lipovka.localized
import app.lipovka.ru
import app.lipovka.ui.Words
import app.lipovka.domain.GameState
import app.lipovka.domain.Phase
import app.lipovka.ui.art.EveningScene
import app.lipovka.ui.art.Icons
import app.lipovka.ui.art.PostOffice
import app.lipovka.ui.art.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * The bag on the home screen: who the next letter is for and how many steps are left. Drawn as one
 * bitmap so the pixel font and the art look the same as in the app.
 */
class PostWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // The widget's own periodic update wakes the app even after it was swiped away, which on MIUI
                // and others force-stops it and drops the 15-minute work: so take the steps in here too, and
                // put the work back.
                runCatching { Alarms.schedule(context) }
                runCatching { withTimeout(SYNC_MS) { context.container.sync() } }
                updateAll(context)
            } finally { pending.finish() }
        }
    }

    /** Stretched or squeezed on the home screen: drawn again for its new size. */
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { runCatching { updateAll(context) } } finally { pending.finish() }
        }
    }

    companion object {
        suspend fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, PostWidget::class.java))
            if (ids.isEmpty()) return
            val c = context.container
            if (c.post.state.value == null) c.post.refresh()
            val s = c.post.state.value ?: return
            val r = context.localized()
            val plan = c.game.plan(s)
            val next = plan.firstOrNull()
            val who = next?.mail?.firstNotNullOfOrNull { c.content.resident(it.to) }?.name?.invoke(r.ru)
            val left = next?.let { (it.leg - s.leg).coerceAtLeast(0) } ?: 0
            val today = s.days[LocalDate.now().toEpochDay()] ?: 0
            val title = if (who != null) who else r.getString(R.string.bag_empty)
            val big = if (who != null) r.resources.getQuantityString(R.plurals.steps_n, Words.q(left), Words.num(left)) else ""
            val small = "${Words.num(today)} ${r.resources.getQuantityString(R.plurals.steps_today, Words.q(today))}"
            val walked = next?.let { if (it.leg > 0) s.leg.toFloat() / it.leg else 0f }
            val pic = picture(context, s)
            val drawn = HashMap<Pair<Int, Int>, Bitmap>()
            val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            for (id in ids) {
                val views = RemoteViews(context.packageName, R.layout.widget_post)
                val size = size(context, manager.getAppWidgetOptions(id))
                views.setImageViewBitmap(R.id.widget_image, drawn.getOrPut(size) { render(context, size.first, size.second, title, big, small, s.bag.size, walked, pic) })
                views.setOnClickPendingIntent(R.id.widget_image, open)
                manager.updateAppWidget(id, views)
            }
            atMidnight(context, ids)
        }

        /** The step count is today's, so the widget redraws itself just after midnight even if nothing else wakes it. */
        private fun atMidnight(context: Context, ids: IntArray) {
            val intent = Intent(context, PostWidget::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
            val pending = PendingIntent.getBroadcast(context, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val at = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 60_000
            context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC, at, pending)
        }

        /**
         * The picture on the right, as the hour goes: by day the post office, the cat asleep on the letters
         * still to go out; from dusk the evening table with the kerosene lamp, out if it was put out tonight.
         */
        private suspend fun picture(context: Context, s: GameState): Bitmap {
            val c = context.container
            val now = LocalDateTime.now()
            val set = c.settings.now()
            val env = c.env(now, set, s)
            val evening = env.phase == Phase.DUSK || env.phase == Phase.EVENING || env.phase == Phase.NIGHT
            val scene = if (evening) EveningScene(env, lit = set.lampOut != c.game.mailDay(now).toEpochDay())
                else PostOffice(env, s.bag.size, s.has("dog"), torn = set.calendarTorn == env.date.toEpochDay())
            val key = listOf(evening, scene.key)
            cached?.let { (k, bmp) -> if (k == key) return bmp }
            val full = scene.frame().toBitmap()
            // the post office is taller than the widget: its window, clock, kettle and cat, without the floor
            val k = full.width / scene.w
            val crop = if (evening) full else Bitmap.createBitmap(full, 0, OFFICE_TOP * k, full.width, OFFICE_H * k)
            return crop.also { cached = key to it }
        }

        /** The last picture drawn and what it showed: the scene is redrawn only when the weather, hour or house changes. */
        @Volatile private var cached: Pair<Any, Bitmap>? = null

        /** How long the widget waits for the steps before drawing with what it has (a broadcast gets about 10 s). */
        private const val SYNC_MS = 7_000L

        /** The rows of the post office the widget shows: the evening table is 148 high, so this matches it. */
        private const val OFFICE_TOP = 10
        private const val OFFICE_H = 148

        /**
         * The widget's size on the home screen in screen pixels: held upright a launcher gives it the least width and
         * the most height it reports. Before it reports any, four cells by one.
         */
        internal fun size(context: Context, options: Bundle): Pair<Int, Int> {
            val d = context.resources.displayMetrics.density
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 300
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 90
            // no larger than it needs to be: the picture travels to the launcher whole
            val k = minOf(d, 1080f / w, 1080f / h)
            return (w * k).toInt().coerceAtLeast(60) to (h * k).toInt().coerceAtLeast(40)
        }

        /**
         * The card for a widget of [w] × [h] pixels, filling it edge to edge: the bag, the words and the road, with the
         * picture to the right of them, or above them when the widget is tall; a low one keeps only the two main lines.
         */
        internal fun render(context: Context, w: Int, h: Int, title: String, big: String, small: String, bag: Int, walked: Float?, pic: Bitmap): Bitmap {
            val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val cv = Canvas(out)
            val d = context.resources.displayMetrics.density
            fun fill(c: Int) = Paint().apply { color = c }
            val paper = fill(0xFFF2E2BB.toInt())
            val ink = fill(0xFF22160F.toInt())
            // one pixel of the card's own drawing: borders, the road, the gaps
            val u = (minOf(w / 1080f, h / 300f) * 9f).coerceIn(d, 3 * d).toInt().coerceAtLeast(2).toFloat()
            fun box(l: Float, t: Float, r: Float, b: Float, p: Paint) = cv.drawRect(l, t, r, b, p)
            val fw = w.toFloat()
            val fh = h.toFloat()
            // paper with a pixel-cut ink border
            box(u, 0f, fw - u, fh, ink); box(0f, u, fw, fh - u, ink)
            box(2 * u, u, fw - 2 * u, fh - u, paper); box(u, 2 * u, fw - u, fh - 2 * u, paper)

            // the picture's window: on the right, or across the top of a tall card
            val m = 3.5f * u
            val tall = h > w * .75f
            val frame = if (tall) RectF(m, m, fw - m, m + (fh - 2 * m) * .55f)
                else (fh - 2 * m).let { ph -> RectF(fw - m - minOf(ph * pic.width / pic.height, w * .36f), m, fw - m, fh - m) }
            box(frame.left - u, frame.top - u, frame.right + u, frame.bottom + u, ink)
            // as much of it as the window has the shape for, about its middle
            val k = maxOf(frame.width() / pic.width, frame.height() / pic.height)
            val sw = (frame.width() / k).toInt().coerceIn(1, pic.width)
            val sh = (frame.height() / k).toInt().coerceIn(1, pic.height)
            cv.drawBitmap(pic, Rect((pic.width - sw) / 2, (pic.height - sh) / 2, (pic.width + sw) / 2, (pic.height + sh) / 2), frame, Paint().apply { isFilterBitmap = k < 1f })

            // the room left for the words
            val area = if (tall) RectF(m, frame.bottom + 2.5f * u, fw - m, fh - m) else RectF(m, m, frame.left - 5 * u, fh - m)
            val font = ResourcesCompat.getFont(context, R.font.m6x11)
            fun type(size: Float, c: Int = 0) = Paint().apply { typeface = font; textSize = size; color = c; isAntiAlias = false }

            // the bag with its count, at whole pixels
            val icon = Icons.bag().toBitmap()
            val s = (minOf(area.height() * .62f / icon.height, area.width() * .24f / icon.width)).toInt().coerceAtLeast(1)
            val iw = icon.width * s
            val ih = icon.height * s
            val ix = area.left + u
            val iy = area.centerY() - ih / 2f
            cv.drawBitmap(icon, null, RectF(ix, iy, ix + iw, iy + ih), Paint().apply { isFilterBitmap = false })
            if (bag > 0) type(7.4f * s, 0xFFFBF3DC.toInt()).let { p -> cv.drawText(bag.toString(), ix + (iw - p.measureText(bag.toString())) / 2, iy + ih - 1.2f * s, p) }

            // the lines share the height between them; a low card has no room for today's steps and the road
            val tx = ix + iw + 2 * u
            val room = (area.right - tx).coerceAtLeast(1f)
            val full = area.height() >= 62 * d
            val road = if (full && walked != null) 4 * u else 0f
            val lines = buildList {
                add(Triple(title, 3f, 0xFF26375E.toInt()))
                if (big.isNotEmpty()) add(Triple(big, 4f, 0xFF22160F.toInt()))
                if (full || big.isEmpty()) add(Triple(small, 2.4f, 0xFF7A5A3E.toInt()))
            }
            // the font's letters fill about three quarters of its size
            val unit = minOf((area.height() - road) / lines.sumOf { it.second.toDouble() }.toFloat() / .92f, 9.5f * d)
            val sizes = lines.map { (t, part, _) -> (unit * part).let { z -> z * minOf(1f, room / type(z).measureText(t).coerceAtLeast(1f)) } }
            var y = area.centerY() - (sizes.sum() * .92f + road) / 2
            lines.forEachIndexed { i, (t, _, c) -> cv.drawText(t, tx, y + sizes[i] * .76f, type(sizes[i], c)); y += sizes[i] * .92f }

            // the way to the next gate: a dirt road, the walked part trodden darker, a mark for the postman
            if (road > 0 && walked != null) {
                val top = y + 1.5f * u
                val trod = fill(0xFFA9814E.toInt())
                box(tx, top, tx + room, top + 1.5f * u, fill(0xFFD9C08E.toInt()))
                val done = ((room - u) * walked.coerceIn(0f, 1f) / u).toInt() * u
                box(tx, top, tx + done, top + 1.5f * u, trod)
                var x = tx + done + 2 * u
                while (x < tx + room - 2 * u) { box(x, top + .5f * u, x + .7f * u, top + u, trod); x += 2.4f * u }
                box(tx + done, top - .7f * u, tx + done + u, top + 2.2f * u, fill(0xFF26375E.toInt()))
                box(tx + room - u, top - u, tx + room, top + 2.5f * u, ink)
            }
            return out
        }
    }
}
