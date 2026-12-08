package com.yearos.android.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.File
import java.io.RandomAccessFile
import java.util.UUID

sealed class ImageValidationResult {
    data class Valid(
        val format: SupportedImageFormat,
        val width: Int,
        val height: Int,
        val byteCount: Int,
    ) : ImageValidationResult()

    data class Invalid(val reason: String, val isSizeExceeded: Boolean = false) : ImageValidationResult()
}

enum class SupportedImageFormat(val mimeType: String, val extension: String) {
    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp"),
}

sealed class PickedVisionImageResult {
    data class Success(val uri: String) : PickedVisionImageResult()
    data class Error(val message: String) : PickedVisionImageResult()
}

object YearOsImageValidator {
    const val MAX_DIMENSION_PX = 8192
    const val MAX_PIXEL_COUNT = 16_777_216L // 16 MP -> <= 64 MB ARGB_8888 raw pixels
    const val MAX_DECODE_VERIFY_DIM_PX = 1024
    const val MAX_PICKED_IMAGE_BYTES = 20L * 1024L * 1024L

    private val ALLOWED_MIMES = setOf("image/jpeg", "image/jpg", "image/png", "image/webp")

    fun decodeAndValidateBase64(
        encoded: String,
        maxDecodedBytes: Int,
    ): Pair<ByteArray, SupportedImageFormat>? {
        val decoded = try {
            Base64.decode(encoded, Base64.DEFAULT)
        } catch (_: IllegalArgumentException) {
            throw ImageValidationException("Corrupted base64 vision image in backup.")
        }
        if (decoded.isEmpty()) {
            throw ImageValidationException("Embedded vision image is empty.")
        }
        if (decoded.size > maxDecodedBytes) {
            throw ImageSizeValidationException("Embedded image exceeds single-image limit.")
        }
        when (val result = validateImageBytes(decoded, maxDecodedBytes.toLong())) {
            is ImageValidationResult.Valid -> return decoded to result.format
            is ImageValidationResult.Invalid -> {
                if (result.isSizeExceeded) {
                    throw ImageSizeValidationException(result.reason)
                } else {
                    throw ImageValidationException(result.reason)
                }
            }
        }
    }

