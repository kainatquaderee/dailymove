package dev.dailymove.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Everything the app remembers between runs. */
data class AppSettings(
    val adBlockEnabled: Boolean,
    val keepScreenOn: Boolean,
    val disclaimerAccepted: Boolean,
)

/**
 * SharedPreferences-backed store. One [AppSettings] instance per state, one
 * write of all keys per update — the UI collects [state] and can never see a
 * half-applied combination.
 */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences("dailymove", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    val current: AppSettings get() = _state.value

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(current)
        prefs.edit()
            .putBoolean(K_AD_BLOCK, next.adBlockEnabled)
            .putBoolean(K_KEEP_SCREEN_ON, next.keepScreenOn)
            .putBoolean(K_DISCLAIMER, next.disclaimerAccepted)
            .apply()
        _state.value = next
    }

    private fun read(): AppSettings = AppSettings(
        adBlockEnabled = prefs.getBoolean(K_AD_BLOCK, true),
        keepScreenOn = prefs.getBoolean(K_KEEP_SCREEN_ON, false),
        disclaimerAccepted = prefs.getBoolean(K_DISCLAIMER, false),
    )

    private companion object {
        const val K_AD_BLOCK = "adBlockEnabled"
        const val K_KEEP_SCREEN_ON = "keepScreenOn"
        const val K_DISCLAIMER = "disclaimerAccepted"
    }
}
