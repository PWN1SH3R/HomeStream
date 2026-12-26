package com.homestream.app.prefs

import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.first
import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.userPrefsStore by preferencesDataStore(name = "user_prefs")

/**
 * Settings kept on this phone.
 *
 * [sleepTimerEndsAt] is the epoch-millisecond moment playback should stop, or 0 when no timer is
 * running. Storing the end time (rather than a countdown) keeps it correct across app restarts.
 */
data class UserPreferences(
    val themeId: String = "default",
    val autoplayNext: Boolean = true,
    val sleepTimerEndsAt: Long = 0L,
    val sleepTimerMinutes: Int = 0,
    /** 0 familiar, 1 balanced, 2 adventurous. */
    val variety: Int = 1,
    /** Fade out and in between songs, in seconds. 0 is off. */
    val fadeSeconds: Int = 0,
    /** Turn loud songs down using their ReplayGain tags. */
    val levelVolume: Boolean = true,
    val eqEnabled: Boolean = false,
    /** Five comma-separated dB values. */
    val eqLevels: String = "0,0,0,0,0",
) {
    fun sleepTimerActive(now: Long): Boolean = sleepTimerEndsAt > now
}

class UserPreferencesStore(private val context: Context) {

    private val kTheme = stringPreferencesKey("theme_id")
    private val kAutoplay = booleanPreferencesKey("autoplay_next")
    private val kSleepEnds = longPreferencesKey("sleep_timer_ends_at")
    private val kMonths = stringSetPreferencesKey("monthly_playlists")
    private val kVariety = intPreferencesKey("variety")
    private val kSleepMinutes = intPreferencesKey("sleep_timer_minutes")

    private val kFade = intPreferencesKey("fade_seconds")
    private val kLevel = booleanPreferencesKey("level_volume")
    private val kEqOn = booleanPreferencesKey("eq_enabled")
    private val kEqLevels = stringPreferencesKey("eq_levels")

    val preferences: Flow<UserPreferences> = context.userPrefsStore.data.map { p ->
        UserPreferences(
            themeId = p[kTheme] ?: "default",
            autoplayNext = p[kAutoplay] ?: true,
            sleepTimerEndsAt = p[kSleepEnds] ?: 0L,
            sleepTimerMinutes = p[kSleepMinutes] ?: 0,
            variety = p[kVariety] ?: 1,
            fadeSeconds = p[kFade] ?: 0,
            levelVolume = p[kLevel] ?: true,
            eqEnabled = p[kEqOn] ?: false,
            eqLevels = p[kEqLevels] ?: "0,0,0,0,0",
        )
    }

    suspend fun setTheme(themeId: String) {
        context.userPrefsStore.edit { it[kTheme] = themeId }
    }

    suspend fun setAutoplayNext(enabled: Boolean) {
        context.userPrefsStore.edit { it[kAutoplay] = enabled }
    }

    suspend fun setVariety(variety: Int) {
        context.userPrefsStore.edit { it[kVariety] = variety }
    }

    suspend fun setFadeSeconds(seconds: Int) {
        context.userPrefsStore.edit { it[kFade] = seconds }
    }

    suspend fun setLevelVolume(enabled: Boolean) {
        context.userPrefsStore.edit { it[kLevel] = enabled }
    }

    suspend fun setEqualizer(enabled: Boolean, levels: String) {
        context.userPrefsStore.edit {
            it[kEqOn] = enabled
            it[kEqLevels] = levels
        }
    }

    /** Month keys ("2026-12") that already have their Top 50 playlist. */
    suspend fun generatedMonths(): Set<String> = context.userPrefsStore.data.first()[kMonths].orEmpty()

    suspend fun markMonthGenerated(key: String) {
        context.userPrefsStore.edit { it[kMonths] = it[kMonths].orEmpty() + key }
    }

    suspend fun clearGeneratedMonths() {
        context.userPrefsStore.edit { it.remove(kMonths) }
    }

    suspend fun startSleepTimer(minutes: Int, now: Long = System.currentTimeMillis()) {
        context.userPrefsStore.edit {
            it[kSleepMinutes] = minutes
            it[kSleepEnds] = now + minutes * 60_000L
        }
    }

    suspend fun cancelSleepTimer() {
        context.userPrefsStore.edit {
            it[kSleepEnds] = 0L
            it[kSleepMinutes] = 0
        }
    }
}
