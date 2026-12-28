package com.corewatch.companion.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.corewatch.companion.AppViewModel
import com.corewatch.companion.data.Backup
import com.corewatch.companion.data.BackupContent
import com.corewatch.companion.data.BackupFolder
import com.corewatch.companion.data.BackupState
import java.time.LocalDate

/** Saving everything in a file, every week by itself if wanted, and bringing it back. */
@Composable
internal fun BackupPage(vm: AppViewModel) {
    val s by vm.hub.backups.state.collectAsStateWithLifecycle()
    val work by vm.backupWork.collectAsStateWithLifecycle()
    val opened by vm.openedBackup.collectAsStateWithLifecycle()
    val times = rememberTimes()
    val now = rememberNow()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(Backup.MIME)) { it?.let(vm::saveBackup) }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let(vm::setBackupFolder) }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::openBackup) }

    work?.let { SectionCard { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp); Text(it) } } }
    SectionCard {
        Title(if (s.last == 0L) "Your history exists only on this phone" else "Last backup")
        if (s.last > 0) { ValueText(times.full(s.last)); if (now - s.last > 60 * BackupState.DAY) Text("That was a while ago. Time for a new one.") }
        Text("A backup is one file with everything in it: all readings from the watch, all you wrote down, your routes, the results of each day, your goals and settings.")
        Button({ save.launch(Backup.name(LocalDate.now())) }, Modifier.fillMaxWidth(), enabled = work == null) { Text("Save a backup") }
        Dim("The file isn't encrypted: whoever has it can read your health data and see where you walked. Keep it where only you get to it, for example on your computer or in your own cloud folder.")
    }
    SectionCard {
        Title("Every week by itself")
        if (s.folder == null) {
            Text("Choose a folder once. The app then puts a new copy there every ${BackupFolder.EVERY_DAYS} days and keeps the last ${BackupFolder.KEEP}.")
            OutlinedButton({ folder.launch(null) }, enabled = work == null) { Text("Choose a folder") }
            Dim("A folder that is also on another device protects you when the phone is lost. A memory card or a cloud app that offers folders works too.")
        } else {
            SummaryRow("Folder", s.folder!!)
            SummaryRow("Last copy", if (s.lastAuto == 0L) "in a minute" else times.full(s.lastAuto))
            s.error?.let { Text("The last try failed: $it. The app tries again every hour. If this stays, choose the folder again.", color = ink(PoorRed)) }
            Row { TextButton({ folder.launch(null) }) { Text("Other folder") }; TextButton(vm.hub.backups::stop) { Text("Stop") } }
        }
    }
    SectionCard {
        Title("Bring a backup back")
        Text("On a new phone, or when something got lost. What is already here stays; only what is missing is added.")
        OutlinedButton({ open.launch(arrayOf(Backup.MIME, "application/octet-stream", "application/x-zip-compressed")) }, enabled = work == null) { Text("Open a backup file") }
        Dim("The watch itself has to be chosen again on a new phone: My Watch, General, Scan nearby. Before that, disconnect it on the old one.")
    }
    opened?.let { RestoreDialog(it, times, { vm.openedBackup.value = null }) { settings -> vm.restoreBackup(it, settings) } }
}

@Composable
private fun RestoreDialog(c: BackupContent, times: Times, onDismiss: () -> Unit, onRestore: (Boolean) -> Unit) {
    var settings by remember { mutableStateOf(true) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Backup from ${times.day(c.info.made)}") },
        text = {
            androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SummaryRow("Readings", "%,d".format(c.readings.size))
                c.info.first?.let { a -> SummaryRow("From", times.day(a)); SummaryRow("To", times.day(c.info.last ?: a)) }
                SummaryRow("Your notes and entries", "%,d".format(c.logs.size))
                SummaryRow("Results of days", "%,d".format(c.days.size))
                if (c.broken > 0) Dim("${c.broken} ${if (c.broken == 1) "line" else "lines"} can't be read and will be left out.")
                if (c.settings.isNotEmpty()) SwitchRow("Goals and settings too", "Replaces the ones on this phone: goals, details about you, medicines, habits and reminders.", settings) { settings = it }
            }
        },
        confirmButton = { TextButton({ onRestore(settings && c.settings.isNotEmpty()) }) { Text("Bring back") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/** On the Today tab, once there is something to lose. */
@Composable
internal fun BackupHint(vm: AppViewModel, open: (String) -> Unit) {
    val s by vm.hub.backups.state.collectAsStateWithLifecycle()
    if (!s.needed(rememberNow())) return
    SectionCard {
        Title("Your history exists only on this phone")
        Text("If the phone breaks or gets lost, it is gone. A backup takes a minute, and after that the app can do it by itself every week.")
        Row { TextButton({ open("backup") }) { Text("Make a backup") }; TextButton(vm.hub.backups::later) { Text("Not now") } }
    }
}
