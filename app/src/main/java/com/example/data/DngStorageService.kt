package com.example.data

import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.DngCreator
import android.media.ExifInterface
import android.media.Image
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import com.example.camera.CameraDiagnostics
import java.util.Locale

data class DngSaveResult(
    val fileName: String,
    val formattedSize: String,
    val uri: Uri?,
    val fullPath: String,
    val iso: Int = 100,
    val exposureTimeFormatted: String = "--",
    val evOffsetFormatted: String = "±0.0 EV",
    val lensLabel: String = "1x",
    val orientationDegrees: Int = 0
)

class DngStorageService(private val context: Context) {

    companion object {
        private const val TAG = "DngStorageService"
        private const val DIRECTORY_NAME = "DCIM/RawCamera"
        private const val MIME_TYPE_DNG = "image/x-adobe-dng"
    }

    suspend fun saveRawImage(
        image: Image,
        characteristics: CameraCharacteristics,
        captureResult: CaptureResult,
        deviceRotationDegrees: Int = 0,
        profileName: String = "PureRaw",
        iso: Int = 100,
        exposureTimeFormatted: String = "--",
        evOffsetFormatted: String = "±0.0 EV",
        lensLabel: String = "1x",
        customFileName: String? = null
    ): Result<DngSaveResult> = withContext(Dispatchers.IO) {
        val fileName = customFileName ?: run {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            "RAW_$timestamp.dng"
        }
        val tempFile = File(context.cacheDir, "temp_raw_${System.currentTimeMillis()}.dng")

        try {
            val sensorOrientation = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val facing = characteristics.get(CameraCharacteristics.LENS_FACING) ?: CameraCharacteristics.LENS_FACING_BACK
            val isFront = facing == CameraCharacteristics.LENS_FACING_FRONT

            // Štandardný Camera2 vzorec: pre zadnú kameru (sensor + device) % 360, pre prednú (sensor - device + 360) % 360
            val photoRotation = if (isFront) {
                (sensorOrientation - deviceRotationDegrees + 360) % 360
            } else {
                (sensorOrientation + deviceRotationDegrees) % 360
            }

            val exifOrientation = when (photoRotation) {
                90 -> ExifInterface.ORIENTATION_ROTATE_90
                180 -> ExifInterface.ORIENTATION_ROTATE_180
                270 -> ExifInterface.ORIENTATION_ROTATE_270
                else -> ExifInterface.ORIENTATION_NORMAL
            }

            CameraDiagnostics.log("ORIENTATION", "Sensor: $sensorOrientation°, Device: $deviceRotationDegrees°, Calculated: $photoRotation°, ExifTag: $exifOrientation")
            Log.d(TAG, "Zápis DNG: model=${Build.MODEL}, make=${Build.MANUFACTURER}, rotácia=$photoRotation°, exifTag=$exifOrientation")

            // 1. Zápis surových dát pomocou DngCreator (plná matica bez orezania a As-Shot WB)
            FileOutputStream(tempFile).use { fos ->
                DngCreator(characteristics, captureResult).use { dngCreator ->
                    dngCreator.setOrientation(exifOrientation)
                    dngCreator.setDescription("PureRaw Camera DNG")
                    dngCreator.writeImage(fos, image)
                }
            }

            // 2. Nastavenie EXIF s dynamickým výrobcom a modelom zariadenia
            try {
                val exif = ExifInterface(tempFile.absolutePath)
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, exifOrientation.toString())
                exif.setAttribute(ExifInterface.TAG_MAKE, Build.MANUFACTURER)
                exif.setAttribute(ExifInterface.TAG_MODEL, Build.MODEL)
                exif.setAttribute(ExifInterface.TAG_SOFTWARE, "PureRaw Camera")
                exif.setAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION, "PureRaw")
                exif.saveAttributes()
            } catch (e: Exception) {
                Log.w(TAG, "ExifInterface saveAttributes zlyhalo", e)
            }

            val fileSize = tempFile.length()
            if (fileSize <= 0L) {
                throw IllegalStateException("DngCreator vytvoril prázdny súbor (0B).")
            }

            // 3. Publikovanie do DCIM/RawCamera cez MediaStore
            val contentResolver = context.contentResolver
            val contentValues = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, MIME_TYPE_DNG)
                put(MediaStore.MediaColumns.SIZE, fileSize)
                put(MediaStore.MediaColumns.ORIENTATION, photoRotation)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, DIRECTORY_NAME)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }

            val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                ?: throw IllegalStateException("Nepodarilo sa vytvoriť záznam v MediaStore")

            contentResolver.openOutputStream(uri, "wt")?.use { os ->
                tempFile.inputStream().use { input ->
                    input.copyTo(os)
                }
                os.flush()
            } ?: throw IllegalStateException("Nepodarilo sa otvoriť stream pre MediaStore URI: $uri")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val finishValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                contentResolver.update(uri, finishValues, null, null)
            }

            val formattedSize = formatFileSize(fileSize)
            Log.d(TAG, "DNG úspešne uložené: $fileName ($formattedSize), profil: $profileName")
            Result.success(
                DngSaveResult(
                    fileName = fileName,
                    formattedSize = formattedSize,
                    uri = uri,
                    fullPath = "$DIRECTORY_NAME/$fileName",
                    iso = iso,
                    exposureTimeFormatted = exposureTimeFormatted,
                    evOffsetFormatted = evOffsetFormatted,
                    lensLabel = lensLabel,
                    orientationDegrees = photoRotation
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "Chyba pri zápise RAW DNG", e)
            Result.failure(e)
        } finally {
            try { image.close() } catch (e: Exception) { Log.w(TAG, "Chyba pri zatváraní Image buffera", e) }
            try { if (tempFile.exists()) tempFile.delete() } catch (_: Exception) {}
        }
    }

    private fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "-- MB"
        val mb = bytes.toDouble() / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}