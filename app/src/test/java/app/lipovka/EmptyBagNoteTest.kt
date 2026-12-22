package app.lipovka

import android.app.NotificationManager
import androidx.test.core.app.ApplicationProvider
import app.lipovka.data.St
import app.lipovka.work.Notes
import app.lipovka.work.TakeMore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** #112: with the last letter handed over, a note offers one more, and its button takes it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru")
class EmptyBagNoteTest {
    @Test fun offersAndTakes() {
        val app = ApplicationProvider.getApplicationContext<LipovkaApp>()
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        val nm = shadowOf(app.getSystemService(NotificationManager::class.java))
        val c = app.container
        val given = runBlocking {
            c.post.tick()
            c.post.change { s -> s.bag.toList().onEach { s.put(it.copy(state = St.SEEN, deliveredAt = System.currentTimeMillis())) } }
        }
        assertTrue(given.isNotEmpty())
        runBlocking { c.settings.update { it.copy(notify = true, notifyEmpty = false) }; Notes.delivered(app, given) }
        assertEquals("off unless asked for", 0, nm.allNotifications.size)
        runBlocking { c.settings.update { it.copy(notifyEmpty = true) }; Notes.delivered(app, given) }
        val note = nm.allNotifications.single()
        assertEquals("Всё разнесено", note.extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("Взять ещё", note.actions.single().title)
        val to = shadowOf(note.actions.single().actionIntent).savedIntent.component!!
        assertEquals(TakeMore::class.java.name, app.packageManager.getReceiverInfo(to, 0).name)
        repeat(2) { runBlocking { Notes.take(app) } }
        assertEquals("В сумке ещё письмо", nm.allNotifications.single().extras.getString(android.app.Notification.EXTRA_TITLE))
        assertEquals("a second tap takes no second letter", 1, c.post.state.value!!.bag.size)
    }
}
