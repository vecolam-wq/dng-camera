package com.vecolam.dngcamera.data

/** Author and contact for the settings footer, same as APP_INFO in BaristaFlow and ETFINSiM. */
object AppInfo {
    const val NAME = "DNG Camera"
    const val AUTHOR = "Vecolam"
    const val YEAR = 2026
    const val LICENSE = "GPL-3.0"

    /* The e-mail is not readable text in the code (address harvesters look for “name@domain” in sources): the parts are
       reversed and joined only when shown. */
    private val emailParts = listOf("malocev", "moc.liamg")

    val email: String get() = emailParts.joinToString("@") { it.reversed() }

    /** 1.0.0 → 1.0 (a zero patch version is not written), 1.2.3 stays. */
    fun shortVersion(version: String): String = version.replace(Regex("""^(\d+\.\d+)\.0$"""), "$1")

    /** Version for the user: a beta (0.x.y) in full and labelled, so it matches the bug report. */
    fun displayVersion(version: String): String = if (version.startsWith("0.")) "$version beta" else shortVersion(version)
}