    fun validateImageBytes(
        bytes: ByteArray,
        maxBytes: Long,
    ): ImageValidationResult {
        if (bytes.isEmpty()) {
            return ImageValidationResult.Invalid("Image payload is empty.")
        }
        if (bytes.size.toLong() > maxBytes) {
            return ImageValidationResult.Invalid(
                "Image exceeds allowed byte limit.",
                isSizeExceeded = true,
            )
        }

        val headerFormat = detectFormatFromBytes(bytes)
            ?: return ImageValidationResult.Invalid("Unsupported or malformed image header.")

        if (!hasCompleteContainerEnd(bytes, headerFormat)) {
            return ImageValidationResult.Invalid("Image payload is truncated or incomplete.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOk = runCatching {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        }.isSuccess
        if (!boundsOk) {
            return ImageValidationResult.Invalid("Unable to inspect image dimensions.")
        }

        val mimeCheck = checkBoundsAndMime(bounds, headerFormat)
        if (mimeCheck != null) return mimeCheck

        val sampleSize = computeVerifySampleSize(bounds.outWidth, bounds.outHeight)
        val decodeOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = false
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap: Bitmap? = null
        return try {
            bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
            if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
                ImageValidationResult.Invalid("Image could not be decoded safely.")
            } else {
                ImageValidationResult.Valid(
                    format = headerFormat,
                    width = bounds.outWidth,
                    height = bounds.outHeight,
                    byteCount = bytes.size,
                )
            }
        } catch (_: Throwable) {
            ImageValidationResult.Invalid("Image decode failed safely.")
        } finally {
            bitmap?.recycle()
        }
    }

    fun validateAndCopyPickedImage(
        context: Context,
        uri: Uri,
    ): PickedVisionImageResult {
        val tempDir = File(context.cacheDir, "vision_pick_tmp").apply { mkdirs() }
        val tempFile = File(tempDir, "pick_${UUID.randomUUID()}.tmp")
        try {
            var totalCopied = 0L
            val buffer = ByteArray(16 * 1024)
            val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
                ?: return PickedVisionImageResult.Error("Could not read the selected photo.")
            input.use { stream ->
                tempFile.outputStream().use { output ->
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalCopied += read
                        if (totalCopied > MAX_PICKED_IMAGE_BYTES) {
                            return PickedVisionImageResult.Error("Image is larger than 20 MB limit.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (totalCopied <= 0L) {
                return PickedVisionImageResult.Error("Selected photo is empty.")
            }

            val validation = validateImageFile(tempFile, MAX_PICKED_IMAGE_BYTES)
            if (validation is ImageValidationResult.Invalid) {
                return PickedVisionImageResult.Error(validation.reason)
            }
            val valid = validation as ImageValidationResult.Valid
            val visionDir = File(context.filesDir, "vision").apply { mkdirs() }
            val finalFile = File(visionDir, "vision_${UUID.randomUUID()}.${valid.format.extension}")
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            return PickedVisionImageResult.Success(Uri.fromFile(finalFile).toString())
        } catch (t: Throwable) {
            return PickedVisionImageResult.Error(
                "Failed to import photo: ${t.localizedMessage ?: "unknown error"}",
            )
        } finally {
            if (tempFile.exists()) {
                tempFile.delete()
            }
        }
    }

    fun validateImageFile(
        file: File,
        maxBytes: Long = MAX_PICKED_IMAGE_BYTES,
    ): ImageValidationResult {
        if (!file.exists() || !file.isFile) {
            return ImageValidationResult.Invalid("Image file does not exist.")
        }
        val length = file.length()
        if (length <= 0L) {
            return ImageValidationResult.Invalid("Selected photo is empty.")
        }
        if (length > maxBytes) {
            return ImageValidationResult.Invalid(
                "Image exceeds allowed file size limit.",
                isSizeExceeded = true,
            )
        }

        val head = ByteArray(16)
        val tailLen = length.coerceAtMost(32L).toInt()
        val tail = ByteArray(tailLen)
        runCatching {
            RandomAccessFile(file, "r").use { raf ->
                raf.readFully(head, 0, length.coerceAtMost(16L).toInt())
                raf.seek(length - tailLen)
                raf.readFully(tail, 0, tailLen)
            }
        }.getOrElse {
            return ImageValidationResult.Invalid("Unable to read image file.")
        }

        val headerFormat = detectFormatFromBytes(head, length)
            ?: return ImageValidationResult.Invalid("Selected file is not a supported JPEG, PNG, or WebP image.")

        if (!hasCompleteContainerEndFromHeadAndTail(head, tail, length, headerFormat)) {
            return ImageValidationResult.Invalid("Selected image file is truncated or malformed.")
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsOk = runCatching {
            BitmapFactory.decodeFile(file.absolutePath, bounds)
        }.isSuccess
        if (!boundsOk) {
            return ImageValidationResult.Invalid("Could not inspect selected image.")
        }

        val mimeCheck = checkBoundsAndMime(bounds, headerFormat)
        if (mimeCheck != null) return mimeCheck

        val sampleSize = computeVerifySampleSize(bounds.outWidth, bounds.outHeight)
        val decodeOpts = BitmapFactory.Options().apply {
            inJustDecodeBounds = false
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var bitmap: Bitmap? = null
        return try {
            bitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
            if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) {
                ImageValidationResult.Invalid("Selected image could not be decoded safely.")
            } else {
                ImageValidationResult.Valid(
                    format = headerFormat,
                    width = bounds.outWidth,
                    height = bounds.outHeight,
                    byteCount = length.toInt(),
                )
            }
        } catch (_: Throwable) {
            ImageValidationResult.Invalid("Selected image could not be decoded safely.")
        } finally {
            bitmap?.recycle()
        }
    }

    private fun checkBoundsAndMime(
        bounds: BitmapFactory.Options,
        headerFormat: SupportedImageFormat,
    ): ImageValidationResult.Invalid? {
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return ImageValidationResult.Invalid("Image has invalid or nonpositive dimensions.")
        }
        if (bounds.outWidth > MAX_DIMENSION_PX || bounds.outHeight > MAX_DIMENSION_PX) {
            return ImageValidationResult.Invalid(
                "Image dimensions exceed safe maximum (${MAX_DIMENSION_PX}px).",
            )
        }
        val pixels = bounds.outWidth.toLong() * bounds.outHeight.toLong()
        if (pixels > MAX_PIXEL_COUNT) {
            return ImageValidationResult.Invalid(
                "Image resolution exceeds safe memory limit (16 MP).",
            )
        }
        val outMime = bounds.outMimeType?.trim()?.lowercase()
        if (!outMime.isNullOrEmpty()) {
            if (outMime !in ALLOWED_MIMES) {
                return ImageValidationResult.Invalid("Unsupported image format ($outMime).")
            }
            val matchesHeader = when (headerFormat) {
                SupportedImageFormat.JPEG -> outMime == "image/jpeg" || outMime == "image/jpg"
                SupportedImageFormat.PNG -> outMime == "image/png"
                SupportedImageFormat.WEBP -> outMime == "image/webp"
            }
            if (!matchesHeader) {
                return ImageValidationResult.Invalid("Image content does not match declared header.")
            }
        }
        return null
    }

    private fun computeVerifySampleSize(width: Int, height: Int): Int {
        var sample = 1
        while ((width / sample) > MAX_DECODE_VERIFY_DIM_PX || (height / sample) > MAX_DECODE_VERIFY_DIM_PX) {
            sample *= 2
        }
        return sample
    }

    private fun detectFormatFromBytes(bytes: ByteArray, totalLength: Long = bytes.size.toLong()): SupportedImageFormat? {
        if (totalLength < 12) {
            // Minimal JPEG could be very small (>= 4 bytes? No real JPEG < 12 bytes, minimum ~100 bytes)
            if (bytes.size >= 4 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
                return SupportedImageFormat.JPEG
            }
            return null
        }
        // JPEG: FF D8 FF (SOI + marker)
        if (bytes.size >= 3 &&
            bytes[0] == 0xFF.toByte() &&
            bytes[1] == 0xD8.toByte() &&
            bytes[2] == 0xFF.toByte()
        ) {
            return SupportedImageFormat.JPEG
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytes.size >= 8 &&
            bytes[0] == 0x89.toByte() &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte() &&
            bytes[4] == 0x0D.toByte() &&
            bytes[5] == 0x0A.toByte() &&
            bytes[6] == 0x1A.toByte() &&
            bytes[7] == 0x0A.toByte()
        ) {
            return SupportedImageFormat.PNG
        }
        // WEBP: "RIFF" <4 bytes size> "WEBP"
        if (bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() &&
            bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() &&
            bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() &&
            bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() &&
            bytes[11] == 'P'.code.toByte()
        ) {
            return SupportedImageFormat.WEBP
        }
        return null
    }

    private fun hasCompleteContainerEnd(bytes: ByteArray, format: SupportedImageFormat): Boolean {
        return hasCompleteContainerEndFromHeadAndTail(bytes, bytes, bytes.size.toLong(), format)
    }

    private fun hasCompleteContainerEndFromHeadAndTail(
        head: ByteArray,
        tail: ByteArray,
        totalLength: Long,
        format: SupportedImageFormat,
    ): Boolean {
        return when (format) {
            SupportedImageFormat.JPEG -> {
                if (totalLength < 4 || tail.size < 2) return false
                var endIdx = tail.lastIndex
                // Allow at most 2 trailing 0x00 padding bytes occasionally emitted by encoders
                var zeroSkipped = 0
                while (endIdx >= 1 && tail[endIdx] == 0.toByte() && zeroSkipped < 2) {
                    endIdx--
                    zeroSkipped++
                }
                endIdx >= 1 && tail[endIdx - 1] == 0xFF.toByte() && tail[endIdx] == 0xD9.toByte()
            }
            SupportedImageFormat.PNG -> {
                // Minimum valid PNG + IEND is > 20 bytes and ends with IEND + CRC (49 45 4E 44 AE 42 60 82)
                if (totalLength < 20 || tail.size < 8) return false
                val start = tail.size - 8
                tail[start] == 0x49.toByte() &&
                    tail[start + 1] == 0x45.toByte() &&
                    tail[start + 2] == 0x4E.toByte() &&
                    tail[start + 3] == 0x44.toByte() &&
                    tail[start + 4] == 0xAE.toByte() &&
                    tail[start + 5] == 0x42.toByte() &&
                    tail[start + 6] == 0x60.toByte() &&
                    tail[start + 7] == 0x82.toByte()
            }
            SupportedImageFormat.WEBP -> {
                if (head.size < 12 || totalLength < 12) return false
                val riffSize = ((head[4].toInt() and 0xFF)) or
                    ((head[5].toInt() and 0xFF) shl 8) or
                    ((head[6].toInt() and 0xFF) shl 16) or
                    ((head[7].toInt() and 0xFF) shl 24)
                val expectedTotal = riffSize.toLong() + 8L
                riffSize >= 4 && totalLength >= expectedTotal
            }
        }
    }
}

class ImageValidationException(message: String) : IllegalArgumentException(message)
class ImageSizeValidationException(message: String) : IllegalArgumentException(message)
