package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class BeiApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val classChannel = NotificationChannel(
            CHANNEL_CLASS_REMINDERS,
            getString(R.string.channel_classes_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_classes_desc)
        }
        val taskChannel = NotificationChannel(
            CHANNEL_TASK_EXAMS,
            getString(R.string.channel_tasks_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.channel_tasks_desc)
        }
        manager.createNotificationChannel(classChannel)
        manager.createNotificationChannel(taskChannel)
    }

    companion object {
        const val CHANNEL_CLASS_REMINDERS = "bei_class_reminders"
        const val CHANNEL_TASK_EXAMS = "bei_task_exam_reminders"
    }
}
