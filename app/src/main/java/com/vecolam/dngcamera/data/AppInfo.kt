package com.vecolam.dngcamera.data

/** Author and project link for the settings footer. */
object AppInfo {
    const val NAME = "DNG Camera"
    const val AUTHOR = "Vecolam"
    const val YEAR = 2026
    const val LICENSE = "GPL-3.0"

    /** Source code, releases and issues. */
    const val PROJECT_URL = "https://github.com/vecolam-wq/dng-camera"

    /** 1.0.0 → 1.0 (a zero patch version is not written), 1.2.3 stays. */
    fun shortVersion(version: String): String = version.replace(Regex("""^(\d+\.\d+)\.0$"""), "$1")

    /** Version for the user: a beta (0.x.y) in full and labelled, so it matches the bug report. */
    fun displayVersion(version: String): String = if (version.startsWith("0.")) "$version beta" else shortVersion(version)
}
