package app.lipovka

import app.lipovka.data.CalNote
import app.lipovka.data.Content
import app.lipovka.data.Post
import app.lipovka.data.PostDb
import app.lipovka.data.Sheet
import app.lipovka.data.Tx
import app.lipovka.domain.Averages
import app.lipovka.domain.Game
import app.lipovka.domain.GameState
import app.lipovka.domain.Honors
import app.lipovka.domain.Place
import app.lipovka.domain.SickLeave
import app.lipovka.domain.Sun
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/** The town's clock, the day's growth, averages, the price of "take more" and the kept calendar sheets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExtrasTest {
    private val content by lazy {
        val dir = File("src/main/assets/content")
        fun all(sub: String) = File(dir, sub).listFiles().orEmpty().filter { it.name.endsWith(".tsv") }.sortedBy { it.name }.map { it.readText() }
        fun opt(n: String) = File(dir, n).takeIf { it.exists() }?.readText().orEmpty()
        Content.parse(File(dir, "residents.tsv").readText(), all("arcs"), all("items"), all("stamps"), opt("templates.tsv"), opt("fillers.tsv"), opt("events.tsv"))
    }

    /** The day never "grows" before the solstice nor "shrinks" after it. */
    @Test fun dayGrowsOnlyAfterTheSolstice() {
        for (lat in 40..64) {
            for (d in 1..19) assertTrue("$lat, $d December", Sun.growth(LocalDate.of(2026, 12, d), lat.toDouble()) <= 0)
            for (d in 24..31) assertTrue("$lat, $d December", Sun.growth(LocalDate.of(2026, 12, d), lat.toDouble()) >= 0)
        }
        assertTrue(Sun.growth(LocalDate.of(2026, 3, 20), 56.0) in 4..5)
    }

    @Test fun sunByTheTownsClock() {
        val day = LocalDate.of(2026, 12, 14)
        val phone = ZoneId.of("Asia/Yekaterinburg")
        val london = Place("London", "", 51.5, -.13, "Europe/London")
        val rise = Sun.times(day, london.lat, london.lon, Sun.zone(london, day, phone))!!.rise
        assertTrue("$rise", rise in 7 * 60 + 50..8 * 60 + 5)
        // saved without a zone: five hours off the phone is told from the longitude
        assertEquals(0, Sun.zone(london.copy(zone = ""), day, phone).rules.getOffset(java.time.Instant.EPOCH).totalSeconds)
        // a town next door, or one whose clock is only a little off the sun, keeps the phone's
        assertEquals(phone, Sun.zone(Place("Пермь", "", 58.0, 56.3), day, phone))
        assertEquals(phone, Sun.zone(null, day, phone))
        assertEquals(phone, Sun.zone(Place("?", "", 58.0, 56.3, "No/Where"), day, phone))
    }

    @Test fun averages() {
        val days = mapOf(10L to 4_000, 11L to 8_000, 13L to 6_000)
        assertEquals(4_500, Averages.steps(days, 0, 10, 13))
        // days before the game began don't count
        assertEquals(4_500, Averages.steps(days, 10, 7, 13))
        assertNull(Averages.steps(days, 10, 7, 13, least = 5))
        // the books may hold days from before the start they name
        assertEquals(4_500, Averages.steps(days, 13, 7, 13))
        assertNull(Averages.steps(emptyMap(), 20, 7, 13))
    }

    /** The price shown on the button is what the press then costs, press after press, and looking changes nothing. */
    @Test fun moreCostsWhatItSaid() {
        val game = Game(content)
        val start = LocalDate.of(2026, 10, 5)
        val s = GameState(start.toEpochDay())
        for (i in 0 until 12) {
            val date = start.plusDays(i.toLong())
            game.morning(s, date, 0)
            game.walk(s, 7_000, date.toEpochDay(), i * 1_000L + 1)
            repeat(4) {
                val before = game.plan(s).lastOrNull()?.let { it.cum - s.leg } ?: 0
                val mail = s.mail.toList()
                val said = game.moreAdds(s, date)
                assertEquals(mail, s.mail.toList())
                val had = s.bag.size
                game.takeMore(s, date)
                if (said == null) assertEquals(had, s.bag.size)
                else assertEquals("day $i", said, game.plan(s).last().cum - s.leg - before)
            }
        }
    }

    /** #166: a run steps over the days off sick, and doesn't count them. */
    @Test fun sickLeaveKeepsTheRun() {
        assertEquals(3, Honors.streak(setOf(5L, 6L, 9L), 10, setOf(7L, 8L)).now)
        assertEquals(3, Honors.streak(setOf(5L, 6L, 9L), 10, setOf(7L, 8L)).best)
        assertEquals(1, Honors.streak(setOf(5L, 6L, 9L), 10, setOf(7L)).now)
        assertEquals(2, Honors.streak(setOf(5L, 6L), 9, setOf(7L, 8L, 9L)).now)
        assertEquals(0, Honors.streak(emptySet(), 9, setOf(7L, 8L)).best)
        val s = GameState(0)
        SickLeave.open(s, 100, 3)
        assertEquals(102L, SickLeave.until(s, 100))
        SickLeave.close(s, 101)
        assertNull(SickLeave.until(s, 101))
        // the evening before, it's already told of
        assertEquals(100L, SickLeave.until(s, 99))
        assertEquals(setOf(100L), SickLeave.days(s))
        SickLeave.open(s, 101, 1)
        assertEquals(101L, SickLeave.until(s, 100))
    }

    @Test fun keptSheets() = runBlocking {
        val db = PostDb.memory(RuntimeEnvironment.getApplication())
        val post = Post(db, Game(content))
        post.refresh()
        val sheet = Sheet(CalNote("sign", "12-19", Tx("Никола", "Nicholas"), Tx("«Снег» \"и\"", "Snow")), listOf("Анна", "Иван"), null)
        post.keepSheet(20_000, sheet)
        post.keepSheet(20_001, Sheet(null, emptyList(), sheet.sign))
        assertEquals(listOf(20_001L, 20_000L), post.sheets.first().map { it.day })
        assertEquals(sheet, post.sheets.first().last().sheet)
        // a round of the game and a backup leave them where they are
        post.addSteps(100)
        val books = post.snapshot()
        val other = Post(PostDb.memory(RuntimeEnvironment.getApplication()), Game(content))
        other.restore(books)
        assertEquals(post.sheets.first(), other.sheets.first())
        post.dropSheet(20_000)
        assertEquals(listOf(20_001L), post.sheets.first().map { it.day })
    }
}
