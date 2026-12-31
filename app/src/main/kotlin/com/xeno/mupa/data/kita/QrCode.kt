package com.xeno.mupa.data.kita

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** Membuat dan membaca kode QR, semuanya di HP. */
internal object QrCode {
    /** Satu piksel per kotak, tanpa tepi putih; diperbesar saat digambar. */
    fun draw(text: String): Bitmap {
        val matrix = Encoder.encode(text, ErrorCorrectionLevel.L, mapOf(EncodeHintType.CHARACTER_SET to "ISO-8859-1")).matrix
        val pixels = IntArray(matrix.width * matrix.height) { i ->
            if (matrix.get(i % matrix.width, i / matrix.width).toInt() == 1) Color.BLACK else Color.WHITE
        }
        return Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888)
    }

    fun read(bitmap: Bitmap): String? {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return read(RGBLuminanceSource(bitmap.width, bitmap.height, pixels), thorough = true)
    }

    /** [luminance] = lapisan terang-gelap dari kamera. */
    fun read(luminance: ByteArray, rowStride: Int, width: Int, height: Int): String? {
        // Kode dibidik di tengah; pinggir gambar tidak perlu diperiksa.
        val side = minOf(width, height)
        return read(PlanarYUVLuminanceSource(luminance, rowStride, height, (width - side) / 2, (height - side) / 2, side, side, false), thorough = false)
    }

    private fun read(source: LuminanceSource, thorough: Boolean): String? = try {
        val hints = if (thorough) mapOf(DecodeHintType.TRY_HARDER to true) else null
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    } catch (_: com.google.zxing.ReaderException) {
        null
    }
}
