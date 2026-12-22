package com.music.bitchord.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * RTS AUDIO's settings: the exact RTS: 3D enums and state fields BarrMusic
 * exposes to its Settings sheet, backed by this app's own SharedPreferences.
 * Keeping the same names lets the RTS controls be copied without rewiring.
 */
enum class SpatialAudioMode(val label: String, val detail: String) {
    BARRX_PRO("RTS: 3D", "Flagship 3D dome: far, crisp, tactile, with real-time direction"),
    ATMOS("Dolby Atmos", "Deeper 3D wrap-around, more immersive"),
    SURROUND("Spatial Audio", "Apple-like 3D depth: layered, crisp, immersive"),
    CINEMA("Cinema 4DX", "Every instrument placed at a different 3D angle, cinema-like"),
    DTSX("DTS:X", "Studio-speaker width, externalization, and crisp punch for headphones"),
}

enum class SpatialDirection(val label: String) {
    FRONT("In front"),
    BACK("Behind"),
    ABOVE("Above"),
    BELOW("Below"),
}

object AppSettings {

    private lateinit var prefs: SharedPreferences

    val spatialAudio = MutableStateFlow(true)
    val spatialAudioMode = MutableStateFlow(SpatialAudioMode.BARRX_PRO)
    val spatialAudioModeChosen = MutableStateFlow(true)
    val spatialDirection = MutableStateFlow(SpatialDirection.FRONT)
    val spatialMotion = MutableStateFlow(true)
    val spatialX = MutableStateFlow(0f)
    val spatialY = MutableStateFlow(0f)
    val barrxDistance = MutableStateFlow(0.45f)
    val barrxAutoMotion = MutableStateFlow(false)
    val barrxOrbitRadius = MutableStateFlow(0.95f)
    val dtsxWidth = MutableStateFlow(65)

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        // RTS AUDIO is a dedicated RTS: 3D engine, so the effect starts on.
        spatialAudio.value = prefs.getBoolean(KEY_SPATIAL_AUDIO, true)
        spatialAudioMode.value = runCatching {
            SpatialAudioMode.valueOf(
                prefs.getString(KEY_SPATIAL_AUDIO_MODE, null) ?: SpatialAudioMode.BARRX_PRO.name,
            )
        }.getOrDefault(SpatialAudioMode.BARRX_PRO)
        // Start on the RTS panel itself rather than the first-run mode chooser.
        spatialAudioModeChosen.value = prefs.getBoolean(KEY_SPATIAL_AUDIO_MODE_CHOSEN, true)
        spatialDirection.value = runCatching {
            SpatialDirection.valueOf(
                prefs.getString(KEY_SPATIAL_AUDIO_DIRECTION, null) ?: SpatialDirection.FRONT.name,
            )
        }.getOrDefault(SpatialDirection.FRONT)
        spatialMotion.value = prefs.getBoolean(KEY_SPATIAL_AUDIO_MOTION, true)
        spatialX.value = prefs.getFloat(KEY_SPATIAL_X, 0f).coerceIn(-1f, 1f)
        spatialY.value = prefs.getFloat(KEY_SPATIAL_Y, 0f).coerceIn(-1f, 1f)
        barrxDistance.value = prefs.getFloat(KEY_BARRX_DISTANCE, 0.45f).coerceIn(0f, 1f)
        barrxAutoMotion.value = prefs.getBoolean(KEY_BARRX_AUTO_MOTION, false)
        barrxOrbitRadius.value = prefs.getFloat(KEY_BARRX_ORBIT_RADIUS, 0.95f).coerceIn(0.20f, 1f)
        dtsxWidth.value = prefs.getInt(KEY_DTSX_WIDTH, 65).coerceIn(0, 100)
    }

    fun setSpatialAudio(value: Boolean) {
        spatialAudio.value = value
        prefs.edit().putBoolean(KEY_SPATIAL_AUDIO, value).apply()
    }

    fun setSpatialAudioMode(value: SpatialAudioMode) {
        spatialAudioMode.value = value
        spatialAudioModeChosen.value = true
        prefs.edit()
            .putString(KEY_SPATIAL_AUDIO_MODE, value.name)
            .putBoolean(KEY_SPATIAL_AUDIO_MODE_CHOSEN, true)
            .apply()
    }

    fun setSpatialX(value: Float) {
        val v = value.coerceIn(-1f, 1f)
        spatialX.value = v
        prefs.edit().putFloat(KEY_SPATIAL_X, v).apply()
    }

    fun setSpatialY(value: Float) {
        val v = value.coerceIn(-1f, 1f)
        spatialY.value = v
        prefs.edit().putFloat(KEY_SPATIAL_Y, v).apply()
    }

    fun setBarrxDistance(value: Float) {
        val v = value.coerceIn(0f, 1f)
        barrxDistance.value = v
        prefs.edit().putFloat(KEY_BARRX_DISTANCE, v).apply()
    }

    fun setBarrxAutoMotion(value: Boolean) {
        barrxAutoMotion.value = value
        prefs.edit().putBoolean(KEY_BARRX_AUTO_MOTION, value).apply()
    }

    fun setBarrxOrbitRadius(value: Float) {
        val v = value.coerceIn(0.20f, 1f)
        barrxOrbitRadius.value = v
        prefs.edit().putFloat(KEY_BARRX_ORBIT_RADIUS, v).apply()
    }

    fun setSpatialMotion(value: Boolean) {
        spatialMotion.value = value
        prefs.edit().putBoolean(KEY_SPATIAL_AUDIO_MOTION, value).apply()
    }

    fun setDtsxWidth(value: Int) {
        val v = value.coerceIn(0, 100)
        dtsxWidth.value = v
        prefs.edit().putInt(KEY_DTSX_WIDTH, v).apply()
    }

    private const val PREFS_NAME = "rts_audio_settings"
    private const val KEY_SPATIAL_AUDIO = "spatial_audio"
    private const val KEY_SPATIAL_AUDIO_MODE = "spatial_audio_mode"
    private const val KEY_SPATIAL_AUDIO_MODE_CHOSEN = "spatial_audio_mode_chosen"
    private const val KEY_SPATIAL_AUDIO_DIRECTION = "spatial_audio_direction"
    private const val KEY_SPATIAL_AUDIO_MOTION = "spatial_audio_motion"
    private const val KEY_SPATIAL_X = "spatial_x"
    private const val KEY_SPATIAL_Y = "spatial_y"
    private const val KEY_BARRX_DISTANCE = "barrx_distance"
    private const val KEY_BARRX_AUTO_MOTION = "barrx_auto_motion"
    private const val KEY_BARRX_ORBIT_RADIUS = "barrx_orbit_radius"
    private const val KEY_DTSX_WIDTH = "dtsx_width"
}
