package com.vecolam.dngcamera.camera

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.util.Log
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CameraDiagnostics {
    private const val TAG = "CameraDiagnostics"
    private const val LOG_FILE_NAME = "camera_debug.txt"
    private const val PREVIOUS_LOG_FILE_NAME = "camera_debug_prev.txt"
    private const val MAX_LOG_FILE_BYTES = 2_000_000L
    private const val MAX_MEMORY_LINES = 1000

    var isEnabled: Boolean = true

    private var logFile: File? = null
    private val memoryLog = mutableListOf<String>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    // Timers for measurements and exposure verification
    private var shutterPressTimeMs: Long = 0L
    private var pureShutterLagMs: Long = 0L
    private var requestedIso: Int = 0
    private var requestedExpNs: Long = 0L
    private var dngSaveStartTimeMs: Long = 0L

    // Latest evaluation summary for quick UI display
    var lastEvaluationSummary: String = "No photo captured yet."
        private set

    fun init(context: Context) {
        try {
            val dir = context.getExternalFilesDir(null) ?: context.filesDir
            logFile = File(dir, LOG_FILE_NAME)

            rotateIfTooBig()

            // Append mode so past sessions and crash logs are preserved
            FileWriter(logFile, true).use { writer ->
                writer.write("\n\n=== NEW SESSION START: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())} ===\n")
            }
            synchronized(memoryLog) {
                memoryLog.clear()
                memoryLog.add("=== NEW SESSION START ===")
            }
            log("INIT", "Diagnostics initialized. File: ${logFile?.absolutePath}")

            // Safety net: Global uncaught exception handler
            val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, exception ->
                try {
                    val errorReport = buildString {
                        append("CRASH OCCURRED!\n")
                        append("Exception: ${exception.javaClass.name}\n")
                        append("Message: ${exception.message}\n")
                        append("Stack trace:\n")
                        exception.stackTrace.forEach { append("  $it\n") }
                    }
                    log("FATAL_ERROR", errorReport)

                    val prefs = context.getSharedPreferences("camera_settings_prefs", Context.MODE_PRIVATE)
                    prefs.edit()
                        .putBoolean("has_crashed_last_time", true)
                        .putString("last_crash_message", "${exception.javaClass.simpleName}: ${exception.message}")
                        .apply()
                        
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to write crash dump", e)
                }
                
                defaultHandler?.uncaughtException(thread, exception)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Diagnostics file init error", e)
        }
    }

    /** A large log is moved aside and replaces the older one, so together they take at most two limits. */
    private fun rotateIfTooBig() {
        val current = logFile?.takeIf { it.length() > MAX_LOG_FILE_BYTES } ?: return
        val previous = File(current.parentFile, PREVIOUS_LOG_FILE_NAME)
        previous.delete()
        current.renameTo(previous)
    }

    @Synchronized
    fun log(category: String, message: String) {
        if (!isEnabled) return
        val timestamp = timeFormat.format(Date())
        val formattedLine = "[$timestamp] [$category] $message"

        Log.d(TAG, formattedLine)

        synchronized(memoryLog) {
            if (memoryLog.size >= MAX_MEMORY_LINES) {
                memoryLog.removeAt(0)
            }
            memoryLog.add(formattedLine)
        }

        try {
            // A timelapse can run for hours, a check only at start would not be enough
            rotateIfTooBig()
            logFile?.let { file ->
                FileWriter(file, true).use { writer ->
                    writer.write(formattedLine + "\n")
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Write error in diagnostics log file", e)
        }
    }

    fun getLogContent(context: Context? = null): String {
        return synchronized(memoryLog) {
            if (memoryLog.isNotEmpty()) {
                memoryLog.joinToString("\n")
            } else {
                try {
                    val file = logFile ?: context?.let { File(it.getExternalFilesDir(null) ?: it.filesDir, LOG_FILE_NAME) }
                    if (file != null && file.exists()) file.readText() else "No logs recorded."
                } catch (e: Exception) {
                    "Error reading log: ${e.message}"
                }
            }
        }
    }

    fun clearLogs(context: Context? = null) {
        synchronized(memoryLog) {
            memoryLog.clear()
            memoryLog.add("=== LOG CLEARED ===")
        }
        try {
            val file = logFile ?: context?.let { File(it.getExternalFilesDir(null) ?: it.filesDir, LOG_FILE_NAME) }
            file?.let {
                FileWriter(it, false).use { writer ->
                    writer.write("=== LOG CLEARED: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())} ===\n")
                }
                File(it.parentFile, PREVIOUS_LOG_FILE_NAME).delete()
            }
            lastEvaluationSummary = "Log has been cleared."
        } catch (e: Exception) {
            Log.e(TAG, "Clear log error", e)
        }
    }

    // --- Shutter touch and gesture diagnostics ---
    fun logShutterGesture(action: String, details: String = "") {
        val extra = if (details.isNotEmpty()) " | $details" else ""
        log("SHUTTER_GESTURE", "$action$extra")
    }

    fun logShutterSelector(isOpen: Boolean, reason: String) {
        log("SHUTTER_MENU", "Selector ${if (isOpen) "OPEN" else "CLOSED"} | Reason: $reason")
    }

    fun logShutterModeChange(oldMode: String, newMode: String, trigger: String) {
        log("SHUTTER_MODE", "Mode change: $oldMode -> $newMode (triggered by: $trigger)")
    }

    // --- Touch and AE lock events ---
    fun logLongPress(
        touchX: Float,
        touchY: Float,
        isAeLocked: Boolean,
        lockedIso: Int?,
        lockedExpNs: Long?,
        manualIso: Int?,
        manualExpNs: Long?,
        maxAutoIso: Int,
        antiBlurNs: Long
    ) {
        log(
            "AE_LOCK_START",
            "LongPress at [$touchX, $touchY] | State: isAeLocked=$isAeLocked, " +
                    "Locked=[ISO $lockedIso, ${lockedExpNs?.let { CameraUtils.formatExposureSeconds(it) } ?: "--"}], " +
                    "Manual=[ISO $manualIso, ${manualExpNs?.let { CameraUtils.formatExposureSeconds(it) } ?: "--"}], " +
                    "Limits=[MaxISO=$maxAutoIso, AntiBlur=${if (antiBlurNs > 0) CameraUtils.formatExposureSeconds(antiBlurNs) else "OFF"}]"
        )
    }

    fun logFrame(
        aeState: Int?,
        measuredIso: Int,
        measuredExpTime: Long,
        timeElapsedMs: Long,
        isAwaiting: Boolean
    ) {
        val aeStateName = when (aeState) {
            CaptureResult.CONTROL_AE_STATE_INACTIVE -> "INACTIVE(0)"
            CaptureResult.CONTROL_AE_STATE_SEARCHING -> "SEARCHING(1)"
            CaptureResult.CONTROL_AE_STATE_CONVERGED -> "CONVERGED(2)"
            CaptureResult.CONTROL_AE_STATE_LOCKED -> "LOCKED(3)"
            CaptureResult.CONTROL_AE_STATE_FLASH_REQUIRED -> "FLASH_REQUIRED(4)"
            CaptureResult.CONTROL_AE_STATE_PRECAPTURE -> "PRECAPTURE(5)"
            null -> "NULL"
            else -> "UNKNOWN($aeState)"
        }
        log(
            "FRAME_AE",
            "Time=$timeElapsedMs ms | Awaiting=$isAwaiting | AE_STATE=$aeStateName | Sensor measured: ISO $measuredIso, ${CameraUtils.formatExposureSeconds(measuredExpTime)} ($measuredExpTime ns)"
        )
    }

    fun logLockCalculation(
        rawIso: Int,
        rawExpTime: Long,
        maxAutoIsoLimit: Int,
        antiBlurNs: Long,
        resultIso: Int?,
        resultExpNs: Long?
    ) {
        log(
            "LIMIT_CALC",
            "Input: Raw [ISO $rawIso, ${CameraUtils.formatExposureSeconds(rawExpTime)}] -> " +
                    "Applied limits [MaxISO=$maxAutoIsoLimit, AntiBlur=${if (antiBlurNs > 0) CameraUtils.formatExposureSeconds(antiBlurNs) else "OFF"}] -> " +
                    "LOCK RESULT: [ISO ${resultIso ?: "Manual/Auto"}, ${resultExpNs?.let { CameraUtils.formatExposureSeconds(it) } ?: "Manual/Auto"}]"
        )
    }

    fun logApplyExposure(
        aeMode: Int,
        targetIso: Int,
        targetExp: Long,
        previewIso: Int,
        previewExp: Long,
        frameDuration: Long
    ) {
        val modeStr = if (aeMode == CaptureRequest.CONTROL_AE_MODE_OFF) "MODE_OFF (Manual/Locked)" else "MODE_ON (Auto)"
        log(
            "APPLY_HW",
            "Mode: $modeStr | Target: [ISO $targetIso, ${CameraUtils.formatExposureSeconds(targetExp)}] -> " +
                    "Sent to HW: [ISO $previewIso, ${CameraUtils.formatExposureSeconds(previewExp)}, FrameDur=${previewExp / 1_000_000}ms]"
        )
    }

    // --- Shutter performance measurement and exposure verification ---
    fun onShutterPressed(iso: Int, expNs: Long) {
        shutterPressTimeMs = System.currentTimeMillis()
        pureShutterLagMs = 0L
        requestedIso = iso
        requestedExpNs = expNs
        log(
            "SHUTTER_PRESS",
            "Shutter triggered | Requested: ISO $iso, ${CameraUtils.formatExposureSeconds(expNs)} ($expNs ns)"
        )
    }

    fun onCaptureStarted() {
        pureShutterLagMs = System.currentTimeMillis() - shutterPressTimeMs
        log(
            "TIMING_SHUTTER_LAG",
            "Sensor exposure started | Pure hardware shutter lag: ${pureShutterLagMs} ms"
        )
    }

    fun verifyStillCaptureExposure(result: TotalCaptureResult) {
        val totalCaptureTimeMs = System.currentTimeMillis() - shutterPressTimeMs
        val actualIso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0
        val actualExp = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L

        val isoMatch = actualIso == requestedIso
        val expMatch = actualExp == requestedExpNs
        val isFullMatch = isoMatch && expMatch

        val shadingMode = result.get(CaptureResult.SHADING_MODE)
        val shadingStr = when (shadingMode) {
            0 -> "OFF (0)"
            1 -> "FAST (1)"
            2 -> "HIGH_QUALITY (2)"
            else -> "UNKNOWN ($shadingMode)"
        }

        val evaluation = buildString {
            append("• Pure shutter lag (sensor start): ${if (pureShutterLagMs > 0) "$pureShutterLagMs ms" else "< 30 ms"}\n")
            append("• Total exposure & readout time: ${totalCaptureTimeMs} ms\n")
            append("• Requested: ISO $requestedIso, ${CameraUtils.formatExposureSeconds(requestedExpNs)}\n")
            append("• Sensor executed: ISO $actualIso, ${CameraUtils.formatExposureSeconds(actualExp)}\n")
            append("• Shading mode: $shadingStr\n")
            append("• Exposure verification: ${if (isFullMatch) "MATCH (100%)" else "MISMATCH (Deviation!)"}")
            if (!isoMatch) append(" [ISO diff: ${actualIso - requestedIso}]")
            if (!expMatch) append(" [Time diff: ${(actualExp - requestedExpNs) / 1_000_000} ms]")
        }

        lastEvaluationSummary = evaluation
        log("EXPOSURE_VERIFY", "\n$evaluation")
    }

    fun onDngSaveStarted() {
        dngSaveStartTimeMs = System.currentTimeMillis()
        log("DNG_SAVE_START", "DNG processing and file write started")
    }

    fun logDngSaveBenchmark(isSuccess: Boolean, errorMessage: String? = null) {
        val saveDurationMs = System.currentTimeMillis() - dngSaveStartTimeMs
        val shotToShotMs = System.currentTimeMillis() - shutterPressTimeMs

        val summary = buildString {
            append(lastEvaluationSummary)
            append("\n• DNG write time: ${saveDurationMs} ms")
            append("\n• Shot-to-shot time: ${shotToShotMs} ms")
            if (!isSuccess && errorMessage != null) {
                append("\n• DNG ERROR: $errorMessage")
            }
        }
        lastEvaluationSummary = summary

        log(
            "TIMING_BENCHMARK",
            "DNG write: ${saveDurationMs} ms | Shot-to-Shot: ${shotToShotMs} ms | Success: $isSuccess ${errorMessage?.let { "($it)" } ?: ""}"
        )
    }

    // --- Check EXIF and metadata for DNG export ---
    fun checkDngMetadata(characteristics: CameraCharacteristics?, result: TotalCaptureResult) {
        if (characteristics == null) {
            log("DNG_METADATA_WARN", "CameraCharacteristics is NULL!")
            return
        }

        val missingKeys = mutableListOf<String>()

        if (result.get(CaptureResult.SENSOR_EXPOSURE_TIME) == null) missingKeys.add("SENSOR_EXPOSURE_TIME")
        if (result.get(CaptureResult.SENSOR_SENSITIVITY) == null) missingKeys.add("SENSOR_SENSITIVITY")
        if (result.get(CaptureResult.SENSOR_TIMESTAMP) == null) missingKeys.add("SENSOR_TIMESTAMP")
        if (characteristics.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT) == null) missingKeys.add("COLOR_FILTER_ARRANGEMENT")
        if (characteristics.get(CameraCharacteristics.SENSOR_CALIBRATION_TRANSFORM1) == null) missingKeys.add("CALIBRATION_TRANSFORM1")
        if (result.get(CaptureResult.COLOR_CORRECTION_TRANSFORM) == null) missingKeys.add("COLOR_CORRECTION_TRANSFORM")
        if (result.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT) == null) missingKeys.add("SENSOR_NEUTRAL_COLOR_POINT")

        if (missingKeys.isNotEmpty()) {
            val warn = "Missing EXIF/DNG keys (DngCreator may fail): ${missingKeys.joinToString(", ")}"
            log("DNG_METADATA_WARN", warn)
        } else {
            log("DNG_METADATA_OK", "All key EXIF and calibration metadata for DngCreator are present.")
        }
    }
}