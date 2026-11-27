package com.example.core.barcode

import android.graphics.Bitmap
import android.graphics.Color
import androidx.camera.core.ImageProxy
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.domain.models.BarcodeFormatType
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.MultiFormatWriter
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object BarcodeService {

  fun computeEan13CheckDigit(firstTwelveDigits: String): Int {
    require(firstTwelveDigits.length == 12 && firstTwelveDigits.all { it.isDigit() }) {
      "EAN-13 base must be 12 numeric digits"
    }
    var sum = 0
    for (i in 0 until 12) {
      val digit = firstTwelveDigits[i].digitToInt()
      sum += if (i % 2 == 0) digit else digit * 3
    }
    return (10 - (sum % 10)) % 10
  }

  fun isValidEan13(code: String): Boolean {
    if (code.length != 13 || !code.all { it.isDigit() }) return false
    return computeEan13CheckDigit(code.substring(0, 12)) == code[12].digitToInt()
  }

  fun generateEan13(seedNumber: Long): String {
    val body = (890_000_000_000L + (kotlin.math.abs(seedNumber) % 999_999_999L))
      .toString()
      .padStart(12, '0')
      .take(12)
    return "$body${computeEan13CheckDigit(body)}"
  }

  fun computeEan8CheckDigit(firstSevenDigits: String): Int {
    require(firstSevenDigits.length == 7 && firstSevenDigits.all { it.isDigit() }) {
      "EAN-8 base must be 7 numeric digits"
    }
    var sum = 0
    for (i in 0 until 7) {
      val digit = firstSevenDigits[i].digitToInt()
      sum += if (i % 2 == 0) digit * 3 else digit
    }
    return (10 - (sum % 10)) % 10
  }

  fun isValidEan8(code: String): Boolean {
    if (code.length != 8 || !code.all { it.isDigit() }) return false
    return computeEan8CheckDigit(code.substring(0, 7)) == code[7].digitToInt()
  }

  fun generateEan8(seedNumber: Long): String {
    val body = (890_000_0L + (kotlin.math.abs(seedNumber) % 9_999L))
      .toString()
      .padStart(7, '0')
      .take(7)
    return "$body${computeEan8CheckDigit(body)}"
  }

  fun computeUpcACheckDigit(firstElevenDigits: String): Int {
    require(firstElevenDigits.length == 11 && firstElevenDigits.all { it.isDigit() }) {
      "UPC-A base must be 11 numeric digits"
    }
    var oddSum = 0
    var evenSum = 0
    for (i in 0 until 11) {
      val d = firstElevenDigits[i].digitToInt()
      if (i % 2 == 0) oddSum += d else evenSum += d
    }
    val total = oddSum * 3 + evenSum
    return (10 - (total % 10)) % 10
  }

  fun isValidUpcA(code: String): Boolean {
    if (code.length != 12 || !code.all { it.isDigit() }) return false
    return computeUpcACheckDigit(code.substring(0, 11)) == code[11].digitToInt()
  }

  fun generateUpcA(seedNumber: Long): String {
    val body = (100_000_000_00L + (kotlin.math.abs(seedNumber) % 999_999_999L))
      .toString()
      .padStart(11, '0')
      .take(11)
    return "$body${computeUpcACheckDigit(body)}"
  }

  fun generateForFormat(format: BarcodeFormatType, seed: Long = System.currentTimeMillis()): String {
    return when (format) {
      BarcodeFormatType.EAN_13 -> generateEan13(seed)
      BarcodeFormatType.EAN_8 -> generateEan8(seed)
      BarcodeFormatType.UPC_A -> generateUpcA(seed)
      BarcodeFormatType.CODE_128 -> "DKD-${seed % 10_000_000L}"
      BarcodeFormatType.QR_CODE -> "DKD-SKU-${seed % 10_000_000L}"
    }
  }

  fun detectBarcodeType(code: String): BarcodeFormatType {
    val clean = code.trim()
    return when {
      isValidEan13(clean) -> BarcodeFormatType.EAN_13
      isValidEan8(clean) -> BarcodeFormatType.EAN_8
      isValidUpcA(clean) -> BarcodeFormatType.UPC_A
      clean.startsWith("http", ignoreCase = true) || clean.contains("\n") || clean.length > 32 ->
        BarcodeFormatType.QR_CODE
      else -> BarcodeFormatType.CODE_128
    }
  }

  fun validateBarcode(code: String, format: BarcodeFormatType): AppResult<Unit> {
    val clean = code.trim()
    if (clean.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Barcode value cannot be empty"))
    }
    return when (format) {
      BarcodeFormatType.EAN_13 ->
        if (isValidEan13(clean)) AppResult.Success(Unit)
        else AppResult.Failure(AppError.ValidationError("Invalid EAN-13 code or checksum (must be 13 digits)"))
      BarcodeFormatType.EAN_8 ->
        if (isValidEan8(clean)) AppResult.Success(Unit)
        else AppResult.Failure(AppError.ValidationError("Invalid EAN-8 code or checksum (must be 8 digits)"))
      BarcodeFormatType.UPC_A ->
        if (isValidUpcA(clean)) AppResult.Success(Unit)
        else AppResult.Failure(AppError.ValidationError("Invalid UPC-A code or checksum (must be 12 digits)"))
      BarcodeFormatType.CODE_128 ->
        if (clean.all { it.code in 32..126 } && clean.length <= 64) AppResult.Success(Unit)
        else AppResult.Failure(AppError.ValidationError("Code 128 supports printable ASCII up to 64 characters"))
      BarcodeFormatType.QR_CODE ->
        if (clean.length <= 1024) AppResult.Success(Unit)
        else AppResult.Failure(AppError.ValidationError("QR payload is too long"))
    }
  }

  fun generateBarcodeBitmap(
    code: String,
    format: BarcodeFormatType,
    widthPx: Int = 600,
    heightPx: Int = 220,
  ): Bitmap {
    val zxingFormat =
      when (format) {
        BarcodeFormatType.EAN_13 -> BarcodeFormat.EAN_13
        BarcodeFormatType.EAN_8 -> BarcodeFormat.EAN_8
        BarcodeFormatType.UPC_A -> BarcodeFormat.UPC_A
        BarcodeFormatType.CODE_128 -> BarcodeFormat.CODE_128
        BarcodeFormatType.QR_CODE -> BarcodeFormat.QR_CODE
      }
    val hints =
      mapOf(
        EncodeHintType.MARGIN to 1,
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
      )
    val matrix = MultiFormatWriter().encode(code.trim(), zxingFormat, widthPx, heightPx, hints)
    val pixels = IntArray(matrix.width * matrix.height)
    for (y in 0 until matrix.height) {
      val offset = y * matrix.width
      for (x in 0 until matrix.width) {
        pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
      }
    }
    return Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
      setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
    }
  }

  fun decodeCameraImageProxy(imageProxy: ImageProxy): String? {
    val plane = imageProxy.planes.firstOrNull() ?: return null
    val buffer = plane.buffer
    val data = ByteArray(buffer.remaining())
    buffer.get(data)

    val width = imageProxy.width
    val height = imageProxy.height
    return try {
      val source =
        PlanarYUVLuminanceSource(
          data,
          plane.rowStride.coerceAtLeast(width),
          height,
          0,
          0,
          width,
          height,
          false,
        )
      val bitmap = BinaryBitmap(HybridBinarizer(source))
      MultiFormatReader().decodeWithState(bitmap)?.text?.trim()?.takeIf { it.isNotEmpty() }
    } catch (_: Throwable) {
      null
    }
  }
}
