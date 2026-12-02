package com.vecolam.dngcamera.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Distance calibration point: what the phone reported and the real distance, both in diopters. [slot] is the permanent
 * point number (index in DISTANCE_CALIBRATION_TARGETS_CM: 0 = closest focus), so it can be recalibrated on its own.
 */
data class FocusCalPoint(val reportedDpt: Float, val realDpt: Float, val slot: Int = -1)

/** Number of distance calibration points and the default distances of points 2 to 4 (point 1 is the closest focus). */
const val DISTANCE_CALIBRATION_SLOTS = 4
private val SLOT_DEFAULT_CM = listOf(30f, 100f, 500f)

/** One lens in the user's setup. Saved in the preferences, and so in the backup too. */
data class LensEntry(
    val key: String,                // Stable key; limits and presets are tied to it
    val cameraId: String,           // Sensor
    val parentId: String? = null,   // Logical camera through which the sensor is available (null = opened directly)
    val label: String,
    val enabled: Boolean = true,
    val closeFocusCm: Int? = null,  // null = value reported by the sensor
    val distanceCalibration: List<FocusCalPoint> = emptyList(),  // empty = the phone's data
    val exposureSimScale: Float? = null       // Exposure simulation strength in the viewfinder; null = 1 (physically exact)
)

/** Sensor data found by the scan. */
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
    val hasRealDistances: Boolean = true   // false = uncalibrated: values are only the motor position
) {
    val hasRaw: Boolean get() = rawWidth > 0
    val hasFocus: Boolean get() = minFocusDpt > 0f
    /** AUTO: the phone may switch to another lens on its own. */
    val switchesLenses: Boolean get() = isLogical
}

object LensConfig {
    /** Sensors within this focal range count as the same lens (the same sensor under different IDs). */
    private const val SAME_LENS_TOLERANCE = 0.12f
    private const val FULL_FRAME_DIAGONAL_MM = 43.27f

    /** 35 mm equivalent focal length: lets lenses be compared regardless of sensor size. */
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

    /** Key in the form older versions used, so limits and presets stay valid. */
    fun keyFor(id: String, label: String, isFront: Boolean): String = when {
        isFront -> "cam_${id}_selfie"
        label == "UW" -> "cam_${id}_uw"
        label == "1x" -> "cam_${id}_wide_1x"
        else -> "cam_${id}_tele_$label"
    }

    /** The lower the number, the better the candidate: direct public sensor, hidden direct, stream via logical, logical. */
    private fun preference(s: SensorSpec): Int = when {
        s.isPublic && !s.isLogical -> 0
        s.parentId == null && !s.isLogical -> 1
        s.parentId != null -> 2
        else -> 3
    }

