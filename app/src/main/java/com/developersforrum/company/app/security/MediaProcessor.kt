package com.developersforrum.company.app.security

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.webkit.MimeTypeMap
import android.media.MediaMetadataRetriever
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import com.developersforrum.company.app.nativecore.NativeAuthEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface DecodedPickResult {
    data class Ready(val bitmap: Bitmap) : DecodedPickResult
    data class Rejected(val reasonCode: String) : DecodedPickResult
}

data class PreparedMediaResult(
    val file: File,
    val fingerprintSha256: String,
    val byteSize: Int
)

data class PreparedPostPhotoResult(
    val file: File,
    val fingerprintSha256: String,
    val dhash64: String,
    val phash64: String,
    val byteSize: Int,
    val width: Int,
    val height: Int
)

data class InspectedPostVideo(
    val uri: Uri,
    val canonicalExt: String,
    val mimeType: String,
    val byteSize: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val suggestedThumbnails: List<Bitmap>,
    val headSha256: String
)

sealed interface VideoPickResult {
    data class Ready(val video: InspectedPostVideo) : VideoPickResult
    data class Rejected(val reasonCode: String) : VideoPickResult
}

object MediaProcessor {

    private const val MAX_BYTES = NativeAuthEngine.MAX_MEDIA_BYTES // 10 MB
    private const val MAX_VIDEO_BYTES = NativeAuthEngine.MAX_VIDEO_BYTES // 200 MB
    private val random = SecureRandom()

    suspend fun decodeAndValidatePick(
        context: Context,
        uri: Uri
    ): DecodedPickResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val declaredMime = resolver.getType(uri).orEmpty()
        val declaredExt = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(declaredMime)
            .orEmpty()

