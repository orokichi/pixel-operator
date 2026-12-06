package com.orokichi.pixeloperator.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.orokichi.pixeloperator.model.ModelSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

enum class BackendPref(val label: String) { GPU("GPU"), CPU("CPU") }

data class AppSettings(
    val onboarded: Boolean = false,
    val modelId: String = ModelSpec.E2B.id,
    val backend: BackendPref = BackendPref.GPU,
    val stepLimit: Int = 25,
    val confirmRisky: Boolean = true,
    /** Ask the model after each action whether the goal is already achieved. */
    val verifyEachStep: Boolean = true,
    /** Keep the screen on and the device awake while a run is active. */
    val keepAwake: Boolean = true,
    /** Show a virtual mouse cursor for taps, scrolls and other actions during a run. */
    val showCursor: Boolean = true,
    /** Bring Pixel Operator back to the front with the result when a run ends. */
    val returnToApp: Boolean = true,
    /** Composer plan chip: ask Gemma for steps first and approve them before the run. */
    val planMode: Boolean = false,
    /** 高速化モード: bundled operation skills, shortcuts, slim screen reading, no per-step check. */
    val speedMode: Boolean = false,
) {
    val model: ModelSpec get() = ModelSpec.byId(modelId)
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val onboarded = booleanPreferencesKey("onboarded")
        val modelId = stringPreferencesKey("model_id")
        val backend = stringPreferencesKey("backend")
        val stepLimit = intPreferencesKey("step_limit")
        val confirmRisky = booleanPreferencesKey("confirm_risky")
        val verifyEachStep = booleanPreferencesKey("verify_each_step")
        val keepAwake = booleanPreferencesKey("keep_awake")
        val showCursor = booleanPreferencesKey("show_cursor")
        val returnToApp = booleanPreferencesKey("return_to_app")
        val planMode = booleanPreferencesKey("plan_mode")
        val speedMode = booleanPreferencesKey("speed_mode")
    }

    val flow: Flow<AppSettings> = context.dataStore.data.map { read(it) }

    suspend fun current(): AppSettings = flow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val next = transform(read(prefs))
            write(prefs, next)
        }
    }

    private fun read(p: Preferences) = AppSettings(
        onboarded = p[Keys.onboarded] ?: false,
        modelId = p[Keys.modelId] ?: ModelSpec.E2B.id,
        backend = runCatching { BackendPref.valueOf(p[Keys.backend] ?: "GPU") }.getOrDefault(BackendPref.GPU),
        stepLimit = p[Keys.stepLimit] ?: 25,
        confirmRisky = p[Keys.confirmRisky] ?: true,
        verifyEachStep = p[Keys.verifyEachStep] ?: true,
        keepAwake = p[Keys.keepAwake] ?: true,
        showCursor = p[Keys.showCursor] ?: true,
        returnToApp = p[Keys.returnToApp] ?: true,
        planMode = p[Keys.planMode] ?: false,
        speedMode = p[Keys.speedMode] ?: false,
    )

    private fun write(p: MutablePreferences, s: AppSettings) {
        p[Keys.onboarded] = s.onboarded
        p[Keys.modelId] = s.modelId
        p[Keys.backend] = s.backend.name
        p[Keys.stepLimit] = s.stepLimit
        p[Keys.confirmRisky] = s.confirmRisky
        p[Keys.verifyEachStep] = s.verifyEachStep
        p[Keys.keepAwake] = s.keepAwake
        p[Keys.showCursor] = s.showCursor
        p[Keys.returnToApp] = s.returnToApp
        p[Keys.planMode] = s.planMode
        p[Keys.speedMode] = s.speedMode
    }
}
