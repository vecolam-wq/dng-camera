package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.os.Build
import android.os.Process
import com.example.camera.CameraDiagnostics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

/**
 * Rýchle náhľady fotiek počas behu aplikácie. Dekódovanie DNG trvá sekundy, preto sa po odfotení
 * na pozadí uloží JPEG do cache. Beží s najnižšou prioritou a počas fotenia čaká, aby ho nespomalilo.
 * JPEG namiesto bitmapy v RAM: 12 MP bitmapa má 48 MB, séria fotiek by zaplnila pamäť.
 */
object DngPreviewCache {
    private const val JPEG_QUALITY = 95
    private const val MAX_CACHE_BYTES = 600L * 1024 * 1024
    private const val BUSY_POLL_MS = 300L
    private const val WAIT_FOR_WORKER_MS = 15_000L

    private val dispatcher = Executors.newSingleThreadExecutor { task ->
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_LOWEST)
            task.run()
        }, "DngPreviewCache")
    }.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val queue = ArrayDeque<DngSaveResult>()
    private var workerRunning = false
    @Volatile private var decodingFile: File? = null
    private val isPaused = MutableStateFlow(false)

    /** Na pozadí sa nedekóduje, práca čaká bez budenia procesora, kým sa aplikácia nevráti. */
    fun setPaused(paused: Boolean) {
        isPaused.value = paused
    }

    private fun dir(context: Context) = File(context.cacheDir, "preview_cache").apply { mkdirs() }

    private fun fileFor(context: Context, result: DngSaveResult): File =
        File(dir(context), "${result.uri.toString().hashCode()}_${result.orientationDegrees}.jpg")

    /** Plné dekódovanie DNG s otočením podľa orientácie fotky. */
    fun decodeFull(context: Context, result: DngSaveResult): Bitmap? {
        val uri = result.uri ?: return null
        val targetDegrees = result.orientationDegrees
        val rawBmp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } ?: return null

        val needsRotation = when {
            (targetDegrees == 90 || targetDegrees == 270) && rawBmp.width > rawBmp.height -> true
            targetDegrees == 180 && rawBmp.height > rawBmp.width -> true
            targetDegrees != 0 && (targetDegrees == 180 || rawBmp.width > rawBmp.height) -> true
            else -> false
        }
        if (!needsRotation) return rawBmp
        val matrix = Matrix().apply { postRotate(targetDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
        if (rotated != rawBmp) rawBmp.recycle()
        return rotated
    }

    /** Náhľad z cache; ak ho práve pripravuje pozadie, chvíľu počká, aby sa DNG nedekódoval dvakrát. */
    suspend fun loadCached(context: Context, result: DngSaveResult): Bitmap? {
        val file = fileFor(context, result)
        val started = System.currentTimeMillis()
        while (decodingFile == file && System.currentTimeMillis() - started < WAIT_FOR_WORKER_MS) {
            delay(50)
        }
        if (!file.exists()) return null
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    fun store(context: Context, result: DngSaveResult, bitmap: Bitmap) {
        val file = fileFor(context, result)
        val temp = File(file.path + ".tmp")
        try {
            temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
            temp.renameTo(file)
            trim(context)
        } catch (e: Exception) {
            temp.delete()
            CameraDiagnostics.log("PREVIEW_CACHE", "Saving the preview failed: ${e.message}")
        }
    }

    /** Zaradí fotku na prípravu náhľadu. Najnovšia ide prvá; isBusy = práve sa fotí. */
    fun enqueue(context: Context, result: DngSaveResult, isBusy: () -> Boolean) {
        if (result.uri == null) return
        val appContext = context.applicationContext
        synchronized(queue) {
            queue.addFirst(result)
            if (workerRunning) return
            workerRunning = true
        }
        scope.launch {
            while (true) {
                isPaused.first { !it }
                while (isBusy()) delay(BUSY_POLL_MS)
                val next = synchronized(queue) {
                    queue.removeFirstOrNull().also { if (it == null) workerRunning = false }
                } ?: break
                prepare(appContext, next)
            }
        }
    }

    private fun prepare(context: Context, result: DngSaveResult) {
        val file = fileFor(context, result)
        if (file.exists()) return
        decodingFile = file
        val started = System.currentTimeMillis()
        try {
            val bitmap = decodeFull(context, result) ?: return
            store(context, result, bitmap)
            bitmap.recycle()
            CameraDiagnostics.log("PREVIEW_CACHE", "${result.fileName}: ready in ${System.currentTimeMillis() - started} ms, ${file.length() / 1024} kB")
        } catch (e: Throwable) {
            // Vrátane OutOfMemoryError: náhľad nie je dôležitejší než fotenie
            CameraDiagnostics.log("PREVIEW_CACHE", "${result.fileName}: preparation failed: ${e.message}")
        } finally {
            decodingFile = null
        }
    }

    private fun trim(context: Context) {
        val files = dir(context).listFiles()?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (file in files) {
            if (total <= MAX_CACHE_BYTES) break
            total -= file.length()
            file.delete()
        }
    }

    /** Zmaže všetky náhľady (štart a zatvorenie aplikácie). */
    fun clear(context: Context) {
        synchronized(queue) { queue.clear() }
        CoroutineScope(Dispatchers.IO).launch {
            dir(context.applicationContext).listFiles()?.forEach { it.delete() }
        }
    }
}
