package com.expensetracker.app.data

import android.content.ContentValues
import android.content.Context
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
 * Exports a backup copy of `expense_tracker.db` into `Downloads/expense-tracker/`.
 */
object DatabaseBackupExporter {

    private const val BACKUP_SUBDIR = "expense-tracker"

    suspend fun exportToDownloads(context: Context): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dbFile = context.getDatabasePath(ExpenseDatabaseHelper.DATABASE_NAME)
            if (!dbFile.exists()) {
                error("Database file does not exist yet")
            }

            // Flush any pending WAL frames before copying the raw .db file
            runCatching {
                ExpenseDatabaseHelper(context).writableDatabase
                    .rawQuery("PRAGMA wal_checkpoint(FULL)", null)
                    .use { it.moveToFirst() }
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
}
