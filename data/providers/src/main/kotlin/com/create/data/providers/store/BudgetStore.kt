package com.create.data.providers.store

import android.content.Context
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.create.core.common.result.AppResult
import com.create.core.common.result.runAppResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.first

private val Context.budgetDataStore by preferencesDataStore(name = "budget")

/** Límite diario de gasto en USD (null = sin límite). Configurable en Ajustes. */
interface BudgetStore {

    suspend fun dailyLimitUsd(): Double?

    suspend fun setDailyLimitUsd(value: Double?): AppResult<Unit>
}

class DataStoreBudgetStore @Inject constructor(
    @ApplicationContext private val context: Context,
) : BudgetStore {

    override suspend fun dailyLimitUsd(): Double? =
        context.budgetDataStore.data.first()[KEY_DAILY_LIMIT]

    override suspend fun setDailyLimitUsd(value: Double?): AppResult<Unit> = runAppResult {
        context.budgetDataStore.edit { prefs ->
            if (value == null) prefs.remove(KEY_DAILY_LIMIT) else prefs[KEY_DAILY_LIMIT] = value
        }
    }

    companion object {
        private val KEY_DAILY_LIMIT = doublePreferencesKey("daily_limit_usd")
    }
}
