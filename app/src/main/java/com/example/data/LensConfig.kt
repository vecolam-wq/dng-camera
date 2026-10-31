package com.example.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Jeden objektív v používateľskej zostave. Ukladá sa do preferencií, a tým aj do zálohy. */
data class LensEntry(
    val key: String,                // Stabilný kľúč, viažu sa naň limity a predvoľby
    val cameraId: String,           // Snímač
    val parentId: String? = null,   // Logická kamera, cez ktorú je snímač dostupný (null = otvára sa priamo)
    val label: String,
    val enabled: Boolean = true,
    val closeFocusCm: Int? = null   // null = hodnota nahlásená snímačom
)

/** Údaje o snímači zistené skenovaním. */
data class SensorSpec(
    val id: String,
    val parentId: String? = null,
    val focalMm: Float,
    val equivalentMm: Float,
    val isFront: Boolean,
    val isLogical: Boolean,
    val isPublic: Boolean,
    val minFocusDpt: Float,
    val rawWidth: Int,
    val rawHeight: Int,
    val hasRealDistances: Boolean = true   // false = nekalibrované: hodnoty sú len poloha motorčeka
) {
    val hasRaw: Boolean get() = rawWidth > 0
    val hasFocus: Boolean get() = minFocusDpt > 0f
    /** AUTO: telefón môže sám prepnúť na iný objektív. */
    val switchesLenses: Boolean get() = isLogical
}

object LensConfig {
    /** Snímače v tomto rozsahu ohniska sa považujú za ten istý objektív (rovnaký snímač pod rôznymi ID). */
    private const val SAME_LENS_TOLERANCE = 0.12f
    private const val FULL_FRAME_DIAGONAL_MM = 43.27f

    /** Ohnisko prepočítané na kinofilm: umožní porovnať objektívy nezávisle od veľkosti snímača. */
    fun equivalentFocalMm(focalMm: Float, sensorWidthMm: Float, sensorHeightMm: Float): Float {
        val diagonal = kotlin.math.sqrt(sensorWidthMm * sensorWidthMm + sensorHeightMm * sensorHeightMm)
        return if (diagonal > 0f) focalMm * FULL_FRAME_DIAGONAL_MM / diagonal else focalMm
    }

    private fun sameLens(a: Float, b: Float): Boolean =
        a > 0f && b > 0f && abs(a - b) / maxOf(a, b) <= SAME_LENS_TOLERANCE

    fun labelForRatio(ratio: Float): String = when {
        ratio < 0.8f -> "UW"
        ratio < 1.3f -> "1x"
        else -> "${ratio.roundToInt()}x"
    }

    /** Kľúč v tvare, aký používali staršie verzie, aby limity a predvoľby ostali platné. */
    fun keyFor(id: String, label: String, isFront: Boolean): String = when {
        isFront -> "cam_${id}_selfie"
        label == "UW" -> "cam_${id}_uw"
        label == "1x" -> "cam_${id}_wide_1x"
        else -> "cam_${id}_tele_$label"
    }

    /** Čím menšie číslo, tým lepší kandidát: priamy verejný snímač, skrytý priamy, stream cez logickú, logická. */
    private fun preference(s: SensorSpec): Int = when {
        s.isPublic && !s.isLogical -> 0
        s.parentId == null && !s.isLogical -> 1
        s.parentId != null -> 2
        else -> 3
    }

    /**
     * Navrhne zostavu objektívov bez znalosti značky: zgrupuje snímače podľa ohniska a z každej skupiny
     * vyberie najlepší. Hlavný objektív je prvá verejná zadná kamera (konvencia Androidu).
     */
    fun autoAssign(sensors: List<SensorSpec>, hiddenKeys: Set<String> = emptySet()): List<LensEntry> {
        val usable = sensors.filter { it.hasRaw }
        val back = usable.filter { !it.isFront }
        val main = back.firstOrNull { it.isPublic } ?: back.firstOrNull()
        // Pri nekalibrovaných snímačoch dioptrie nie sú vzdialenosť, nedajú sa medzi objektívmi porovnávať
        val bestFocusDpt = back.filter { it.hasRealDistances }.maxOfOrNull { it.minFocusDpt } ?: 0f
        val entries = mutableListOf<LensEntry>()

        if (main != null) {
            val mainEq = main.equivalentMm
            val groups = mutableListOf<MutableList<SensorSpec>>()
            for (s in back.sortedBy { it.equivalentMm }) {
                val group = groups.lastOrNull()?.takeIf { sameLens(it.first().equivalentMm, s.equivalentMm) }
                if (group != null) group.add(s) else groups.add(mutableListOf(s))
            }
            for (group in groups) {
                val chosen = if (group.any { it.id == main.id }) main else group.minBy { preference(it) }
                val label = labelForRatio(chosen.equivalentMm / mainEq)
                entries.add(entryFor(chosen, label, hiddenKeys, bestFocusDpt))
            }
        }

        val front = usable.filter { it.isFront }.let { list -> list.firstOrNull { it.isPublic } ?: list.firstOrNull() }
        if (front != null) entries.add(entryFor(front, "Selfie", hiddenKeys, front.minFocusDpt))
        return entries
    }

    private fun entryFor(s: SensorSpec, label: String, hiddenKeys: Set<String>, bestFocusDpt: Float): LensEntry {
        val key = keyFor(s.id, label, s.isFront)
        // Snímače hlásia najbližšie ostrenie často opatrne (tele 40 cm, hoci doostrí bližšie),
        // preto sa predvolene použije najbližšia hodnota, akú hlási telefón na zadných snímačoch.
        val closeFocus = if (s.hasFocus && s.hasRealDistances && s.minFocusDpt < bestFocusDpt) {
            (100f / bestFocusDpt).roundToInt()
        } else {
            null
        }
        return LensEntry(key, s.id, s.parentId, label, enabled = key !in hiddenKeys, closeFocusCm = closeFocus)
    }

    /** Najbližšie ostrenie v dioptriách: vlastná hodnota má prednosť pred údajom snímača. */
    fun closeFocusDiopters(closeFocusCm: Int?, sensorMinDpt: Float): Float =
        if (closeFocusCm != null && closeFocusCm > 0) 100f / closeFocusCm else sensorMinDpt

    fun describe(s: SensorSpec): String =
        String.format(Locale.US, "%.1f mm · RAW %dx%d", s.focalMm, s.rawWidth, s.rawHeight)

    fun toJson(entries: List<LensEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            val obj = JSONObject()
                .put("key", e.key)
                .put("cameraId", e.cameraId)
                .put("label", e.label)
                .put("enabled", e.enabled)
            e.parentId?.let { obj.put("parentId", it) }
            e.closeFocusCm?.let { obj.put("closeFocusCm", it) }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun fromJson(json: String): List<LensEntry> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            LensEntry(
                key = o.getString("key"),
                cameraId = o.getString("cameraId"),
                parentId = if (o.has("parentId")) o.getString("parentId") else null,
                label = o.getString("label"),
                enabled = o.optBoolean("enabled", true),
                closeFocusCm = if (o.has("closeFocusCm")) o.getInt("closeFocusCm") else null
            )
        }
    }
}
