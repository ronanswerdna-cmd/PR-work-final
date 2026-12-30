package com.example.data

import android.content.Context
import com.example.domain.EngineConfig
import com.example.domain.TaskMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

class PreferencesRepository(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("prwork_prefs", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<EngineConfig> = _config.asStateFlow()

    init {
        if (!prefs.contains(KEY_ADMIN_HASH)) {
            prefs.edit().putString(KEY_ADMIN_HASH, sha256(DEFAULT_ADMIN_PASS)).apply()
        }
    }

    private fun loadConfig(): EngineConfig {
        val saved = prefs.getString(KEY_TASK_MODE, null)
        val mode = TaskMode.entries.firstOrNull { it.name == saved } ?: DEFAULT_MODE
        return EngineConfig(
            taskMode = mode,
            dataSaverEnabled = prefs.getBoolean(KEY_DATA_SAVER, true),
            useSoftwareRendering = prefs.getBoolean(KEY_SOFTWARE_RENDER, false)
        )
    }

    fun updateTaskMode(mode: TaskMode) {
        prefs.edit().putString(KEY_TASK_MODE, mode.name).apply()
        _config.value = _config.value.copy(taskMode = mode)
    }

    fun setDataSaverEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DATA_SAVER, enabled).apply()
        _config.value = _config.value.copy(dataSaverEnabled = enabled)
    }

    fun setUseSoftwareRendering(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SOFTWARE_RENDER, enabled).apply()
        _config.value = _config.value.copy(useSoftwareRendering = enabled)
    }

    fun verifyAdminPassword(candidate: String): Boolean {
        val stored = prefs.getString(KEY_ADMIN_HASH, null) ?: return false
        return stored == sha256(candidate.trim())
    }

    fun updateAdminPassword(newPassword: String): Boolean {
        if (newPassword.trim().length < 4) return false
        prefs.edit().putString(KEY_ADMIN_HASH, sha256(newPassword.trim())).apply()
        return true
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("prwork_salt::$input".toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val KEY_TASK_MODE = "task_mode"
        private const val KEY_DATA_SAVER = "data_saver"
        private const val KEY_SOFTWARE_RENDER = "software_render"
        private const val KEY_ADMIN_HASH = "admin_hash"
        private const val DEFAULT_ADMIN_PASS = "admin1234"

        // Première entrée de l'enum : ne casse pas si une entrée est renommée.
        private val DEFAULT_MODE = TaskMode.entries.first()
    }
}
