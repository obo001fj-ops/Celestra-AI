package com.example.ui

import android.app.Application
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "celestra_settings")

/**
 * SettingsViewModel manages user API keys and configurations securely
 * using Android Jetpack DataStore Preferences.
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    private val dataStore = application.dataStore

    companion object {
        val KEY_GEMINI_API = stringPreferencesKey("gemini_api_key")
        val KEY_OPENAI_API = stringPreferencesKey("openai_api_key")
        val KEY_OPENAI_MODEL = stringPreferencesKey("openai_model")
        val KEY_ANTHROPIC_API = stringPreferencesKey("anthropic_api_key")
        val KEY_META_API = stringPreferencesKey("meta_api_key")
        val KEY_TAVILY_API = stringPreferencesKey("tavily_api_key")
        val KEY_SERPER_API = stringPreferencesKey("serper_api_key")
        val KEY_CONSENSUS_MODE = booleanPreferencesKey("consensus_mode")
    }

    val geminiApiKey: StateFlow<String> = dataStore.data.map { preferences ->
        preferences[KEY_GEMINI_API] ?: loadBuildConfigGeminiKey()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, loadBuildConfigGeminiKey())

    val openAiApiKey: StateFlow<String> = dataStore.data.map { preferences ->
        preferences[KEY_OPENAI_API] ?: loadBuildConfigOpenAiKey()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, loadBuildConfigOpenAiKey())

    val openAiModel: StateFlow<String> = dataStore.data.map { preferences ->
        preferences[KEY_OPENAI_MODEL] ?: "gpt-5.4"
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "gpt-5.4")

    val anthropicApiKey: StateFlow<String> = dataStore.data.map { preferences ->
        preferences[KEY_ANTHROPIC_API] ?: ""
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val metaApiKey: StateFlow<String> = dataStore.data.map { preferences ->
        preferences[KEY_META_API] ?: ""
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val tavilyApiKey: StateFlow<String> = dataStore.data.map { preferences ->
        preferences[KEY_TAVILY_API] ?: ""
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val serperApiKey: StateFlow<String> = dataStore.data.map { preferences ->
        preferences[KEY_SERPER_API] ?: ""
    }.stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val isConsensusMode: StateFlow<Boolean> = dataStore.data.map { preferences ->
        preferences[KEY_CONSENSUS_MODE] ?: true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun saveGeminiApiKey(key: String) {
        viewModelScope.launch {
            dataStore.edit { preferences ->
                preferences[KEY_GEMINI_API] = key.trim()
            }
            _statusMessage.value = "Gemini API key securely stored in DataStore."
        }
    }

    fun clearGeminiApiKey() {
        viewModelScope.launch {
            dataStore.edit { preferences ->
                preferences.remove(KEY_GEMINI_API)
            }
            _statusMessage.value = "Gemini API key removed from DataStore."
        }
    }

    fun saveAllKeys(
        geminiKey: String,
        openAiKey: String,
        anthropicKey: String,
        tavilyKey: String,
        serperKey: String,
        metaKey: String = ""
    ) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_GEMINI_API] = geminiKey.trim()
                prefs[KEY_OPENAI_API] = openAiKey.trim()
                prefs[KEY_ANTHROPIC_API] = anthropicKey.trim()
                prefs[KEY_TAVILY_API] = tavilyKey.trim()
                prefs[KEY_SERPER_API] = serperKey.trim()
                prefs[KEY_META_API] = metaKey.trim()
            }
            _statusMessage.value = "All Intelligence keys successfully saved to DataStore."
        }
    }

    fun clearAllKeys() {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs.remove(KEY_GEMINI_API)
                prefs.remove(KEY_OPENAI_API)
                prefs.remove(KEY_ANTHROPIC_API)
                prefs.remove(KEY_TAVILY_API)
                prefs.remove(KEY_SERPER_API)
                prefs.remove(KEY_META_API)
            }
            _statusMessage.value = "All keys cleared from DataStore."
        }
    }

    fun saveOpenAiModel(model: String) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_OPENAI_MODEL] = model
            }
        }
    }

    fun setConsensusMode(enabled: Boolean) {
        viewModelScope.launch {
            dataStore.edit { prefs ->
                prefs[KEY_CONSENSUS_MODE] = enabled
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun loadBuildConfigGeminiKey(): String {
        return ""
    }

    private fun loadBuildConfigOpenAiKey(): String {
        return try {
            val key = BuildConfig::class.java.getField("OPENAI_API_KEY").get(null) as? String
            if (key != null && key != "MY_OPENAI_API_KEY") key else ""
        } catch (_: Exception) {
            ""
        }
    }
}
