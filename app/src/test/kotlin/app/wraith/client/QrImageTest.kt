package app.wraith.client

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatWriter
import com.google.zxing.RGBLuminanceSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QrImageTest {
    // Scale by a fractional number of pixels per module, like a QR in a screenshot.
    private fun image(text: String, transform: Int, gallery: Boolean): LuminanceSource {
        val qr = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8"))
        val side = if (gallery) 850 else 846
        val width = if (gallery) 1080 else side
        val height = if (gallery) 2400 else side
        val left = if (gallery) 81 else 0
        val top = if (gallery) 643 else 0
        val inverted = (transform and 1) != 0
        val mirror = (transform and 2) != 0
        val rotate = (transform and 4) != 0
        val pixels = IntArray(width * height) { if (inverted) 0 else -1 }
        for (y in 0 until side) for (x in 0 until side) {
            val u = (if (mirror) side - 1 - x else x) * qr.width / side
            val v = y * qr.height / side
            val dark = if (rotate) qr[qr.width - 1 - v, u] else qr[u, v]
            pixels[(y + top) * width + left + x] = if (dark xor inverted) 0 else -1
        }
        return RGBLuminanceSource(width, height, pixels)
    }

    private fun camera(image: LuminanceSource): String? {
        val decoder = qrCameraDecoder()
        repeat(4) { decoder.decode(image)?.let { return it.text } }
        return null
    }

    @Test fun subscriptionLinksSurviveBothDecoders() {
        val links = listOf(
            "https://example.test/subscribe?k=abc%2Bdef&name=подписка🚀",
            "happ://add/https%3A%2F%2Fexample.test%2FabCD",
            "https://example.test/" + "98df7".repeat(510)
        )
        for (link in links) for (transform in 0..7) {
            assertEquals("camera transform $transform", link, camera(image(link, transform, false)))
            assertEquals("gallery transform $transform", link, decodeQrImage(image(link, transform, true)))
        }
    }

    @Test fun emptyFrameIsIgnored() {
        val blank = RGBLuminanceSource(320, 320, IntArray(320 * 320))
        assertNull(camera(blank))
        assertNull(decodeQrImage(blank))
    }
}
