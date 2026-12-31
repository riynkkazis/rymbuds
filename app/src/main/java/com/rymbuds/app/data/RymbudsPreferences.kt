package com.rymbuds.app.data

import android.content.Context

class RymbudsPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("rymbuds_prefs", Context.MODE_PRIVATE)

    fun saveNoiseMode(mode: NoiseMode) = prefs.edit().putString("noise_mode", mode.name).apply()
    fun loadNoiseMode(): NoiseMode = runCatching {
        NoiseMode.valueOf(prefs.getString("noise_mode", NoiseMode.NORMAL.name) ?: NoiseMode.NORMAL.name)
    }.getOrDefault(NoiseMode.NORMAL)

    fun saveEqPreset(preset: EqPreset) = prefs.edit().putString("eq_preset", preset.name).apply()
    fun loadEqPreset(): EqPreset = runCatching {
        EqPreset.valueOf(prefs.getString("eq_preset", EqPreset.NORMAL.name) ?: EqPreset.NORMAL.name)
    }.getOrDefault(EqPreset.NORMAL)

    fun saveEqBands(bands: List<Float>) =
        prefs.edit().putString("eq_bands", bands.joinToString(",")).apply()

    fun loadEqBands(): List<Float> {
        val raw = prefs.getString("eq_bands", null) ?: return listOf(0f, 0f, 0f, 0f, 0f)
        val parsed = raw.split(",").mapNotNull { it.toFloatOrNull() }
        return if (parsed.size == 5) parsed else listOf(0f, 0f, 0f, 0f, 0f)
    }

    fun saveBassBoost(value: Float) = prefs.edit().putFloat("bass_boost", value).apply()
    fun loadBassBoost(): Float = prefs.getFloat("bass_boost", 0.35f)

    fun saveVirtualizer(value: Float) = prefs.edit().putFloat("virtualizer", value).apply()
    fun loadVirtualizer(): Float = prefs.getFloat("virtualizer", 0.25f)

    fun saveGameMode(enabled: Boolean) = prefs.edit().putBoolean("game_mode", enabled).apply()
    fun loadGameMode(): Boolean = prefs.getBoolean("game_mode", false)

    fun saveGithubRepo(slug: String) = prefs.edit().putString("github_repo", slug.trim()).apply()
    fun loadGithubRepo(): String = prefs.getString("github_repo", "") ?: ""

    fun saveTouchMapping(mapping: TouchMapping) {
        prefs.edit()
            .putString("t_ls", mapping.leftSingleTap.name)
            .putString("t_rs", mapping.rightSingleTap.name)
            .putString("t_ld", mapping.leftDoubleTap.name)
            .putString("t_rd", mapping.rightDoubleTap.name)
            .putString("t_lt", mapping.leftTripleTap.name)
            .putString("t_rt", mapping.rightTripleTap.name)
            .putString("t_ll", mapping.leftLongTap.name)
            .putString("t_rl", mapping.rightLongTap.name)
            .apply()
    }

    fun loadTouchMapping(): TouchMapping {
        fun get(key: String, def: TouchAction) = runCatching {
            TouchAction.valueOf(prefs.getString(key, def.name) ?: def.name)
        }.getOrDefault(def)
        return TouchMapping(
            leftSingleTap = get("t_ls", TouchAction.PLAY_PAUSE),
            rightSingleTap = get("t_rs", TouchAction.PLAY_PAUSE),
            leftDoubleTap = get("t_ld", TouchAction.PREV_TRACK),
            rightDoubleTap = get("t_rd", TouchAction.NEXT_TRACK),
            leftTripleTap = get("t_lt", TouchAction.NOISE_MODE),
            rightTripleTap = get("t_rt", TouchAction.VOICE_ASSISTANT),
            leftLongTap = get("t_ll", TouchAction.NONE),
            rightLongTap = get("t_rl", TouchAction.NONE)
        )
    }

    fun saveCaseSettings(settings: CaseSettings) {
        prefs.edit()
            .putFloat("c_bright", settings.brightness)
            .putInt("c_timeout", settings.screenTimeoutSec)
            .putString("c_lang", settings.language)
            .putString("c_wall", settings.wallpaperUri)
            .putBoolean("c_haptic", settings.hapticFeedback)
            .apply()
    }

    fun loadCaseSettings(): CaseSettings = CaseSettings(
        brightness = prefs.getFloat("c_bright", 0.75f),
        screenTimeoutSec = prefs.getInt("c_timeout", 15),
        language = prefs.getString("c_lang", "Bahasa Indonesia") ?: "Bahasa Indonesia",
        wallpaperUri = prefs.getString("c_wall", null),
        hapticFeedback = prefs.getBoolean("c_haptic", true)
    )
}
