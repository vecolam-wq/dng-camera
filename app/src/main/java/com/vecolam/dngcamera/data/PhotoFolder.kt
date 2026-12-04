package com.vecolam.dngcamera.data

import android.content.Context

/**
 * Where new photos are saved: DCIM/DNG Camera (default) or Pictures/DNG Camera. Both are shared folders that
 * galleries show. Stored with the other settings, so it is part of the full backup. Photos already taken stay
 * where they were saved.
 */
object PhotoFolder {
    private const val KEY = "photo_folder"
    const val DCIM = "DCIM"
    const val PICTURES = "Pictures"
    val OPTIONS = listOf(DCIM, PICTURES)

    fun get(context: Context): String {
        val value = context.getSharedPreferences(SettingsBackup.PREFS_SETTINGS, Context.MODE_PRIVATE).getString(KEY, DCIM)
        return if (value in OPTIONS) value!! else DCIM
    }

    fun set(context: Context, value: String) {
        require(value in OPTIONS)
        context.getSharedPreferences(SettingsBackup.PREFS_SETTINGS, Context.MODE_PRIVATE).edit().putString(KEY, value).apply()
    }

    /** Relative path for MediaStore, e.g. "DCIM/DNG Camera". */
    fun relativePath(root: String): String = "$root/${AppInfo.NAME}"

    fun relativePath(context: Context): String = relativePath(get(context))
}
