package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "bei_settings")

data class ReminderSettings(
    val remindersEnabled: Boolean = true,
    val classLeadMinutes: Int = 15,
    val assignmentLeadHours: Int = 24,
    val examLeadDays: Int = 3
)

data class CloudSyncSettings(
    val autoSyncEnabled: Boolean = true,
    val lastSyncMillis: Long = 0L,
    val lastSyncStatus: String = "Not synced yet"
)

@Singleton
class UserPreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private object Keys {
        val REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        val CLASS_LEAD_MINUTES = intPreferencesKey("class_lead_minutes")
        val ASSIGNMENT_LEAD_HOURS = intPreferencesKey("assignment_lead_hours")
        val EXAM_LEAD_DAYS = intPreferencesKey("exam_lead_days")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val LAST_SYNC_MILLIS = longPreferencesKey("last_sync_millis")
        val LAST_SYNC_STATUS = stringPreferencesKey("last_sync_status")
    }

    val reminderSettings: Flow<ReminderSettings> = context.dataStore.data.map { prefs ->
        ReminderSettings(
            remindersEnabled = prefs[Keys.REMINDERS_ENABLED] ?: true,
            classLeadMinutes = prefs[Keys.CLASS_LEAD_MINUTES] ?: 15,
            assignmentLeadHours = prefs[Keys.ASSIGNMENT_LEAD_HOURS] ?: 24,
            examLeadDays = prefs[Keys.EXAM_LEAD_DAYS] ?: 3
        )
    }

    val cloudSyncSettings: Flow<CloudSyncSettings> = context.dataStore.data.map { prefs ->
        CloudSyncSettings(
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            lastSyncMillis = prefs[Keys.LAST_SYNC_MILLIS] ?: 0L,
            lastSyncStatus = prefs[Keys.LAST_SYNC_STATUS] ?: "Not synced yet"
        )
    }

    suspend fun updateReminderSettings(settings: ReminderSettings) {
        context.dataStore.edit { prefs ->
            prefs[Keys.REMINDERS_ENABLED] = settings.remindersEnabled
            prefs[Keys.CLASS_LEAD_MINUTES] = settings.classLeadMinutes.coerceIn(5, 180)
            prefs[Keys.ASSIGNMENT_LEAD_HOURS] = settings.assignmentLeadHours.coerceIn(1, 168)
            prefs[Keys.EXAM_LEAD_DAYS] = settings.examLeadDays.coerceIn(1, 30)
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUTO_SYNC_ENABLED] = enabled
        }
    }

    suspend fun updateSyncStatus(millis: Long, status: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_MILLIS] = millis
            prefs[Keys.LAST_SYNC_STATUS] = status
        }
    }
}
