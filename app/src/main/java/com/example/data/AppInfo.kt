package com.example.data

/** Autor a kontakt pre pätičku nastavení, rovnako ako APP_INFO v BaristaFlow a ETFINSiM. */
object AppInfo {
    const val NAME = "DNG Camera"
    const val AUTHOR = "Vecolam"
    const val YEAR = 2026
    const val LICENSE = "GPL-3.0"

    /* E-mail nie je v kóde ako čitateľný text (zberače adries hľadajú „meno@doména“ v zdrojoch): časti sú
       otočené a spoja sa až pri zobrazení. */
    private val emailParts = listOf("malocev", "moc.liamg")

    val email: String get() = emailParts.joinToString("@") { it.reversed() }

    /** 1.0.0 → 1.0 (nulová opravná verzia sa nepíše), 1.2.3 ostane. */
    fun shortVersion(version: String): String = version.replace(Regex("""^(\d+\.\d+)\.0$"""), "$1")

    /** Verzia pre používateľa: beta (0.x.y) celá a s označením, aby sa zhodovala s hlásením chyby. */
    fun displayVersion(version: String): String = if (version.startsWith("0.")) "$version beta" else shortVersion(version)
}
