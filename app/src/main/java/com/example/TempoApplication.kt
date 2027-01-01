package com.example

import android.app.Application
import com.example.data.TempoDatabase
import com.example.data.TempoRepository
import com.example.sleep.SleepTrackerController
import com.example.media.MediaSessionReader

class AppContainer(application: Application) {
    val database: TempoDatabase by lazy { TempoDatabase.getInstance(application) }

    val repository: TempoRepository by lazy {
        TempoRepository(
            goalDao = database.goalDao(),
            goalEventDao = database.goalEventDao(),
            trackerDao = database.trackerDao(),
            trackerEventDao = database.trackerEventDao(),
            sleepSessionDao = database.sleepSessionDao(),
        )
    }

    val sleepTrackerController: SleepTrackerController by lazy {
        SleepTrackerController(application, repository)
    }

    val mediaSessionReader: MediaSessionReader by lazy {
        MediaSessionReader(application)
    }
}

class TempoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