    /**
     * Proposes a lens setup without knowing the brand: groups sensors by focal length and picks the best
     * of each group. The main lens is the first public back camera (Android convention).
     */
    fun autoAssign(sensors: List<SensorSpec>, hiddenKeys: Set<String> = emptySet()): List<LensEntry> {
        val usable = sensors.filter { it.hasRaw }
        val back = usable.filter { !it.isFront }
        val main = back.firstOrNull { it.isPublic } ?: back.firstOrNull()
        // Names (UW, 1x, 3x) follow the phone's main camera even if it gives no RAW: otherwise the only
        // lens with RAW (e.g. ultra-wide) would be called 1x
        val phoneMain = sensors.filter { !it.isFront }.let { all -> all.firstOrNull { it.isPublic } ?: all.firstOrNull() }
        // With uncalibrated sensors, diopters are not a distance and can't be compared between lenses
        val bestFocusDpt = back.filter { it.hasRealDistances }.maxOfOrNull { it.minFocusDpt } ?: 0f
        val entries = mutableListOf<LensEntry>()

        if (main != null) {
            val mainEq = phoneMain?.equivalentMm?.takeIf { it > 0f } ?: main.equivalentMm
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
        // Sensors often report the closest focus cautiously (tele 40 cm, although it focuses closer),
        // so by default the closest value the phone reports on its back sensors is used.
        val closeFocus = if (s.hasFocus && s.hasRealDistances && s.minFocusDpt < bestFocusDpt) {
            (100f / bestFocusDpt).roundToInt()
        } else {
            null
        }
        return LensEntry(key, s.id, s.parentId, label, enabled = key !in hiddenKeys, closeFocusCm = closeFocus)
    }

    /** Closest focus in diopters: the own value takes precedence over the sensor's. */
    fun closeFocusDiopters(closeFocusCm: Int?, sensorMinDpt: Float): Float =
        if (closeFocusCm != null && closeFocusCm > 0) 100f / closeFocusCm else sensorMinDpt

    /**
     * The phone's value converted to the real distance (dpt). Beyond the farthest point the conversion heads
     * to the phone's infinity (0 = 0): extending the near segment all the way to infinity would give nonsense far away.
     * Closer than the nearest point the outer segment continues.
     */
    fun calibratedDiopters(points: List<FocusCalPoint>, reportedDpt: Float): Float =
        interpolate(withInfinity(points).map { it.reportedDpt to it.realDpt }, reportedDpt)

    /** Reverse conversion: real distance (dpt) to the value that must be sent to the phone. */
    fun reportedDiopters(points: List<FocusCalPoint>, realDpt: Float): Float =
        interpolate(withInfinity(points).map { it.realDpt to it.reportedDpt }, realDpt)

    private fun withInfinity(points: List<FocusCalPoint>): List<FocusCalPoint> =
        if (points.isEmpty() || points.any { it.realDpt <= 0f || it.reportedDpt <= 0f }) points
        else points + FocusCalPoint(reportedDpt = 0f, realDpt = 0f)

    /** A nearer real distance must give a higher phone value, otherwise the points don't belong together. */
    fun isCalibrationConsistent(points: List<FocusCalPoint>): Boolean =
        points.sortedBy { it.realDpt }.zipWithNext().all { (a, b) -> b.realDpt > a.realDpt && b.reportedDpt > a.reportedDpt }

    private fun interpolate(pairs: List<Pair<Float, Float>>, x: Float): Float {
        if (pairs.isEmpty()) return x
        val sorted = pairs.sortedBy { it.first }
        if (sorted.size == 1) {
            val (px, py) = sorted[0]
            return if (px > 0f) (x * py / px).coerceAtLeast(0f) else x
        }
        val i = sorted.indexOfLast { it.first <= x }.coerceIn(0, sorted.size - 2)
        val (x0, y0) = sorted[i]
        val (x1, y1) = sorted[i + 1]
        val y = if (x1 - x0 > 1e-6f) y0 + (x - x0) * (y1 - y0) / (x1 - x0) else y0
        return y.coerceAtLeast(0f)
    }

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
            if (e.distanceCalibration.isNotEmpty()) {
                val points = JSONArray()
                e.distanceCalibration.forEach {
                    points.put(
                        JSONObject().put("reportedDpt", it.reportedDpt.toDouble()).put("realDpt", it.realDpt.toDouble()).put("slot", it.slot)
                    )
                }
                obj.put("distanceCalibration", points)
            }
            e.exposureSimScale?.let { obj.put("exposureSimScale", it.toDouble()) }
            arr.put(obj)
        }
        return arr.toString()
    }

    /**
     * Old calibrations had no point numbers (skipped points were not saved). Points sorted from the nearest get
     * increasing numbers so they best match the default distances (point 1 at the closest focus).
     */
    fun assignSlots(points: List<FocusCalPoint>, closeFocusCm: Int?): List<FocusCalPoint> {
        if (points.isEmpty() || points.all { it.slot in 0 until DISTANCE_CALIBRATION_SLOTS }) return points
        val sorted = points.sortedByDescending { it.realDpt }
        if (sorted.size > DISTANCE_CALIBRATION_SLOTS) return sorted.mapIndexed { i, p -> p.copy(slot = i) }
        fun cost(p: FocusCalPoint, slot: Int): Float {
            val cm = if (p.realDpt > 0f) 100f / p.realDpt else 10_000f
            val wanted = if (slot == 0) (closeFocusCm ?: 10).toFloat() else SLOT_DEFAULT_CM[slot - 1]
            return abs(kotlin.math.ln(cm / wanted))
        }
        // All increasing assignments (at most 4 points to 4 numbers) and the one with the smallest deviation
        var best: List<Int> = sorted.indices.toList()
        var bestCost = Float.MAX_VALUE
        fun search(i: Int, from: Int, chosen: List<Int>, total: Float) {
            if (i == sorted.size) {
                if (total < bestCost) { bestCost = total; best = chosen }
                return
            }
            for (slot in from..(DISTANCE_CALIBRATION_SLOTS - (sorted.size - i))) {
                search(i + 1, slot + 1, chosen + slot, total + cost(sorted[i], slot))
            }
        }
        search(0, 0, emptyList(), 0f)
        return sorted.mapIndexed { i, p -> p.copy(slot = best[i]) }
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
                closeFocusCm = if (o.has("closeFocusCm")) o.getInt("closeFocusCm") else null,
                distanceCalibration = assignSlots(
                    o.optJSONArray("distanceCalibration")?.let { points ->
                        (0 until points.length()).map { j ->
                            val p = points.getJSONObject(j)
                            FocusCalPoint(p.getDouble("reportedDpt").toFloat(), p.getDouble("realDpt").toFloat(), p.optInt("slot", -1))
                        }
                    } ?: emptyList(),
                    if (o.has("closeFocusCm")) o.getInt("closeFocusCm") else null
                ),
                exposureSimScale = if (o.has("exposureSimScale")) o.getDouble("exposureSimScale").toFloat() else null,
            )
        }
    }
}
