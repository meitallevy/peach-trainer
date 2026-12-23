package com.peachtrainer.app

import android.app.Application
import androidx.room.Room
import com.peachtrainer.app.data.PeachDatabase
import com.peachtrainer.app.data.Repository
import com.peachtrainer.app.lessons.parseLessons
import com.peachtrainer.app.sound.PianoPlayer
import com.peachtrainer.app.sound.SoundPlayer
import com.peachtrainer.app.update.Updater
import com.peachtrainer.app.update.Version

class PeachApp : Application() {
    private val database by lazy {
        Room.databaseBuilder(this, PeachDatabase::class.java, PeachDatabase.FILE_NAME).build()
    }
    val repository by lazy { Repository(database.dao()) }
    val player: SoundPlayer by lazy { PianoPlayer(assets) }
    val updater by lazy {
        Updater(this, BuildConfig.UPDATE_REPO, checkNotNull(Version.parse(BuildConfig.VERSION_NAME)))
    }

    suspend fun installLessons() = repository.installLessons(BuildConfig.VERSION_NAME) {
        parseLessons(assets.open("lessons/notes.json").bufferedReader().use { it.readText() })
    }
}
