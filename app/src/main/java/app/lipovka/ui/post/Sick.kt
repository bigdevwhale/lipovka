package app.lipovka.ui.post

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.lipovka.R
import app.lipovka.container
import app.lipovka.domain.SickLeave
import app.lipovka.ui.Home
import app.lipovka.ui.art.People
import app.lipovka.ui.components.BufImage
import app.lipovka.ui.components.Eyebrow
import app.lipovka.ui.components.Kind
import app.lipovka.ui.components.Panel
import app.lipovka.ui.components.PixelButton
import app.lipovka.ui.components.pixelBox
import app.lipovka.ui.theme.C
import app.lipovka.ui.theme.T
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** Olga Kuznetsova, the village feldsher, who signs the postman off. */
private const val FELDSHER = "olga"

/** "Ill? Take sick leave", under the run of days it keeps whole. */
@Composable
internal fun SickLink(home: Home) {
    var asking by rememberSaveable { mutableStateOf(false) }
    Text(stringResource(R.string.sick_open), style = T.Sub.copy(color = C.blue), modifier = Modifier.clickable { asking = true }.padding(vertical = 6.dp))
    if (asking) SickDialog(home) { asking = false }
}

/** For how many days: Bublik (once he lives at the post office) runs to the Kuznetsovs with a note. */
@Composable
internal fun SickDialog(home: Home, onClose: () -> Unit) {
    val c = LocalContext.current.container
    Dialog(onDismissRequest = onClose) {
        Panel {
            Note(stringResource(if (home.s.has("dog")) R.string.sick_text_dog else R.string.sick_text))
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (n in SickLeave.LENGTHS) PixelButton(pluralStringResource(R.plurals.sick_days, n, n), {
                    c.write { post.change { SickLeave.open(it, home.today, n) } }
                    onClose()
                }, Modifier.fillMaxWidth())
                PixelButton(stringResource(R.string.sick_no), onClose, Modifier.fillMaxWidth(), kind = Kind.GHOST)
            }
        }
    }
}

/** While the leave lasts: until when, and the way back to work. */
@Composable
internal fun SickCard(home: Home) {
    val until = SickLeave.until(home.s, home.today) ?: return
    val c = LocalContext.current.container
    val locale = LocalConfiguration.current.locales[0]
    val date = LocalDate.ofEpochDay(until).format(DateTimeFormatter.ofPattern(if (home.ru) "d MMMM" else "MMMM d", locale))
    Panel {
        Note(stringResource(R.string.sick_on, date))
        Spacer(Modifier.height(10.dp))
        PixelButton(stringResource(R.string.sick_close), { c.write { post.change { SickLeave.close(it, home.today) } } }, Modifier.fillMaxWidth(), kind = Kind.GHOST)
    }
}

@Composable
private fun Note(text: String) = Row {
    val photo = remember { People.photo(FELDSHER) }
    if (photo != null) {
        Box(Modifier.pixelBox(C.light).padding(5.dp)) { BufImage(photo, scale = 2.4.dp) }
        Spacer(Modifier.width(12.dp))
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Eyebrow(stringResource(R.string.sick_title))
        Text(text, style = T.Body)
    }
}
