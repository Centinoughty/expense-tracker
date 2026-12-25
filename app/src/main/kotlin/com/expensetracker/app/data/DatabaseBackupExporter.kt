package com.expensetracker.app.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exports and stages `.db` backup files for `expense_tracker.db`.
 */
object DatabaseBackupExporter {

    private const val BACKUP_SUBDIR = "expense-tracker"
    private val SQLITE_HEADER = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    suspend fun exportToDownloads(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dbFile = context.getDatabasePath(ExpenseDatabaseHelper.DATABASE_NAME)
            if (!dbFile.exists()) {
                error("Database file does not exist yet")
            }

            // Flush any pending WAL frames before copying the raw .db file
            runCatching {
                ExpenseDatabaseHelper(context).use { helper ->
                    helper.writableDatabase
                        .rawQuery("PRAGMA wal_checkpoint(FULL)", null)
                        .use { it.moveToFirst() }
                }
            }

            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val exportFileName = "expense_tracker_$timestamp.db"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/$BACKUP_SUBDIR"
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, exportFileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
                    put(MediaStore.Downloads.RELATIVE_PATH, relativePath)
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error("Unable to create backup file in Downloads/$BACKUP_SUBDIR")

                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(dbFile).use { input ->
                            input.copyTo(out)
                        }
                    } ?: error("Unable to write backup file")

                    val doneValues = ContentValues().apply {
                        put(MediaStore.Downloads.IS_PENDING, 0)
                    }
                    resolver.update(uri, doneValues, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                "Downloads/$BACKUP_SUBDIR/$exportFileName"
            } else {
                @Suppress("DEPRECATION")
                val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                val targetDir = File(downloadsDir, BACKUP_SUBDIR)
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    error("Unable to create Downloads/$BACKUP_SUBDIR directory")
                }
                val destFile = File(targetDir, exportFileName)
                FileInputStream(dbFile).use { input ->
                    FileOutputStream(destFile).use { out ->
                        input.copyTo(out)
                    }
                }
                "Downloads/$BACKUP_SUBDIR/$exportFileName"
            }
        }
    }

    /**
     * Copies a user-selected backup document [uri] into a temporary cache file and validates
     * its SQLite header before repository import runs.
     */
    suspend fun stageImportFromUri(context: Context, uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val stagedFile = File(context.cacheDir, "pending_import_${System.currentTimeMillis()}.db")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val headerBuffer = ByteArray(SQLITE_HEADER.size)
                    var readTotal = 0
                    while (readTotal < headerBuffer.size) {
                        val n = input.read(headerBuffer, readTotal, headerBuffer.size - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    if (readTotal < SQLITE_HEADER.size || !headerBuffer.contentEquals(SQLITE_HEADER)) {
                        error("Selected file is not a valid SQLite backup")
                    }

                    FileOutputStream(stagedFile).use { out ->
                        out.write(headerBuffer, 0, readTotal)
                        input.copyTo(out)
                    }
                } ?: error("Unable to open selected backup file")

                if (stagedFile.length() < 100L) {
                    error("Selected backup file is empty or incomplete")
                }
                stagedFile
            } catch (t: Throwable) {
                stagedFile.delete()
                throw t
            }
        }
    }
}
