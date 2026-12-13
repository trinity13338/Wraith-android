package app.wraith.client

import android.content.ContentResolver
import android.graphics.BitmapFactory
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.journeyapps.barcodescanner.Decoder

private val qrHints = mapOf(DecodeHintType.TRY_HARDER to true, DecodeHintType.CHARACTER_SET to "UTF-8")

// Fractional scaling can make ZXing estimate the wrong module count on dense codes. Retry on
// a slightly different pixel grid, reflecting it before detection for mirrored finder patterns.
private fun LuminanceSource.resampleMirrored(step: Int): LuminanceSource {
    val w = width * (step - 1) / step
    val h = height * (step - 1) / step
    if (w < 21 || h < 21) return this
    val src = matrix
    val dst = ByteArray(w * h)
    for (y in 0 until h) {
        val row = (y * step / (step - 1)) * width
        val end = (y + 1) * w - 1
        for (x in 0 until w) dst[end - x] = src[row + x * step / (step - 1)]
    }
    return PlanarYUVLuminanceSource(dst, w, h, 0, 0, w, h, false)
}

internal fun qrCameraDecoder(): Decoder {
    val reader = MultiFormatReader().apply {
        setHints(qrHints + (DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
    }
    // Spread retries over successive camera frames to keep live scanning responsive.
    return object : Decoder(reader) {
        private var frame = 0
        override fun toBitmap(source: LuminanceSource): BinaryBitmap {
            val pass = frame++ and 3
            val image = if (pass < 2) source else source.resampleMirrored(8)
            return super.toBitmap(if (pass % 2 == 0) image else image.invert())
        }
    }
}

/** Read just the selected image, off the UI thread. Bound compressed bytes and pixel memory separately. */
internal fun readQrImage(resolver: ContentResolver, uri: Uri): String? {
    val bytes = requireNotNull(resolver.openInputStream(uri)).bounded()
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    val width = options.outWidth
    val height = options.outHeight
    require(width in 1..65535 && height in 1..65535)
    var sample = 1
    while (width / sample * (height / sample).toLong() > 4_000_000L || maxOf(width, height) / sample > 4096) {
        sample *= 2
    }
    options.inSampleSize = sample
    options.inJustDecodeBounds = false
    val bitmap = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
    val source = try {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        // Transparent backgrounds on exported PNGs should read like white paper.
        if (bitmap.hasAlpha()) for (i in pixels.indices) if (pixels[i] ushr 24 < 128) pixels[i] = -1
        RGBLuminanceSource(w, h, pixels)
    } finally {
        bitmap.recycle()
    }

    return decodeQrImage(source)
}

internal fun decodeQrImage(source: LuminanceSource): String? {
    // QRCodeReader corrects orientation and mirrored symbols. Try both polarities and a
    // global threshold for high-contrast screenshots. PURE_BARCODE helps tightly cropped exports.
    val reader = QRCodeReader()
    val mirrored by lazy { source.resampleMirrored(20) }
    for (pass in 0..3) {
        val sample = if (pass < 2) source else mirrored
        val image = if (pass % 2 == 0) sample else sample.invert()
        val hybrid = BinaryBitmap(HybridBinarizer(image))
        try { return reader.decode(hybrid, qrHints).text } catch (_: ReaderException) {}
        val global = BinaryBitmap(GlobalHistogramBinarizer(image))
        try { return reader.decode(global, qrHints).text } catch (_: ReaderException) {}
        try { return reader.decode(global, qrHints + (DecodeHintType.PURE_BARCODE to true)).text } catch (_: ReaderException) {}
    }
    return null
}
