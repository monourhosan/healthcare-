package com.corewatch.companion.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.IOException
import java.io.OutputStream

/** What the backup page and the hint on the Today tab need to know. Times are epoch ms, 0 = never. */
data class BackupState(val folder: String?, /** The last backup of either kind. */ val last: Long, val lastAuto: Long, val error: String?, val hintAfter: Long) {
    /** Nothing protects the data: worth a word on the Today tab, but not every day. */
    fun needed(now: Long) = folder == null && now - last > 60 * DAY && now > hintAfter

    companion object { const val DAY = 86_400_000L }
}

/**
 * The weekly copy in a folder that the user picked, anywhere the phone can write to. The app sees that folder only, and
 * removes nothing from it but its own older copies.
 */
class BackupFolder(private val context: Context, private val prefs: AppPrefs) {
    val state = MutableStateFlow(read())
    private fun read() = BackupState(prefs.backupFolder.takeIf { it.isNotEmpty() }?.let { name(Uri.parse(it)) }, prefs.lastBackup, prefs.lastAutoBackup, prefs.backupError, prefs.backupHintAfter)
    private fun changed() { state.value = read() }

    fun choose(tree: Uri) {
        context.contentResolver.takePersistableUriPermission(tree, FLAGS)
        if (tree.toString() != prefs.backupFolder) { stop(); prefs.backupFiles = emptyList() }
        prefs.backupFolder = tree.toString()
        prefs.lastAutoBackup = 0
        changed()
    }

    /** No more automatic copies. The files stay where they are. */
    fun stop() {
        prefs.backupFolder.takeIf { it.isNotEmpty() }?.let { runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(it), FLAGS) } }
        prefs.backupFolder = ""
        prefs.backupError = null
        changed()
    }

    fun later() { prefs.backupHintAfter = System.currentTimeMillis() + 30 * BackupState.DAY; changed() }

    /** To be called after every backup that worked. */
    fun saved(auto: Boolean) {
        val now = System.currentTimeMillis()
        prefs.lastBackup = now
        if (auto) prefs.lastAutoBackup = now
        prefs.backupError = null
        changed()
    }

    fun due(now: Long) = prefs.backupFolder.isNotEmpty() && now - prefs.lastAutoBackup >= EVERY_DAYS * BackupState.DAY

    /** Writes a new copy with [write] and then removes the oldest of its own. */
    suspend fun copy(fileName: String, write: suspend (OutputStream) -> Unit) {
        val resolver = context.contentResolver
        val tree = Uri.parse(prefs.backupFolder)
        prefs.backupPending.takeIf { it.isNotEmpty() }?.let { runCatching { DocumentsContract.deleteDocument(resolver, Uri.parse(it)) } }
        var file: Uri? = null
        try {
            val dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            file = DocumentsContract.createDocument(resolver, dir, Backup.MIME, fileName) ?: throw IOException("the folder doesn't take files")
            prefs.backupPending = file.toString()
            write(resolver.openOutputStream(file) ?: throw IOException("the file can't be written"))
        } catch (e: Exception) {
            // Half a file would look like a backup and not be one.
            file?.let { f -> runCatching { DocumentsContract.deleteDocument(resolver, f) } }
            prefs.backupPending = ""
            if (e is kotlinx.coroutines.CancellationException) throw e
            Log.w("CoreWatch", "Automatic backup failed", e)
            prefs.backupError = e.message ?: "unknown reason"
            changed()
            return
        }
        prefs.backupPending = ""
        val mine = prefs.backupFiles + file.toString()
        mine.dropLast(KEEP).forEach { runCatching { DocumentsContract.deleteDocument(resolver, Uri.parse(it)) } }
        prefs.backupFiles = mine.takeLast(KEEP)
        saved(auto = true)
    }

    private fun name(tree: Uri): String = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        context.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: tree.lastPathSegment?.substringAfterLast(':')?.ifEmpty { null } ?: "the chosen folder"

    companion object {
        const val EVERY_DAYS = 7
        const val KEEP = 4
        private const val FLAGS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
