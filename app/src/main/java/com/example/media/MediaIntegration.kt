package com.example.media

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import java.net.URI
import java.net.URISyntaxException

const val SPOTIFY_PACKAGE = "com.spotify.music"

class MediaPreferences(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    var autoPauseEnabled: Boolean
        get() = preferences.getBoolean(KEY_AUTO_PAUSE_ENABLED, false)
        set(value) {
            preferences.edit { putBoolean(KEY_AUTO_PAUSE_ENABLED, value) }
        }

    var quietDelayMinutes: Int
        get() = preferences.getInt(KEY_QUIET_DELAY_MINUTES, DEFAULT_QUIET_DELAY_MINUTES)
            .coerceIn(MIN_QUIET_DELAY_MINUTES, MAX_QUIET_DELAY_MINUTES)
        set(value) {
            preferences.edit {
                putInt(
                    KEY_QUIET_DELAY_MINUTES,
                    value.coerceIn(MIN_QUIET_DELAY_MINUTES, MAX_QUIET_DELAY_MINUTES),
                )
            }
        }

    var pauseRemotePlayback: Boolean
        get() = preferences.getBoolean(KEY_PAUSE_REMOTE_PLAYBACK, false)
        set(value) {
            preferences.edit { putBoolean(KEY_PAUSE_REMOTE_PLAYBACK, value) }
        }

    var explanationAccepted: Boolean
        get() = preferences.getBoolean(KEY_EXPLANATION_ACCEPTED, false)
        set(value) {
            preferences.edit { putBoolean(KEY_EXPLANATION_ACCEPTED, value) }
        }

    var sleepMediaLink: String
        get() = preferences.getString(KEY_SLEEP_MEDIA_LINK, "").orEmpty()
        private set(value) {
            preferences.edit { putString(KEY_SLEEP_MEDIA_LINK, value) }
        }

    fun saveSleepMediaLink(rawLink: String): Boolean {
        val normalized = normalizeMediaLink(rawLink) ?: return false
        sleepMediaLink = normalized
        return true
    }

    companion object {
        const val DEFAULT_QUIET_DELAY_MINUTES = 20
        const val MIN_QUIET_DELAY_MINUTES = 10
        const val MAX_QUIET_DELAY_MINUTES = 45

        private const val PREFERENCES_NAME = "media_preferences"
        private const val KEY_AUTO_PAUSE_ENABLED = "auto_pause_enabled"
        private const val KEY_QUIET_DELAY_MINUTES = "quiet_delay_minutes"
        private const val KEY_PAUSE_REMOTE_PLAYBACK = "pause_remote_playback"
        private const val KEY_EXPLANATION_ACCEPTED = "explanation_accepted"
        private const val KEY_SLEEP_MEDIA_LINK = "sleep_media_link"
    }
}

class MediaSessionReader(context: Context) {
    private val appContext = context.applicationContext
    private val sessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val listenerComponent =
        ComponentName(appContext, MediaNotificationListenerService::class.java)

    fun hasNotificationAccess(): Boolean =
        appContext.packageName in NotificationManagerCompat.getEnabledListenerPackages(appContext)

    fun activeControllers(): List<MediaController> {
        if (!hasNotificationAccess()) return emptyList()
        return try {
            sessionManager.getActiveSessions(listenerComponent)
                .filterNot { it.packageName == appContext.packageName }
        } catch (exception: SecurityException) {
            Log.w(TAG, "Notification access changed while querying active media sessions.", exception)
            emptyList()
        }
    }

    companion object {
        private const val TAG = "TempoMedia"
    }
}

fun MediaController.isPlayingMedia(): Boolean {
    val usage = playbackInfo.audioAttributes?.usage
    if (usage != null && usage in EXCLUDED_AUDIO_USAGES) return false
    return playbackState?.state == PlaybackState.STATE_PLAYING
}

fun MediaController.canBeAutoPaused(): Boolean {
    val state = playbackState ?: return false
    val pauseActions = PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE
    return isPlayingMedia() && state.actions and pauseActions != 0L
}

fun normalizeMediaLink(rawLink: String): String? {
    val trimmed = rawLink.trim()
    if (trimmed.isEmpty()) return ""
    if (trimmed.length > MAX_LINK_LENGTH) return null

    val uri = try {
        URI(trimmed)
    } catch (_: URISyntaxException) {
        return null
    }

    return when {
        uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            uri.port == -1 -> uri.toASCIIString()
        uri.scheme.equals("spotify", ignoreCase = true) &&
            SPOTIFY_URI_PATH.matches(uri.rawSchemeSpecificPart.orEmpty()) -> uri.toASCIIString()
        else -> null
    }
}

fun createMediaLinkIntent(link: String): Intent {
    val normalized = normalizeMediaLink(link)
        ?: throw IllegalArgumentException("Invalid media link")
    require(normalized.isNotEmpty()) { "Media link is empty" }
    val intent = Intent(Intent.ACTION_VIEW, normalized.toUri())
    if (normalized.startsWith("spotify:", ignoreCase = true)) {
        intent.setPackage(SPOTIFY_PACKAGE)
    }
    return intent
}

fun createNotificationListenerSettingsIntent(): Intent =
    Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

private val EXCLUDED_AUDIO_USAGES = setOf(
    AudioAttributes.USAGE_VOICE_COMMUNICATION,
    AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING,
    AudioAttributes.USAGE_ALARM,
    AudioAttributes.USAGE_NOTIFICATION,
    AudioAttributes.USAGE_NOTIFICATION_RINGTONE,
    AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY,
)
private val SPOTIFY_URI_PATH = Regex("(?:playlist|album|track|artist|show|episode):[A-Za-z0-9]{22}")
private const val MAX_LINK_LENGTH = 2_048