        val rawBytes = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16384)
            var total = 0L
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > MAX_BYTES) {
                    return@withContext DecodedPickResult.Rejected("FILE_TOO_LARGE")
                }
                out.write(buf, 0, read)
            }
            out.toByteArray()
        } ?: return@withContext DecodedPickResult.Rejected("EMPTY_OR_CORRUPT_MEDIA")

        val inspect = NativeAuthEngine.inspectMediaPayload(rawBytes, declaredExt, MAX_BYTES)
        if (!inspect.valid) {
            return@withContext DecodedPickResult.Rejected(inspect.errorCode)
        }

        // Read bounds safely first (anti decompression bomb guard)
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, boundsOpts)
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
            return@withContext DecodedPickResult.Rejected("CORRUPT_IMAGE")
        }

        val maxSide = 2400
        var sampleSize = 1
        while ((boundsOpts.outWidth / sampleSize) > maxSide || (boundsOpts.outHeight / sampleSize) > maxSide) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return@withContext DecodedPickResult.Rejected("CORRUPT_IMAGE")

        val exifOrientation = runCatching {
            ExifInterface(ByteArrayInputStream(rawBytes)).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val upright = applyExifOrientation(decoded, exifOrientation)
        DecodedPickResult.Ready(upright)
    }

    suspend fun cropCompressAndFingerprint(
        source: Bitmap,
        cropRectNormalized: RectF,
        isAvatar: Boolean,
        outputDir: File
    ): PreparedMediaResult = withContext(Dispatchers.IO) {
        val left = (cropRectNormalized.left.coerceIn(0f, 0.99f) * source.width).roundToInt()
        val top = (cropRectNormalized.top.coerceIn(0f, 0.99f) * source.height).roundToInt()
        val right = (cropRectNormalized.right.coerceIn(0.01f, 1f) * source.width).roundToInt()
        val bottom = (cropRectNormalized.bottom.coerceIn(0.01f, 1f) * source.height).roundToInt()

        val cropW = max(64, right - left).coerceAtMost(source.width - left)
        val cropH = max(64, bottom - top).coerceAtMost(source.height - top)

        val targetW = if (isAvatar) 1024 else 1600
        val targetH = if (isAvatar) 1024 else 900

        val destBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(destBitmap)
        val srcRect = Rect(left, top, left + cropW, top + cropH)
        val dstRect = Rect(0, 0, targetW, targetH)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, srcRect, dstRect, paint)

        var quality = 86
        var outBytes: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            destBitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            outBytes = stream.toByteArray()
            quality -= 10
        } while (outBytes.size > MAX_BYTES && quality >= 50)

        destBitmap.recycle()

        val fingerprint = NativeAuthEngine.sha256Bytes(outBytes)
        val randBytes = ByteArray(16)
        random.nextBytes(randBytes)
        val hexName = randBytes.joinToString("") { "%02x".format(it) }
        if (!outputDir.exists()) outputDir.mkdirs()
        val outFile = File(outputDir, "tf_${hexName}.jpg")
        outFile.writeBytes(outBytes)

        PreparedMediaResult(
            file = outFile,
            fingerprintSha256 = fingerprint,
            byteSize = outBytes.size
        )
    }

    suspend fun preparePostPhoto(
        context: Context,
        uri: Uri,
        outputDir: File
    ): PreparedPostPhotoResult? = withContext(Dispatchers.IO) {
        val decoded = when (val res = decodeAndValidatePick(context, uri)) {
            is DecodedPickResult.Ready -> res.bitmap
            is DecodedPickResult.Rejected -> return@withContext null
        }

        // Preserve aspect ratio within max 1920px bounding side (never upscale)
        val maxSide = 1920
        val srcW = decoded.width
        val srcH = decoded.height
        val scale = min(1f, maxSide.toFloat() / max(srcW, srcH).toFloat())
        val dstW = max(64, (srcW * scale).roundToInt())
        val dstH = max(64, (srcH * scale).roundToInt())

        val normalized = if (dstW != srcW || dstH != srcH) {
            Bitmap.createScaledBitmap(decoded, dstW, dstH, true).also {
                if (it != decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val dhash64 = computeBitmapDHash64(normalized)
        val phash64 = computeBitmapPHash64(normalized)

        var quality = 88
        var outBytes: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            normalized.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            outBytes = stream.toByteArray()
            quality -= 8
        } while (outBytes.size > MAX_BYTES && quality >= 52)

        val w = normalized.width
        val h = normalized.height
        normalized.recycle()

        val sha = NativeAuthEngine.sha256Bytes(outBytes)
        val randBytes = ByteArray(16)
        random.nextBytes(randBytes)
        val hexName = randBytes.joinToString("") { "%02x".format(it) }
        if (!outputDir.exists()) outputDir.mkdirs()
        val outFile = File(outputDir, "tf_post_${hexName}.jpg")
        outFile.writeBytes(outBytes)

        PreparedPostPhotoResult(
            file = outFile,
            fingerprintSha256 = sha,
            dhash64 = dhash64,
            phash64 = phash64,
            byteSize = outBytes.size,
            width = w,
            height = h
        )
    }

    suspend fun inspectPostVideo(
        context: Context,
        uri: Uri
    ): VideoPickResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val declaredMime = resolver.getType(uri).orEmpty()
        val declaredExt = MimeTypeMap.getSingleton()
            .getExtensionFromMimeType(declaredMime)
            .orEmpty()
            .ifBlank { "mp4" }

        val byteSize = queryUriSize(context, uri)
        if (byteSize <= 0L) {
            return@withContext VideoPickResult.Rejected("EMPTY_OR_CORRUPT_MEDIA")
        }
        if (byteSize > MAX_VIDEO_BYTES) {
            return@withContext VideoPickResult.Rejected("FILE_TOO_LARGE")
        }

        val headBuf = ByteArray(4096)
        val headRead = resolver.openInputStream(uri)?.use { input ->
            input.read(headBuf)
        } ?: -1
        if (headRead < 12) {
            return@withContext VideoPickResult.Rejected("EMPTY_OR_CORRUPT_MEDIA")
        }
        val headSlice = headBuf.copyOf(headRead)
        val inspect = NativeAuthEngine.inspectAnyMedia(headSlice, declaredExt, MAX_VIDEO_BYTES)
        if (!inspect.valid || inspect.category != "video") {
            return@withContext VideoPickResult.Rejected(inspect.errorCode.ifBlank { "UNSUPPORTED_MEDIA_FORMAT" })
        }

        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            runCatching { retriever.release() }
            return@withContext VideoPickResult.Rejected("CORRUPT_VIDEO")
        } finally {
            runCatching { retriever.release() }
        }

        if (durationMs <= 0L) {
            return@withContext VideoPickResult.Rejected("CORRUPT_VIDEO")
        }

        val thumbs = extractVideoThumbnails(context, uri, 0L, durationMs, 5)
        VideoPickResult.Ready(
            InspectedPostVideo(
                uri = uri,
                canonicalExt = inspect.canonicalExt,
                mimeType = inspect.detectedMime,
                byteSize = byteSize,
                durationMs = durationMs,
                width = width,
                height = height,
                suggestedThumbnails = thumbs,
                headSha256 = inspect.sha256Fingerprint
            )
        )
    }

    suspend fun extractVideoThumbnails(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long,
        count: Int = 5
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val safeStart = max(0L, startMs)
            val safeEnd = max(safeStart + 200L, endMs)
            val span = safeEnd - safeStart
            val safeCount = max(1, count)
            for (i in 0 until safeCount) {
                val frac = if (safeCount == 1) 0.5 else (i + 0.5) / safeCount.toDouble()
                val frameUs = (safeStart + (span * frac).toLong()) * 1000L
                val raw = retriever.getFrameAtTime(frameUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val thumbW = 320
                    val thumbH = max(180, (raw.height * (320f / max(1, raw.width))).roundToInt())
                    val scaled = Bitmap.createScaledBitmap(raw, thumbW, thumbH, true)
                    if (scaled != raw) raw.recycle()
                    result.add(scaled)
                }
            }
        } catch (_: Exception) {
            // Leave whatever frames decoded cleanly
        } finally {
            runCatching { retriever.release() }
        }
        result
    }

    suspend fun prepareCustomThumbnail(
        context: Context,
        uri: Uri,
        outputDir: File
    ): Pair<Bitmap, PreparedPostPhotoResult>? = withContext(Dispatchers.IO) {
        val decoded = when (val res = decodeAndValidatePick(context, uri)) {
            is DecodedPickResult.Ready -> res.bitmap
            is DecodedPickResult.Rejected -> return@withContext null
        }
        val prepared = cropCompressAndFingerprint(
            source = decoded,
            cropRectNormalized = RectF(0f, 0f, 1f, 1f),
            isAvatar = false,
            outputDir = outputDir
        )
        val thumbBmp = Bitmap.createScaledBitmap(decoded, 320, 180, true)
        val bytes = prepared.file.readBytes()
        val res = PreparedPostPhotoResult(
            file = prepared.file,
            fingerprintSha256 = prepared.fingerprintSha256,
            dhash64 = computeBitmapDHash64(thumbBmp),
            phash64 = computeBitmapPHash64(thumbBmp),
            byteSize = bytes.size,
            width = 1600,
            height = 900
        )
        decoded.recycle()
        thumbBmp to res
    }

    suspend fun prepareSubtitleFile(
        context: Context,
        uri: Uri,
        outputDir: File
    ): Pair<File, String>? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bytes = resolver.openInputStream(uri)?.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                total += n
                if (total > 5L * 1024L * 1024L) return@withContext null
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } ?: return@withContext null

        val rawHead = String(bytes, 0, min(bytes.size, 64), Charsets.UTF_8)
        val ext = if (rawHead.startsWith("WEBVTT")) "vtt" else "srt"
        val inspect = NativeAuthEngine.inspectAnyMedia(bytes, ext, 5L * 1024L * 1024L)
        if (!inspect.valid || inspect.category != "subtitle") return@withContext null

        val randBytes = ByteArray(12)
        random.nextBytes(randBytes)
        val hexName = randBytes.joinToString("") { "%02x".format(it) }
        if (!outputDir.exists()) outputDir.mkdirs()
        val outFile = File(outputDir, "tf_sub_${hexName}.${inspect.canonicalExt}")
        outFile.writeBytes(bytes)
        outFile to inspect.canonicalExt
    }

    fun queryUriSize(context: Context, uri: Uri): Long {
        val resolver = context.contentResolver
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        val sz = cursor.getLong(idx)
                        if (sz > 0L) return sz
                    }
                }
            }
        }
        return runCatching {
            resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L)
    }

    private fun computeBitmapDHash64(bitmap: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        val pixels = IntArray(9 * 8)
        small.getPixels(pixels, 0, 9, 0, 0, 9, 8)
        if (small != bitmap) small.recycle()
        val gray = ByteArray(9 * 8)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255).toByte()
        }
        return NativeAuthEngine.computeDHash64(gray)
    }

    private fun computeBitmapPHash64(bitmap: Bitmap): String {
        val small = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
        val pixels = IntArray(32 * 32)
        small.getPixels(pixels, 0, 32, 0, 0, 32, 32)
        if (small != bitmap) small.recycle()
        val gray = ByteArray(32 * 32)
        for (i in pixels.indices) {
            val c = pixels[i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            gray[i] = ((299 * r + 587 * g + 114 * b) / 1000).coerceIn(0, 255).toByte()
        }
        return NativeAuthEngine.computePHash64(gray)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            rotated
        }.getOrDefault(bitmap)
    }
}
