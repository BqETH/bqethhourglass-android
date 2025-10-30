package com.example.bqethhourglass

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "hourglass_preferences")

class PreferencesManager(private val context: Context) {
    private val addressKey = stringPreferencesKey("saved_address")
    
    val savedAddress: Flow<String?> = context.dataStore.data.map { preferences ->
        preferences[addressKey]
    }
    
    suspend fun saveAddress(address: String) {
        context.dataStore.edit { preferences ->
            preferences[addressKey] = address
        }
    }
    
    suspend fun clearAddress() {
        context.dataStore.edit { preferences ->
            preferences.remove(addressKey)
        }
    }
}


