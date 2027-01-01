package com.example.security

import android.content.Context
import androidx.core.content.edit

class AppSecurityPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    var biometricLockEnabled: Boolean
        get() = preferences.getBoolean(KEY_BIOMETRIC_LOCK_ENABLED, false)
        set(value) {
            preferences.edit { putBoolean(KEY_BIOMETRIC_LOCK_ENABLED, value) }
        }

    private companion object {
        const val PREFERENCES_NAME = "app_security"
        const val KEY_BIOMETRIC_LOCK_ENABLED = "biometric_lock_enabled"
    }
}
