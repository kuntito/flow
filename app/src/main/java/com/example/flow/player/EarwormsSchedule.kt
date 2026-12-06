package com.example.flow.player

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * remembers the last calendar day earworms were fetched,
 * so they're fetched at most once a day.
 */
class EarwormsSchedule(
    private val appContext: Context,
) {
    private fun today(): String {
        return LocalDate.now().toString()
    }

    suspend fun hasRunToday(): Boolean {
        val prefs = appContext.settingsDataStore.data.first()
        val lastRunDate = prefs[KEY_LAST_RUN_DATE]

        return lastRunDate == today()
    }

    suspend fun markRunToday() {
        appContext.settingsDataStore.edit { prefs ->
            prefs[KEY_LAST_RUN_DATE] = today()
        }
    }

    companion object {
        private val KEY_LAST_RUN_DATE = stringPreferencesKey(
            "earworms_last_run_date"
        )
    }
}