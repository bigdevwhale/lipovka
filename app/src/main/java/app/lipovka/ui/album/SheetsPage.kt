package app.lipovka.ui.album

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lipovka.R
import app.lipovka.container
import app.lipovka.data.KeptSheet
import app.lipovka.ui.Home
import app.lipovka.ui.components.Eyebrow
import app.lipovka.ui.components.pixelBox
import app.lipovka.ui.theme.C
import app.lipovka.ui.theme.T
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** The tear-off calendar's sheets put aside to read again, the newest first. */
@Composable
fun SheetsPage(home: Home) {
    val c = LocalContext.current.container
    val kept by c.post.sheets.collectAsState(initial = null)
    val list = kept ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.sheets_title), style = T.Display.copy(color = C.paper))
        if (list.isEmpty()) Text(stringResource(R.string.sheets_empty), style = T.Sub.copy(color = C.paper2))
        for (k in list) Leaf(home, k) { c.write { post.dropSheet(k.day) } }
        Spacer(Modifier.height(12.dp))
    }
}

/** One sheet as it was torn off: the holes of the perforation along the top, the big day, and what it said. */
@Composable
private fun Leaf(home: Home, k: KeptSheet, onDrop: () -> Unit) {
    val ru = home.ru
    val locale = LocalConfiguration.current.locales[0]
    val date = LocalDate.ofEpochDay(k.day)
    val ink = if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) C.red else C.ink
    Column(Modifier.fillMaxWidth().pixelBox(C.light)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(16) { Box(Modifier.size(6.dp).background(C.greenDeep)) }
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(date.dayOfMonth.toString(), style = T.Display.copy(color = ink, fontSize = T.Display.fontSize * 2, lineHeight = T.Display.lineHeight * 2))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    // the month the way it goes with the day: "17 декабря"
                    Text(date.format(DateTimeFormatter.ofPattern(if (ru) "d MMMM" else "MMMM d", locale)), style = T.Heading.copy(color = ink))
                    Text(date.format(DateTimeFormatter.ofPattern("EEEE, yyyy", locale)), style = T.Small)
                }
            }
            k.sheet.sign?.let { s ->
                if (s.title(ru).isNotBlank()) Text(s.title(ru), style = T.Heading.copy(color = C.blue))
                Text(if (ru) "«${s.text(ru)}»" else "“${s.text(ru)}”", style = T.Letter)
            }
            if (ru && k.sheet.names.isNotEmpty()) Text(stringResource(R.string.cal_names) + ": " + k.sheet.names.joinToString(", "), style = T.Small)
            k.sheet.tip?.let { t ->
                Eyebrow(stringResource(R.string.cal_back))
                Text(t.title(ru), style = T.Heading.copy(color = C.blue))
                Text(t.text(ru), style = T.Letter)
            }
            Text(stringResource(R.string.sheet_drop), style = T.Small.copy(color = C.blue), modifier = Modifier.align(Alignment.End).clickable(onClick = onDrop).padding(vertical = 6.dp))
        }
    }
}
