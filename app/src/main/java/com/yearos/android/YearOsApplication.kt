package com.yearos.android

import android.app.Application
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.repository.YearOsRepository
import com.yearos.android.worker.YearOsNotificationHelper

class YearOsApplication : Application() {
    val database: YearOsDatabase by lazy { YearOsDatabase.getInstance(this) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
    val repository: YearOsRepository by lazy { YearOsRepository(database, preferencesRepository, this) }

    override fun onCreate() {
        super.onCreate()
        YearOsNotificationHelper.ensureChannels(this)
    }
}
