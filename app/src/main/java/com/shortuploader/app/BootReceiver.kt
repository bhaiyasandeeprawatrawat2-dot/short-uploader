package com.shortuploader.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.shortuploader.app.upload.WorkScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val time = (context.applicationContext as ShortUploaderApp)
                        .settings.flow.first().dailyTime
                    WorkScheduler.scheduleDaily(context, time)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
