package app.lipovka

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.lipovka.data.DemoSeed
import app.lipovka.domain.Env
import app.lipovka.domain.SickLeave
import app.lipovka.domain.Sky
import app.lipovka.domain.SunTimes
import app.lipovka.domain.WeatherNow
import app.lipovka.domain.World
import app.lipovka.ui.Home
import app.lipovka.ui.Sleep
import app.lipovka.ui.SleepScreen
import app.lipovka.ui.album.AlbumScreen
import app.lipovka.ui.art.Art
import app.lipovka.ui.art.GateScene
import app.lipovka.ui.art.PostOffice
import app.lipovka.ui.art.toBitmap
import app.lipovka.ui.diary.DiaryScreen
import app.lipovka.ui.post.CalendarSheet
import app.lipovka.ui.post.PostScreen
import app.lipovka.ui.settings.SettingsScreen
import app.lipovka.ui.share.Cards
import app.lipovka.ui.share.Period
import app.lipovka.ui.share.ShareCard
import app.lipovka.ui.theme.C
import app.lipovka.ui.theme.LipovkaTheme
import app.lipovka.ui.village.ResidentSheet
import app.lipovka.work.PostWidget
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

/** The things asked for in 1.1.0, drawn to app/build/art/extras (run with `-Prender`). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w360dp-h1200dp-xxhdpi")
class RenderArtExtras {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app get() = ApplicationProvider.getApplicationContext<LipovkaApp>()
    private val out by lazy { File(System.getProperty("render.out") ?: "build/art", "extras").apply { mkdirs() } }

    @Before fun still() { Art.still = true }

    private fun env(hour: Int = 13, month: Int = 12, day: Int = 22, temp: Double = -6.0) =
        Env.build(LocalDateTime.of(2026, month, day, hour, 10), SunTimes(8 * 60 + 50, 16 * 60), WeatherNow(Sky.CLOUDY, temp, 3.0, 0), true, emptySet())

    private fun home(e: Env = env()): Home = runBlocking {
        DemoSeed.seedIfEmpty(app, app.container)
        app.container.post.refresh()
        Home(app.container.post.state.value!!, app.container.settings.now(), app.container.content, app.container.game, e, LocalDateTime.now().withHour(e.hour).withMinute(10), true)
    }

    private fun save(name: String, b: android.graphics.Bitmap) = File(out, "$name.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }

    /** Lets the books' flows arrive and the frames after them pass. */
    private fun settle() = repeat(6) { Thread.sleep(60); org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(300); rule.waitForIdle() }

    private fun shot(name: String, act: () -> Unit = {}, content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { LipovkaTheme { Box(Modifier.fillMaxSize().background(C.paper)) { content() } } }
        settle()
        act()
        settle()
        rule.runOnUiThread {
            // a dialog has a window of its own, over the activity's
            val view = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.window?.decorView ?: rule.activity.window.decorView
            save(name, android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) })
        }
    }

    @Test fun gates() {
        val c = app.container.content
        for (h in World.houses) for (hour in listOf(13, 18)) save("gate-${h.id}-$hour", GateScene(env(hour), h, c.residents.first { it.house == h.id }, false).frame(9).toBitmap())
    }

    @Test fun widgets() {
        val scene = PostOffice(env(), 5, true)
        val full = scene.frame().toBitmap()
        val k = full.width / scene.w
        val pic = android.graphics.Bitmap.createBitmap(full, 0, 10 * k, full.width, 148 * k)
        for ((w, h) in listOf(330 to 60, 300 to 48, 330 to 100, 250 to 60, 160 to 48, 330 to 200, 160 to 160, 160 to 230)) {
            val d = 3f
            save("widget-${w}x$h", PostWidget.render(app, (w * d).toInt().coerceAtMost(1080), (h * d).toInt(), "Зинаида Павловна", "12 737 шагов", "10 252 шага сегодня", 5, .4f, pic))
        }
        save("widget-empty", PostWidget.render(app, 990, 300, "Сумка пуста. Всё разнесено.", "", "10 252 шага сегодня", 0, null, pic))
    }

    @Test fun cards() {
        val h = home()
        for ((n, e) in listOf("ny" to env(), "winter" to env(month = 2), "spring" to env(month = 5, temp = 12.0), "summer" to env(month = 7, temp = 20.0), "autumn" to env(month = 10, temp = 8.0)))
            save("card-$n", ShareCard.render(app, Cards.stats(app, Home(h.s, h.settings, h.content, h.game, e, h.now, true), Period.DAY)))
    }

    @Test fun post() = home().let { h -> shot("post") { PostScreen(h, {}, {}, {}) } }
    @Test fun people() = home().let { h -> shot("people") { ResidentSheet(h, "kuznetsovy") {} } }
    @Test fun diary() = home().let { h -> shot("diary") { DiaryScreen(h) {} } }
    /** The themed icon in one colour, the way a launcher tints it. */
    @Test fun icon() {
        val b = android.graphics.Bitmap.createBitmap(432, 432, android.graphics.Bitmap.Config.ARGB_8888)
        val cv = android.graphics.Canvas(b)
        cv.drawColor(0xFFD7E3F8.toInt())
        app.getDrawable(R.drawable.ic_launcher_mono)!!.apply { setTint(0xFF284777.toInt()); setBounds(0, 0, 432, 432) }.draw(cv)
        save("icon-mono", b)
    }

    @Test fun sick() = home().let { h ->
        SickLeave.open(h.s, h.today, 2)
        shot("sick") { PostScreen(h, {}, {}, {}) }
    }

    @Test fun sleep() = home(env(23)).let { h -> shot("sleep") { SleepScreen(h, Sleep.of(30), {}, {}) } }
    @Test fun sounds() = home().let { h -> shot("sounds", { rule.onNodeWithText("Звуки").performClick() }) { SettingsScreen(h) {} } }
    @Test fun sheets() = home().let { h ->
        runBlocking { for (d in listOf(17, 19, 20)) LocalDate.of(2026, 12, d).let { app.container.post.keepSheet(it.toEpochDay(), h.content.sheet(it)) } }
        shot("sheets", { rule.onNodeWithText("Листки").performClick() }) { AlbumScreen(h) }
    }
    @Test fun calendar() = home().let { h -> shot("calendar") { CalendarSheet(h, LocalDate.of(2026, 12, 17)) {} } }
}
