package com.peachtrainer.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** Copies the database file out of and into the app's private folder. */
class Backup(private val context: Context) {
    private val file: File get() = context.getDatabasePath(PeachDatabase.FILE_NAME)

    /** Keeps a copy of the old file before an app update changes the database structure. */
    fun beforeUpgrade() {
        if (!file.exists()) return
        val version = open(file).use { database ->
            if (database.version < PeachDatabase.VERSION) database.mergeLog()
            database.version
        }
        if (version < PeachDatabase.VERSION) file.copyTo(File(file.parentFile, "peach-v$version.db"), overwrite = true)
    }

    fun export(database: PeachDatabase, output: OutputStream) {
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        file.inputStream().use { it.copyTo(output) }
    }

    /** Checks a backup and puts it in a waiting place. [useImported] swaps it in at the next start. */
    fun import(input: InputStream) {
        val candidate = File(context.cacheDir, "import.db")
        try {
            candidate.outputStream().use { input.copyTo(it) }
            if (!isBackup(candidate)) throw IOException("That file isn’t a Peach Trainer backup from this version or an older one.")
            candidate.copyTo(waiting, overwrite = true)
        } finally {
            deleteDatabase(candidate)
        }
    }

    /** Has to run before the database is opened. */
    fun useImported() {
        if (!waiting.exists()) return
        deleteDatabase(file)
        waiting.copyTo(file, overwrite = true)
        waiting.delete()
    }

    private val waiting: File get() = File(context.noBackupFilesDir, "imported.db")

    private fun isBackup(candidate: File): Boolean = try {
        open(candidate).use { database ->
            // Fails if one of the tables is missing.
            database.rawQuery("SELECT 1 FROM answers, lesson_progress, settings LIMIT 1", null).use { it.moveToFirst() }
            database.version in 1..PeachDatabase.VERSION
        }
    } catch (e: SQLiteException) {
        false
    }

    private fun open(file: File) = SQLiteDatabase.openDatabase(
        file.path, null, SQLiteDatabase.OPEN_READWRITE,
        // Android's own handler would delete a file it can't read.
    ) { }

    private fun SQLiteDatabase.mergeLog() = rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }

    private fun deleteDatabase(file: File) = SQLiteDatabase.deleteDatabase(file)
}
