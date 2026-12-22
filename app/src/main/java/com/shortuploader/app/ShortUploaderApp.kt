package com.shortuploader.app

import android.app.Application
import com.shortuploader.app.data.AppDatabase
import com.shortuploader.app.data.SettingsStore
import com.shortuploader.app.upload.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ShortUploaderApp : Application() {
    val db by lazy { AppDatabase.build(this) }
    val settings by lazy { SettingsStore(this) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // सेव किया हुआ समय पढ़कर उसी पर रोज़ का शेड्यूल सेट करें
        scope.launch {
            val time = settings.flow.first().dailyTime
            WorkScheduler.scheduleDaily(this@ShortUploaderApp, time)
        }
    }
}
