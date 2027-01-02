package com.example

import android.graphics.Color
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.TempoApp
import com.example.ui.TempoTab
import com.example.ui.theme.TempoTheme
import com.example.widget.TempoWidget
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.security.AppSecurityPreferences
import com.example.security.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private val shortcutTab = androidx.compose.runtime.mutableStateOf(TempoTab.GOALS)
    private val biometricLockEnabled = androidx.compose.runtime.mutableStateOf(false)
    private val biometricUnlocked = androidx.compose.runtime.mutableStateOf(true)
    private val biometricAvailable = androidx.compose.runtime.mutableStateOf(false)
    private val themeMode = androidx.compose.runtime.mutableStateOf(AppThemeMode.SYSTEM)
    private val dynamicColorEnabled = androidx.compose.runtime.mutableStateOf(true)
    private lateinit var securityPreferences: AppSecurityPreferences
    private lateinit var biometricPrompt: BiometricPrompt
    private var authenticationPromptShowing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        acceptShortcutIntent(intent)
        lifecycleScope.launch(Dispatchers.IO) {
            updateShortcuts()
        }
        securityPreferences = AppSecurityPreferences(this)
        biometricLockEnabled.value = securityPreferences.biometricLockEnabled
        biometricUnlocked.value = !biometricLockEnabled.value
        themeMode.value = securityPreferences.themeMode
        dynamicColorEnabled.value = securityPreferences.dynamicColorEnabled
        refreshBiometricAvailability()
        biometricPrompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authenticationPromptShowing = false
                    biometricUnlocked.value = true
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authenticationPromptShowing = false
                }
            },
        )
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )

        val container = (application as TempoApplication).container

        setContent {
            val viewModel: MainViewModel = viewModel(
                factory = MainViewModel.Factory(
                    repository = container.repository,
                    sleepController = container.sleepTrackerController,
                    mediaSessionReader = container.mediaSessionReader,
                ),
            )
            val darkTheme = when (themeMode.value) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            TempoTheme(
                darkTheme = darkTheme,
                dynamicColor = dynamicColorEnabled.value,
            ) {
                TempoApp(
                    viewModel = viewModel,
                    initialTab = shortcutTab.value,
                    themeMode = themeMode.value,
                    dynamicColorEnabled = dynamicColorEnabled.value,
                    onThemeModeChange = ::setThemeMode,
                    onDynamicColorChange = ::setDynamicColorEnabled,
                    biometricLockEnabled = biometricLockEnabled.value,
                    biometricUnlocked = biometricUnlocked.value,
                    biometricAvailable = biometricAvailable.value,
                    onBiometricLockChange = ::setBiometricLockEnabled,
                    onUnlockRequested = ::authenticateUser,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptShortcutIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshBiometricAvailability()
        if (biometricLockEnabled.value && !biometricUnlocked.value) {
            authenticateUser()
        }
        lifecycleScope.launch {
            TempoWidget.refresh(applicationContext)
        }
    }

    override fun onPause() {
        if (biometricLockEnabled.value) {
            biometricUnlocked.value = false
            authenticationPromptShowing = false
        }
        super.onPause()
    }

    private fun refreshBiometricAvailability() {
        biometricAvailable.value =
            BiometricManager.from(this).canAuthenticate(authenticatorTypes()) ==
                BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun setThemeMode(mode: AppThemeMode) {
        securityPreferences.themeMode = mode
        themeMode.value = mode
    }

    private fun setDynamicColorEnabled(enabled: Boolean) {
        securityPreferences.dynamicColorEnabled = enabled
        dynamicColorEnabled.value = enabled
    }

    private fun setBiometricLockEnabled(enabled: Boolean) {
        if (enabled && !biometricAvailable.value) return
        securityPreferences.biometricLockEnabled = enabled
        biometricLockEnabled.value = enabled
        biometricUnlocked.value = !enabled
        if (enabled) authenticateUser()
    }

    private fun authenticateUser() {
        if (!biometricLockEnabled.value || authenticationPromptShowing || !biometricAvailable.value) return
        val promptInfoBuilder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.app_lock_prompt_title))
            .setSubtitle(getString(R.string.app_lock_prompt_message))
            .setAllowedAuthenticators(authenticatorTypes())
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            promptInfoBuilder.setNegativeButtonText(getString(R.string.action_cancel))
        }
        val promptInfo = promptInfoBuilder.build()
        authenticationPromptShowing = true
        biometricPrompt.authenticate(promptInfo)
    }

    private fun authenticatorTypes(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        } else {
            BiometricManager.Authenticators.BIOMETRIC_STRONG
        }

    private fun tabFromIntent(intent: Intent?): TempoTab =
        intent?.getStringExtra(EXTRA_SHORTCUT_TAB)
            ?.let { name -> TempoTab.entries.firstOrNull { it.name == name } }
            ?: TempoTab.GOALS

    private fun acceptShortcutIntent(intent: Intent?) {
        val tab = tabFromIntent(intent)
        shortcutTab.value = tab
        if (intent?.hasExtra(EXTRA_SHORTCUT_TAB) == true &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.N_MR1
        ) {
            lifecycleScope.launch(Dispatchers.IO) {
                getSystemService(ShortcutManager::class.java)
                    .reportShortcutUsed("open_${tab.name.lowercase()}")
            }
        }
    }

    private fun updateShortcuts() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) return
        val shortcutManager = getSystemService(ShortcutManager::class.java)
        val tabs = listOf(
            TempoTab.GOALS to R.string.shortcut_open_goals,
            TempoTab.TRACKERS to R.string.shortcut_open_trackers,
            TempoTab.SLEEP to R.string.shortcut_open_sleep,
            TempoTab.RECORDS to R.string.shortcut_open_records,
        )
        shortcutManager.setDynamicShortcuts(
            tabs.map { (tab, labelRes) ->
                ShortcutInfo.Builder(this, "open_${tab.name.lowercase()}")
                    .setShortLabel(getString(tab.labelRes))
                    .setLongLabel(getString(labelRes))
                    .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
                    .setIntent(
                        Intent(this, MainActivity::class.java)
                            .setAction(Intent.ACTION_VIEW)
                            .putExtra(EXTRA_SHORTCUT_TAB, tab.name),
                    )
                    .build()
            },
        )
    }

    companion object {
        const val EXTRA_SHORTCUT_TAB = "com.example.extra.SHORTCUT_TAB"
    }
}
