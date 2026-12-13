package com.aquos.dynamicisland.data

import android.content.Context
import android.content.SharedPreferences

object IslandPrefs {
    private const val PREF_NAME = "aquos_dynamic_island_prefs"

    const val KEY_ENABLED = "master_enabled"
    const val KEY_PERSISTENT = "is_persistent"
    const val KEY_LANDSCAPE_ENABLED = "landscape_enabled"
    const val KEY_LANDSCAPE_FOLLOW_CUTOUT = "landscape_follow_cutout"
    const val KEY_CAMERA_RED_DOT = "camera_red_dot"
    const val KEY_OFFSET_X_PX = "offset_x_px"
    const val KEY_OFFSET_Y_PX = "offset_y_px"
    const val KEY_PILL_WIDTH_DP = "pill_width_dp"
    const val KEY_PILL_HEIGHT_DP = "pill_height_dp"

    // Exact iPhone 15/16 Pro Dynamic Island proportions: 128dp x 37dp
    const val DEFAULT_PILL_WIDTH_DP = 128
    const val DEFAULT_PILL_HEIGHT_DP = 37
    const val DEFAULT_OFFSET_X_PX = 0
    const val DEFAULT_OFFSET_Y_PX = 0

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)
    fun setEnabled(context: Context, value: Boolean) { prefs(context).edit().putBoolean(KEY_ENABLED, value).apply() }

    fun isPersistent(context: Context): Boolean = prefs(context).getBoolean(KEY_PERSISTENT, true)
    fun setPersistent(context: Context, value: Boolean) { prefs(context).edit().putBoolean(KEY_PERSISTENT, value).apply() }

    fun isLandscapeEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_LANDSCAPE_ENABLED, true)
    fun setLandscapeEnabled(context: Context, value: Boolean) { prefs(context).edit().putBoolean(KEY_LANDSCAPE_ENABLED, value).apply() }

    fun isLandscapeFollowCutout(context: Context): Boolean = prefs(context).getBoolean(KEY_LANDSCAPE_FOLLOW_CUTOUT, false)
    fun setLandscapeFollowCutout(context: Context, value: Boolean) { prefs(context).edit().putBoolean(KEY_LANDSCAPE_FOLLOW_CUTOUT, value).apply() }

    fun isCameraRedDotEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_CAMERA_RED_DOT, true)
    fun setCameraRedDotEnabled(context: Context, value: Boolean) { prefs(context).edit().putBoolean(KEY_CAMERA_RED_DOT, value).apply() }

    fun getOffsetXPx(context: Context): Int = prefs(context).getInt(KEY_OFFSET_X_PX, DEFAULT_OFFSET_X_PX)
    fun setOffsetXPx(context: Context, px: Int) { prefs(context).edit().putInt(KEY_OFFSET_X_PX, px).apply() }

    fun getOffsetYPx(context: Context): Int = prefs(context).getInt(KEY_OFFSET_Y_PX, DEFAULT_OFFSET_Y_PX)
    fun setOffsetYPx(context: Context, px: Int) { prefs(context).edit().putInt(KEY_OFFSET_Y_PX, px).apply() }

    fun getPillWidthDp(context: Context): Int = prefs(context).getInt(KEY_PILL_WIDTH_DP, DEFAULT_PILL_WIDTH_DP)
    fun setPillWidthDp(context: Context, dp: Int) { prefs(context).edit().putInt(KEY_PILL_WIDTH_DP, dp).apply() }

    fun getPillHeightDp(context: Context): Int = prefs(context).getInt(KEY_PILL_HEIGHT_DP, DEFAULT_PILL_HEIGHT_DP)
    fun setPillHeightDp(context: Context, dp: Int) { prefs(context).edit().putInt(KEY_PILL_HEIGHT_DP, dp).apply() }

    fun resetCalibration(context: Context) {
        prefs(context).edit()
            .putInt(KEY_OFFSET_X_PX, DEFAULT_OFFSET_X_PX)
            .putInt(KEY_OFFSET_Y_PX, DEFAULT_OFFSET_Y_PX)
            .putInt(KEY_PILL_WIDTH_DP, DEFAULT_PILL_WIDTH_DP)
            .putInt(KEY_PILL_HEIGHT_DP, DEFAULT_PILL_HEIGHT_DP)
            .apply()
    }
}
