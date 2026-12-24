package com.peachtrainer.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import com.peachtrainer.app.data.Backup
import com.peachtrainer.app.data.PeachDatabase
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.feedback.GitHub
import com.peachtrainer.app.feedback.Outbox
import com.peachtrainer.app.lessons.Lesson
import com.peachtrainer.app.lessons.parseLessons
import com.peachtrainer.app.music.Skill
import com.peachtrainer.app.sound.SamplePlayer
import com.peachtrainer.app.sound.SoundPlayer
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class PeachApp : Application() {
    private val backup by lazy { Backup(this) }
    private val database by lazy {
        backup.useImported()
        backup.beforeUpgrade()
        Room.databaseBuilder(this, PeachDatabase::class.java, PeachDatabase.FILE_NAME).build()
    }
    val repository by lazy { Repository(database.dao()) }
    val outbox by lazy { Outbox(File(noBackupFilesDir, "feedback"), BuildConfig.GITHUB_KEY.ifEmpty { null }?.let { GitHub(it) }) }
    val player: SoundPlayer by lazy { SamplePlayer(assets) }

    suspend fun installLessons() = repository.installLessons(BuildConfig.VERSION_NAME, ::shippedLessons)

    private fun shippedLessons(): List<Lesson> = Skill.entries.flatMap { skill ->
        parseLessons(assets.open("lessons/${skill.name.lowercase()}.json").bufferedReader().use { it.readText() })
    }

    suspend fun exportTo(target: Uri) = withContext(Dispatchers.IO) {
        val output = contentResolver.openOutputStream(target, "wt") ?: throw IOException("That place can’t be written to.")
        output.use { backup.export(database, it) }
    }

    /** Replaces everything in the app with the backup, then starts the app again. */
    suspend fun importFrom(source: Uri) {
        withContext(Dispatchers.IO) {
            val input = contentResolver.openInputStream(source) ?: throw IOException("That file can’t be opened.")
            input.use(backup::import)
        }
        val main = checkNotNull(packageManager.getLaunchIntentForPackage(packageName)?.component)
        startActivity(Intent.makeRestartActivityTask(main))
        Runtime.getRuntime().exit(0)
    }
}
