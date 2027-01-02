package com.example.security

import android.content.Context
import androidx.core.content.edit

enum class AppThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

class AppSecurityPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    var biometricLockEnabled: Boolean
        get() = preferences.getBoolean(KEY_BIOMETRIC_LOCK_ENABLED, false)
        set(value) {
            preferences.edit { putBoolean(KEY_BIOMETRIC_LOCK_ENABLED, value) }
        }

    var themeMode: AppThemeMode
        get() = preferences.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.name)
            ?.let { raw -> AppThemeMode.entries.firstOrNull { it.name == raw } }
            ?: AppThemeMode.SYSTEM
        set(value) {
            preferences.edit { putString(KEY_THEME_MODE, value.name) }
        }

    var dynamicColorEnabled: Boolean
        get() = preferences.getBoolean(KEY_DYNAMIC_COLOR_ENABLED, true)
        set(value) {
            preferences.edit { putBoolean(KEY_DYNAMIC_COLOR_ENABLED, value) }
        }

    private companion object {
        const val PREFERENCES_NAME = "app_security"
        const val KEY_BIOMETRIC_LOCK_ENABLED = "biometric_lock_enabled"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_DYNAMIC_COLOR_ENABLED = "dynamic_color_enabled"
    }
}
