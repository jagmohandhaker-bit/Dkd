package com.example.core.printing

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.core.barcode.BarcodeService
import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.storage.LocalPreferencesDataSource
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.BarcodeFormatType
import com.example.domain.models.BusinessProfile
import com.example.domain.models.BusinessTaxSettings
import com.example.domain.models.GeneratedReport
import com.example.domain.models.InvoiceSettings
import com.example.domain.models.InvoiceTemplateType
import com.example.domain.models.Payment
import com.example.domain.models.PrintPaperFormat
import com.example.domain.models.PurchaseInvoice
import com.example.domain.models.SalesInvoice
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.Charset
import java.util.UUID

data class BarcodeLabelSpec(
  val productName: String,
  val sku: String?,
  val pricePaise: Long,
  val barcodeValue: String,
  val format: BarcodeFormatType,
  val copies: Int = 1,
)

data class PairedBluetoothPrinter(
  val name: String,
  val address: String,
)

class PdfAndPrintService(
  private val context: Context,
  private val localPreferences: LocalPreferencesDataSource,
) {

  fun generateInvoicePdf(
    invoice: SalesInvoice,
    businessProfile: BusinessProfile?,
    taxSettings: BusinessTaxSettings?,
    invoiceSettings: InvoiceSettings?,
    template: InvoiceTemplateType = InvoiceTemplateType.MODERN_ORANGE,
    paperFormat: PrintPaperFormat = PrintPaperFormat.A4,
    customFooter: String = "",
    includeQrCode: Boolean = true,
  ): File {
    val dir = localPreferences.getPdfDirectory().apply { mkdirs() }
    val safeNum = invoice.invoiceNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val outFile = File(dir, "INV_${safeNum}_${System.currentTimeMillis()}.pdf")

    val (pageW, pageH, margin) =
      when (paperFormat) {
        PrintPaperFormat.A4 -> Triple(595, 842, 32f)
        PrintPaperFormat.THERMAL_80MM -> Triple(226, 700, 10f)
        PrintPaperFormat.THERMAL_58MM -> Triple(164, 650, 8f)
      }

    val isThermal = paperFormat != PrintPaperFormat.A4
    val doc = PdfDocument()
    return try {
      val accentColor =
        when (template) {
          InvoiceTemplateType.MODERN_ORANGE -> Color.rgb(0xFF, 0x6B, 0x00)
          InvoiceTemplateType.CLASSIC_GST -> Color.rgb(0x11, 0x11, 0x11)
          InvoiceTemplateType.COMPACT_THERMAL -> Color.rgb(0x2B, 0x2B, 0x2B)
        }

      val titlePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = accentColor
          textSize = if (isThermal) 11f else 18f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
      val boldPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.BLACK
          textSize = if (isThermal) 7.5f else 10.5f
          typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
      val bodyPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = Color.DKGRAY
          textSize = if (isThermal) 7f else 9.5f
        }
      val linePaint =
        Paint().apply {
          color = Color.LTGRAY
          strokeWidth = 0.8f
        }
      val headerBgPaint =
        Paint().apply {
          color =
            if (template == InvoiceTemplateType.MODERN_ORANGE) Color.rgb(0xFF, 0xF3, 0xEA)
            else Color.rgb(0xF3, 0xF4, 0xF6)
        }

      var pageNum = 1
      var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
      var canvas = page.canvas
      var y = margin + (if (isThermal) 8f else 14f)

      fun startNewPageIfNeeded(neededHeight: Float) {
        if (y + neededHeight > pageH - margin) {
          doc.finishPage(page)
          pageNum++
          page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
          canvas = page.canvas
          y = margin + 12f
        }
      }

    // Header
    val shopName = businessProfile?.businessName?.ifBlank { AppConstants.APP_NAME } ?: AppConstants.APP_NAME
    if (!isThermal) {
      val logoBmp = loadLogoBitmap(businessProfile?.logoUri)
      var textStartX = margin
      if (logoBmp != null) {
        val dst = Rect(margin.toInt(), margin.toInt(), (margin + 44).toInt(), (margin + 44).toInt())
        canvas.drawBitmap(logoBmp, null, dst, null)
        textStartX = margin + 54f
      }
      canvas.drawText(shopName, textStartX, y, titlePaint)
      val gstin = taxSettings?.gstin?.takeIf { it.isNotBlank() } ?: businessProfile?.gstin
      y += 14f
      if (!businessProfile?.address.isNullOrBlank()) {
        canvas.drawText(businessProfile.address.take(64), textStartX, y, bodyPaint)
        y += 12f
      }
      val contactLine =
        listOfNotNull(
          businessProfile?.phone?.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
          gstin?.let { "GSTIN: $it" },
        ).joinToString(" | ")
      if (contactLine.isNotEmpty()) {
        canvas.drawText(contactLine, textStartX, y, bodyPaint)
        y += 12f
      }
      val typeTitle =
        when (invoice.invoiceType) {
          com.example.domain.models.InvoiceType.TAX_INVOICE -> "TAX INVOICE"
          com.example.domain.models.InvoiceType.BILL_OF_SUPPLY -> "BILL OF SUPPLY"
          com.example.domain.models.InvoiceType.RETAIL_RECEIPT -> "RETAIL INVOICE"
        }
      val badgeW = boldPaint.measureText(typeTitle) + 18f
      canvas.drawRect(pageW - margin - badgeW, margin, pageW - margin, margin + 22f, headerBgPaint)
      canvas.drawText(typeTitle, pageW - margin - badgeW + 9f, margin + 15f, boldPaint)
      y = maxOf(y, margin + 54f)
    } else {
      canvas.drawText(shopName.take(26), margin, y, titlePaint)
      y += 11f
      businessProfile?.phone?.takeIf { it.isNotBlank() }?.let {
        canvas.drawText("Ph: $it", margin, y, bodyPaint)
        y += 9f
      }
      taxSettings?.gstin?.takeIf { it.isNotBlank() }?.let {
        canvas.drawText("GSTIN: $it", margin, y, bodyPaint)
        y += 9f
      }
    }

    canvas.drawLine(margin, y, pageW - margin, y, linePaint)
    y += if (isThermal) 10f else 16f

    // Invoice & Customer metadata
    canvas.drawText("Bill #: ${invoice.invoiceNumber}", margin, y, boldPaint)
    val dateStr = DateTimeHelper.formatDateIst(invoice.invoiceDateMillis)
    if (!isThermal) {
      val dw = bodyPaint.measureText("Date: $dateStr")
      canvas.drawText("Date: $dateStr", pageW - margin - dw, y, bodyPaint)
    } else {
      y += 9f
      canvas.drawText("Date: $dateStr", margin, y, bodyPaint)
    }
    y += if (isThermal) 9f else 13f
    canvas.drawText(
      "Customer: ${invoice.customerNameSnapshot ?: "Walk-in Customer"}",
      margin,
      y,
      bodyPaint,
    )
    invoice.dueDateMillis?.let { due ->
      if (!isThermal) {
        val dueTxt = "Due: ${DateTimeHelper.formatDateIst(due)}"
        canvas.drawText(dueTxt, pageW - margin - bodyPaint.measureText(dueTxt), y, bodyPaint)
      }
    }
    y += if (isThermal) 10f else 14f
    invoice.customerGstinSnapshot?.takeIf { it.isNotBlank() }?.let {
      canvas.drawText("Customer GSTIN: $it", margin, y, bodyPaint)
      y += if (isThermal) 9f else 12f
    }

    canvas.drawLine(margin, y, pageW - margin, y, linePaint)
    y += if (isThermal) 10f else 14f

    // Table Header
    if (!isThermal) {
      canvas.drawRect(margin, y - 10f, pageW - margin, y + 6f, headerBgPaint)
      canvas.drawText("#  Item / HSN", margin + 4f, y, boldPaint)
      canvas.drawText("Qty", margin + 235f, y, boldPaint)
      canvas.drawText("Rate", margin + 295f, y, boldPaint)
      canvas.drawText("GST", margin + 370f, y, boldPaint)
      canvas.drawText("Amount", pageW - margin - 62f, y, boldPaint)
      y += 14f
    } else {
      canvas.drawText("Item | Qty x Rate | Total", margin, y, boldPaint)
      y += 10f
    }

    invoice.items.forEachIndexed { idx, item ->
      startNewPageIfNeeded(if (isThermal) 22f else 28f)
      if (!isThermal) {
        val label = "${idx + 1}. ${item.productNameSnapshot.take(30)}"
        canvas.drawText(label, margin + 4f, y, boldPaint)
        val qtyLabel = "${MoneyFormatter.formatMilliQty(item.quantityMilli)} ${item.unitSnapshot.orEmpty()}"
        canvas.drawText(qtyLabel, margin + 235f, y, bodyPaint)
        canvas.drawText(MoneyFormatter.formatPaise(item.unitPricePaise), margin + 295f, y, bodyPaint)
        val gstTax = item.cgstAmountPaise + item.sgstAmountPaise + item.igstAmountPaise + item.cessAmountPaise
        canvas.drawText(
          "${MoneyFormatter.formatBpsPercent(item.gstRateBps)} (${MoneyFormatter.formatPaise(gstTax)})",
          margin + 370f,
          y,
          bodyPaint,
        )
        val amtStr = MoneyFormatter.formatPaise(item.totalAmountPaise)
        canvas.drawText(amtStr, pageW - margin - boldPaint.measureText(amtStr) - 4f, y, boldPaint)
        if (!item.hsnSnapshot.isNullOrBlank()) {
          y += 10f
          canvas.drawText("   HSN: ${item.hsnSnapshot}", margin + 4f, y, bodyPaint)
        }
        y += 13f
      } else {
        canvas.drawText(item.productNameSnapshot.take(26), margin, y, boldPaint)
        y += 8.5f
        val lineDetail =
          "${MoneyFormatter.formatMilliQty(item.quantityMilli)} x ${MoneyFormatter.formatPaise(item.unitPricePaise, false)} = ${MoneyFormatter.formatPaise(item.totalAmountPaise)}"
        canvas.drawText(lineDetail, margin, y, bodyPaint)
        y += 10f
      }
    }

    startNewPageIfNeeded(135f)
    canvas.drawLine(margin, y, pageW - margin, y, linePaint)
    y += if (isThermal) 10f else 14f

    fun drawSummaryRow(label: String, value: String, isTotal: Boolean = false) {
      val paint = if (isTotal) boldPaint else bodyPaint
      canvas.drawText(label, if (isThermal) margin else pageW - margin - 210f, y, paint)
      val vw = paint.measureText(value)
      canvas.drawText(value, pageW - margin - vw, y, paint)
      y += if (isThermal) 10f else 13f
    }

    drawSummaryRow("Subtotal:", MoneyFormatter.formatPaise(invoice.subtotalPaise))
    val totalDisc = invoice.itemDiscountPaise + invoice.invoiceDiscountPaise
    if (totalDisc > 0L) drawSummaryRow("Discount:", "-${MoneyFormatter.formatPaise(totalDisc)}")
    if (invoice.cgstAmountPaise > 0L) drawSummaryRow("CGST:", MoneyFormatter.formatPaise(invoice.cgstAmountPaise))
    if (invoice.sgstAmountPaise > 0L) drawSummaryRow("SGST:", MoneyFormatter.formatPaise(invoice.sgstAmountPaise))
    if (invoice.igstAmountPaise > 0L) drawSummaryRow("IGST:", MoneyFormatter.formatPaise(invoice.igstAmountPaise))
    if (invoice.cessAmountPaise > 0L) drawSummaryRow("Cess:", MoneyFormatter.formatPaise(invoice.cessAmountPaise))
    if (invoice.roundOffPaise != 0L) drawSummaryRow("Round Off:", MoneyFormatter.formatPaise(invoice.roundOffPaise))
    drawSummaryRow("GRAND TOTAL:", MoneyFormatter.formatPaise(invoice.grandTotalPaise), isTotal = true)
    drawSummaryRow("Paid (${invoice.paymentMethod.displayName}):", MoneyFormatter.formatPaise(invoice.paidAmountPaise))
    if (invoice.dueAmountPaise > 0L) {
      drawSummaryRow("Balance Due:", MoneyFormatter.formatPaise(invoice.dueAmountPaise), isTotal = true)
    }

    if (!isThermal) {
      y += 6f
      canvas.drawText(
        "Amount in words: ${MoneyFormatter.amountInWordsIndian(invoice.grandTotalPaise)}",
        margin,
        y,
        boldPaint,
      )
      y += 16f

      if (includeQrCode) {
        startNewPageIfNeeded(96f)
        val qrPayload =
          "INV:${invoice.invoiceNumber}|AMT:${MoneyFormatter.formatPaise(invoice.grandTotalPaise, false)}|SHOP:$shopName"
        val qrBmp = BarcodeService.generateBarcodeBitmap(qrPayload, BarcodeFormatType.QR_CODE, 96, 96)
        canvas.drawBitmap(qrBmp, margin, y, null)
        canvas.drawText("Scan QR for bill reference", margin, y + 106f, bodyPaint)
      }

      val rightSignX = pageW - margin - 140f
      canvas.drawText("For $shopName", rightSignX, y + 16f, boldPaint)
      canvas.drawLine(rightSignX, y + 66f, pageW - margin, y + 66f, linePaint)
      canvas.drawText("Authorized Signatory", rightSignX + 12f, y + 78f, bodyPaint)
      y += 96f
    }

    val terms = invoice.terms?.takeIf { it.isNotBlank() } ?: invoiceSettings?.defaultTerms
    if (!terms.isNullOrBlank()) {
      startNewPageIfNeeded(30f)
      canvas.drawText("Terms: ${terms.take(if (isThermal) 34 else 90)}", margin, y, bodyPaint)
      y += 12f
    }
    val footer = customFooter.ifBlank { invoiceSettings?.defaultNotes ?: "" }
    if (footer.isNotBlank()) {
      canvas.drawText(footer.take(if (isThermal) 34 else 90), margin, y, boldPaint)
    }

      doc.finishPage(page)
      FileOutputStream(outFile).use { doc.writeTo(it) }
      outFile
    } catch (_: IllegalStateException) {
      val fallbackLines = buildList {
        add(businessProfile?.businessName?.ifBlank { AppConstants.APP_NAME } ?: AppConstants.APP_NAME)
        add("INVOICE: ${invoice.invoiceNumber}  |  Date: ${DateTimeHelper.formatDateIst(invoice.invoiceDateMillis)}")
        add("Customer: ${invoice.customerNameSnapshot ?: "Walk-in Customer"}")
        add("----------------------------------------------------------------")
        invoice.items.forEachIndexed { i, it ->
          add("${i + 1}. ${it.productNameSnapshot}  Qty:${MoneyFormatter.formatMilliQty(it.quantityMilli)}  Total:${MoneyFormatter.formatPaise(it.totalAmountPaise, false)}")
        }
        add("----------------------------------------------------------------")
        add("GRAND TOTAL: ${MoneyFormatter.formatPaise(invoice.grandTotalPaise, false)}  Paid: ${MoneyFormatter.formatPaise(invoice.paidAmountPaise, false)}  Due: ${MoneyFormatter.formatPaise(invoice.dueAmountPaise, false)}")
      }
      writeMinimalPdf14(outFile, pageW, pageH, fallbackLines)
    } finally {
      runCatching { doc.close() }
    }
  }

  fun generatePurchasePdf(
    purchase: PurchaseInvoice,
    businessProfile: BusinessProfile?,
  ): File {
    val dir = localPreferences.getPdfDirectory().apply { mkdirs() }
    val safeNum = purchase.purchaseNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
    val outFile = File(dir, "PUR_${safeNum}_${System.currentTimeMillis()}.pdf")
    val doc = PdfDocument()
    return try {
      var pageNum = 1
      var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
      var canvas = page.canvas
      val margin = 32f
      var y = 44f
      val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0xFF, 0x6B, 0x00)
        textSize = 17f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 10.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY
        textSize = 9.5f
      }
      val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.8f }

      canvas.drawText(businessProfile?.businessName ?: AppConstants.APP_NAME, margin, y, titlePaint)
      y += 16f
      canvas.drawText("PURCHASE VOUCHER: ${purchase.purchaseNumber}", margin, y, boldPaint)
      y += 14f
      canvas.drawText(
        "Supplier: ${purchase.supplierNameSnapshot ?: "General"} | Date: ${DateTimeHelper.formatDateIst(purchase.purchaseDateMillis)}",
        margin,
        y,
        bodyPaint,
      )
      y += 14f
      canvas.drawLine(margin, y, 563f, y, linePaint)
      y += 16f

      purchase.items.forEachIndexed { i, item ->
        if (y > 770f) {
          doc.finishPage(page)
          pageNum++
          page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNum).create())
          canvas = page.canvas
          y = 44f
        }
        canvas.drawText(
          "${i + 1}. ${item.productNameSnapshot.take(30)} | Qty: ${MoneyFormatter.formatMilliQty(item.quantityMilli)} | Rate: ${MoneyFormatter.formatPaise(item.purchaseRatePaise)} | Tax: ${MoneyFormatter.formatPaise(item.gstAmountPaise)}",
          margin,
          y,
          bodyPaint,
        )
        val tot = MoneyFormatter.formatPaise(item.totalAmountPaise)
        canvas.drawText(tot, 563f - boldPaint.measureText(tot), y, boldPaint)
        y += 15f
      }
      y += 10f
      canvas.drawLine(margin, y, 563f, y, linePaint)
      y += 16f
      canvas.drawText("Total Amount: ${MoneyFormatter.formatPaise(purchase.totalAmountPaise)}", margin, y, boldPaint)
      y += 14f
      canvas.drawText("Paid: ${MoneyFormatter.formatPaise(purchase.paidAmountPaise)} | Outstanding: ${MoneyFormatter.formatPaise(purchase.outstandingAmountPaise)}", margin, y, bodyPaint)
      doc.finishPage(page)
      FileOutputStream(outFile).use { doc.writeTo(it) }
      outFile
    } catch (_: IllegalStateException) {
      val lines = buildList {
        add(businessProfile?.businessName ?: AppConstants.APP_NAME)
        add("PURCHASE VOUCHER: ${purchase.purchaseNumber}")
        add("Supplier: ${purchase.supplierNameSnapshot ?: "General"}")
        purchase.items.forEachIndexed { i, it ->
          add("${i + 1}. ${it.productNameSnapshot}  Qty:${MoneyFormatter.formatMilliQty(it.quantityMilli)}  Total:${MoneyFormatter.formatPaise(it.totalAmountPaise, false)}")
        }
        add("Total: ${MoneyFormatter.formatPaise(purchase.totalAmountPaise, false)}  Due: ${MoneyFormatter.formatPaise(purchase.outstandingAmountPaise, false)}")
      }
      writeMinimalPdf14(outFile, 595, 842, lines)
    } finally {
      runCatching { doc.close() }
    }
  }

  fun generatePaymentReceiptPdf(
    payment: Payment,
    partyName: String,
    currentBalancePaise: Long,
    businessProfile: BusinessProfile?,
  ): File {
    val dir = localPreferences.getPdfDirectory().apply { mkdirs() }
    val outFile = File(dir, "RCP_${payment.paymentNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")}.pdf")
    val doc = PdfDocument()
    return try {
      val page = doc.startPage(PdfDocument.PageInfo.Builder(595, 420, 1).create())
      val canvas = page.canvas
      val margin = 32f
      val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0xFF, 0x6B, 0x00)
        textSize = 18f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 11f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 10f }

      var y = 46f
      canvas.drawText(businessProfile?.businessName ?: AppConstants.APP_NAME, margin, y, titlePaint)
      y += 18f
      canvas.drawText("PAYMENT RECEIPT — ${payment.paymentNumber}", margin, y, boldPaint)
      y += 16f
      canvas.drawText("Party: $partyName", margin, y, bodyPaint)
      y += 14f
      canvas.drawText("Date: ${DateTimeHelper.formatDateTimeIst(payment.paymentDateMillis)}", margin, y, bodyPaint)
      y += 14f
      canvas.drawText("Mode: ${payment.paymentMethod.displayName} ${payment.transactionReference?.let { "(Ref: $it)" }.orEmpty()}", margin, y, bodyPaint)
      y += 18f
      canvas.drawText("Amount Received/Paid: ${MoneyFormatter.formatPaise(payment.amountPaise)}", margin, y, titlePaint)
      y += 16f
      canvas.drawText("In Words: ${MoneyFormatter.amountInWordsIndian(payment.amountPaise)}", margin, y, bodyPaint)
      y += 16f
      canvas.drawText("Closing Ledger Balance: ${MoneyFormatter.formatPaise(currentBalancePaise)}", margin, y, boldPaint)
      doc.finishPage(page)
      FileOutputStream(outFile).use { doc.writeTo(it) }
      outFile
    } catch (_: IllegalStateException) {
      writeMinimalPdf14(
        outFile,
        595,
        420,
        listOf(
          businessProfile?.businessName ?: AppConstants.APP_NAME,
          "PAYMENT RECEIPT - ${payment.paymentNumber}",
          "Party: $partyName",
          "Date: ${DateTimeHelper.formatDateTimeIst(payment.paymentDateMillis)}",
          "Mode: ${payment.paymentMethod.displayName}",
          "Amount: ${MoneyFormatter.formatPaise(payment.amountPaise, false)}",
          "Closing Balance: ${MoneyFormatter.formatPaise(currentBalancePaise, false)}",
        ),
      )
    } finally {
      runCatching { doc.close() }
    }
  }

  fun generateBarcodeLabelsPdf(labels: List<BarcodeLabelSpec>): File {
    val dir = localPreferences.getPdfDirectory().apply { mkdirs() }
    val outFile = File(dir, "LABELS_${System.currentTimeMillis()}.pdf")
    val expanded = labels.flatMap { spec -> List(spec.copies.coerceIn(1, 50)) { spec } }
    val doc = PdfDocument()
    val pageW = 595
    val pageH = 842
    return try {
      val cols = 3
      val rowsPerPage = 7
      val cellW = (pageW - 48f) / cols
      val cellH = (pageH - 48f) / rowsPerPage

      val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 9f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 8f }
      val borderPaint = Paint().apply {
        color = Color.LTGRAY
        style = Paint.Style.STROKE
        strokeWidth = 0.7f
      }

      var pageIdx = 1
      var i = 0
      while (i < expanded.size) {
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageIdx++).create())
        val canvas = page.canvas
        for (slot in 0 until (cols * rowsPerPage)) {
          if (i >= expanded.size) break
          val spec = expanded[i++]
          val col = slot % cols
          val row = slot / cols
          val left = 24f + col * cellW
          val top = 24f + row * cellH
          canvas.drawRect(left + 3f, top + 3f, left + cellW - 3f, top + cellH - 3f, borderPaint)
          canvas.drawText(spec.productName.take(22), left + 8f, top + 16f, boldPaint)
          val priceText = "MRP: ${MoneyFormatter.formatPaise(spec.pricePaise)}"
          canvas.drawText(priceText, left + 8f, top + 28f, subPaint)
          val bmp =
            BarcodeService.generateBarcodeBitmap(
              code = spec.barcodeValue,
              format = spec.format,
              widthPx = if (spec.format == BarcodeFormatType.QR_CODE) 140 else 300,
              heightPx = if (spec.format == BarcodeFormatType.QR_CODE) 140 else 90,
            )
          val imgTop = top + 33f
          val imgBottom = top + cellH - 18f
          val imgRect =
            if (spec.format == BarcodeFormatType.QR_CODE) {
              val side = minOf(cellW - 24f, imgBottom - imgTop)
              Rect((left + 12f).toInt(), imgTop.toInt(), (left + 12f + side).toInt(), (imgTop + side).toInt())
            } else {
              Rect((left + 8f).toInt(), imgTop.toInt(), (left + cellW - 8f).toInt(), imgBottom.toInt())
            }
          canvas.drawBitmap(bmp, null, imgRect, null)
          canvas.drawText(spec.barcodeValue.take(24), left + 8f, top + cellH - 7f, subPaint)
        }
        doc.finishPage(page)
      }
      FileOutputStream(outFile).use { doc.writeTo(it) }
      outFile
    } catch (_: IllegalStateException) {
      val lines = expanded.mapIndexed { idx, spec ->
        "${idx + 1}. ${spec.productName} | MRP ${MoneyFormatter.formatPaise(spec.pricePaise, false)} | ${spec.barcodeValue}"
      }
      writeMinimalPdf14(outFile, pageW, pageH, lines)
    } finally {
      runCatching { doc.close() }
    }
  }

  fun generateReportPdf(report: GeneratedReport, businessProfile: BusinessProfile?): File {
    val dir = localPreferences.getPdfDirectory().apply { mkdirs() }
    val outFile = File(dir, "RPT_${report.kind.name}_${System.currentTimeMillis()}.pdf")
    val doc = PdfDocument()
    val pageW = 842 // A4 Landscape for wide tabular reports
    val pageH = 595
    return try {
      val margin = 28f
      val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(0xFF, 0x6B, 0x00)
        textSize = 16f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = 9.5f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      }
      val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.DKGRAY; textSize = 8.5f }
      val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 0.7f }

      var pageNum = 1
      var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
      var canvas = page.canvas
      var y = 40f

      canvas.drawText("${businessProfile?.businessName ?: AppConstants.APP_NAME} — ${report.kind.title}", margin, y, titlePaint)
      y += 15f
      canvas.drawText(
        "Period: ${DateTimeHelper.formatDateIst(report.startMillis)} to ${DateTimeHelper.formatDateIst(report.endMillis)}",
        margin,
        y,
        bodyPaint,
      )
      y += 14f
      val summaryLine = report.summaryCards.joinToString("  |  ") { "${it.first}: ${it.second}" }
      canvas.drawText(summaryLine.take(125), margin, y, boldPaint)
      y += 16f

      val colCount = report.columns.size.coerceAtLeast(1)
      val colW = (pageW - margin * 2f) / colCount

      fun drawRowHeader() {
        report.columns.forEachIndexed { idx, col ->
          canvas.drawText(col.take(16), margin + idx * colW, y, boldPaint)
        }
        y += 8f
        canvas.drawLine(margin, y, pageW - margin, y, linePaint)
        y += 12f
      }

      drawRowHeader()
      report.rows.forEach { row ->
        if (y > pageH - margin) {
          doc.finishPage(page)
          pageNum++
          page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
          canvas = page.canvas
          y = 38f
          drawRowHeader()
        }
        row.forEachIndexed { idx, cell ->
          if (idx < colCount) {
            canvas.drawText(cell.take(18), margin + idx * colW, y, bodyPaint)
          }
        }
        y += 13f
      }

      doc.finishPage(page)
      FileOutputStream(outFile).use { doc.writeTo(it) }
      outFile
    } catch (_: IllegalStateException) {
      val lines = buildList {
        add("${businessProfile?.businessName ?: AppConstants.APP_NAME} - ${report.kind.title}")
        add(report.summaryCards.joinToString(" | ") { "${it.first}: ${it.second}" })
        add(report.columns.joinToString(" | "))
        report.rows.forEach { add(it.joinToString(" | ")) }
      }
      writeMinimalPdf14(outFile, pageW, pageH, lines)
    } finally {
      runCatching { doc.close() }
    }
  }

  fun printPdfWithSystemPrintManager(pdfFile: File, jobName: String) {
    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
    val adapter =
      object : PrintDocumentAdapter() {
        override fun onLayout(
          oldAttributes: PrintAttributes?,
          newAttributes: PrintAttributes?,
          cancellationSignal: CancellationSignal?,
          callback: LayoutResultCallback?,
          extras: Bundle?,
        ) {
          if (cancellationSignal?.isCanceled == true) {
            callback?.onLayoutCancelled()
            return
          }
          val info =
            PrintDocumentInfo.Builder(pdfFile.name)
              .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
              .build()
          callback?.onLayoutFinished(info, true)
        }

        override fun onWrite(
          pages: Array<out PageRange>?,
          destination: ParcelFileDescriptor?,
          cancellationSignal: CancellationSignal?,
          callback: WriteResultCallback?,
        ) {
          try {
            FileInputStream(pdfFile).use { input ->
              FileOutputStream(destination?.fileDescriptor).use { output ->
                input.copyTo(output)
              }
            }
            callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
          } catch (t: Throwable) {
            callback?.onWriteFailed(t.message)
          }
        }
      }
    printManager.print(jobName, adapter, PrintAttributes.Builder().build())
  }

  fun getShareableUri(file: File): Uri {
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
  }

  fun createShareFileIntent(file: File, mimeType: String, chooserTitle: String): Intent {
    val uri = getShareableUri(file)
    val shareIntent =
      Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      }
    return Intent.createChooser(shareIntent, chooserTitle).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun buildWhatsAppMessageIntent(
    phoneNumber: String?,
    message: String,
    preferWhatsAppBusiness: Boolean = false,
  ): Intent {
    val cleanPhone =
      phoneNumber
        ?.filter { it.isDigit() }
        ?.let { digits ->
          when {
            digits.length == 10 -> "91$digits"
            else -> digits
          }
        }
    val uri =
      if (!cleanPhone.isNullOrBlank()) {
        Uri.parse("https://wa.me/$cleanPhone?text=${Uri.encode(message)}")
      } else {
        Uri.parse("https://wa.me/?text=${Uri.encode(message)}")
      }
    val targetPkg = if (preferWhatsAppBusiness) "com.whatsapp.w4b" else "com.whatsapp"
    val direct =
      Intent(Intent.ACTION_VIEW, uri).apply {
        setPackage(targetPkg)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    return if (direct.resolveActivity(context.packageManager) != null) {
      direct
    } else {
      val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      if (fallback.resolveActivity(context.packageManager) != null) {
        fallback
      } else {
        Intent.createChooser(
          Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, message)
          },
          "Share Payment Reminder",
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
      }
    }
  }

  fun buildSmsIntent(phoneNumber: String?, message: String): Intent {
    val cleanPhone = phoneNumber?.filter { it.isDigit() || it == '+' }.orEmpty()
    return Intent(Intent.ACTION_SENDTO).apply {
      data = Uri.parse("smsto:$cleanPhone")
      putExtra("sms_body", message)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }

  fun formatEscPosReceipt(
    invoice: SalesInvoice,
    businessProfile: BusinessProfile?,
    paperFormat: PrintPaperFormat = PrintPaperFormat.THERMAL_58MM,
  ): ByteArray {
    val width = if (paperFormat == PrintPaperFormat.THERMAL_80MM) 48 else 32
    val divider = "-".repeat(width)
    val sb = StringBuilder()
    val out = mutableListOf<Byte>()
    fun writeBytes(vararg bytes: Int) {
      bytes.forEach { out.add(it.toByte()) }
    }
    fun writeLine(text: String = "") {
      out.addAll((text + "\n").toByteArray(Charset.forName("UTF-8")).toList())
    }
    fun padRow(left: String, right: String): String {
      val space = (width - left.length - right.length).coerceAtLeast(1)
      return left.take((width - right.length - 1).coerceAtLeast(1)) + " ".repeat(space) + right
    }

    writeBytes(0x1B, 0x40) // Initialize
    writeBytes(0x1B, 0x61, 0x01) // Center
    writeBytes(0x1B, 0x45, 0x01) // Bold On
    writeLine((businessProfile?.businessName ?: AppConstants.APP_NAME).take(width))
    writeBytes(0x1B, 0x45, 0x00) // Bold Off
    businessProfile?.phone?.takeIf { it.isNotBlank() }?.let { writeLine("Ph: $it".take(width)) }
    businessProfile?.gstin?.takeIf { it.isNotBlank() }?.let { writeLine("GSTIN: $it".take(width)) }
    writeBytes(0x1B, 0x61, 0x00) // Left
    writeLine(divider)
    writeLine("Bill: ${invoice.invoiceNumber}".take(width))
    writeLine("Date: ${DateTimeHelper.formatDateIst(invoice.invoiceDateMillis)}".take(width))
    writeLine("Cust: ${invoice.customerNameSnapshot ?: "Walk-in"}".take(width))
    writeLine(divider)
    invoice.items.forEach { item ->
      writeLine(item.productNameSnapshot.take(width))
      val qtyRate =
        "${MoneyFormatter.formatMilliQty(item.quantityMilli)} x ${MoneyFormatter.formatPaise(item.unitPricePaise, false)}"
      val amt = MoneyFormatter.formatPaise(item.totalAmountPaise, false)
      writeLine(padRow(qtyRate, amt))
    }
    writeLine(divider)
    writeLine(padRow("Subtotal", MoneyFormatter.formatPaise(invoice.subtotalPaise, false)))
    val totalGst = invoice.cgstAmountPaise + invoice.sgstAmountPaise + invoice.igstAmountPaise
    if (totalGst > 0L) {
      writeLine(padRow("GST", MoneyFormatter.formatPaise(totalGst, false)))
    }
    writeBytes(0x1B, 0x45, 0x01)
    writeLine(padRow("TOTAL INR", MoneyFormatter.formatPaise(invoice.grandTotalPaise, false)))
    writeBytes(0x1B, 0x45, 0x00)
    writeLine(padRow("Paid", MoneyFormatter.formatPaise(invoice.paidAmountPaise, false)))
    if (invoice.dueAmountPaise > 0L) {
      writeLine(padRow("Due", MoneyFormatter.formatPaise(invoice.dueAmountPaise, false)))
    }
    writeLine(divider)
    writeBytes(0x1B, 0x61, 0x01)
    writeLine("Thank you! Visit Again")
    writeLine("\n\n")
    writeBytes(0x1D, 0x56, 0x42, 0x00) // Cut
    return out.toByteArray()
  }

  fun hasBluetoothPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  @SuppressLint("MissingPermission")
  fun getPairedBluetoothPrinters(): AppResult<List<PairedBluetoothPrinter>> {
    if (!hasBluetoothPermission()) {
      return AppResult.Failure(
        AppError.ValidationError("Bluetooth permission is required to view paired printers")
      )
    }
    val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter =
      manager?.adapter
        ?: return AppResult.Failure(AppError.ValidationError("Bluetooth adapter unavailable on this device"))
    if (!adapter.isEnabled) {
      return AppResult.Failure(AppError.ValidationError("Please turn on Bluetooth to list paired printers"))
    }
    val printers =
      adapter.bondedDevices.orEmpty().map {
        PairedBluetoothPrinter(name = it.name ?: "Printer", address = it.address)
      }
    return AppResult.Success(printers)
  }

  @SuppressLint("MissingPermission")
  fun sendEscPosToBluetoothPrinter(deviceAddress: String, bytes: ByteArray): AppResult<Unit> {
    if (!hasBluetoothPermission()) {
      return AppResult.Failure(AppError.ValidationError("Bluetooth Connect permission is required"))
    }
    val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    val adapter = manager?.adapter
      ?: return AppResult.Failure(AppError.ValidationError("Bluetooth not supported"))
    return try {
      val device = adapter.getRemoteDevice(deviceAddress)
      val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
      socket.use { s ->
        s.connect()
        s.outputStream.write(bytes)
        s.outputStream.flush()
      }
      AppResult.Success(Unit)
    } catch (t: Throwable) {
      AppResult.Failure(
        AppError.StorageError("Thermal printer connection failed: ${t.message ?: "Check printer power"}", t)
      )
    }
  }

  private fun loadLogoBitmap(uriString: String?): Bitmap? {
    if (uriString.isNullOrBlank()) return null
    return try {
      val uri = Uri.parse(uriString)
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream)
      }
    } catch (_: Throwable) {
      null
    }
  }

  private fun writeMinimalPdf14(
    outFile: File,
    pageW: Int,
    pageH: Int,
    lines: List<String>,
  ): File {
    val streamBuilder = StringBuilder("BT\n/F1 10 Tf\n")
    var cursorY = pageH - 40
    lines.take(45).forEach { rawLine ->
      val escaped =
        rawLine
          .replace("\\", "\\\\")
          .replace("(", "\\(")
          .replace(")", "\\)")
          .filter { it.code in 32..126 }
      streamBuilder.append("1 0 0 1 32 $cursorY Tm ($escaped) Tj\n")
      cursorY -= 14
    }
    streamBuilder.append("ET\n")
    val streamBytes = streamBuilder.toString().toByteArray(Charsets.US_ASCII)

    val objects =
      listOf(
        "1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj\n",
        "2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj\n",
        "3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 $pageW $pageH] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >> endobj\n",
        "4 0 obj << /Length ${streamBytes.size} >>\nstream\n${String(streamBytes, Charsets.US_ASCII)}endstream\nendobj\n",
        "5 0 obj << /Type /Font /Subtype /Type1 /BaseFont /Helvetica >> endobj\n",
      )

    val sb = StringBuilder("%PDF-1.4\n")
    val offsets = mutableListOf<Int>()
    objects.forEach { obj ->
      offsets.add(sb.length)
      sb.append(obj)
    }
    val xrefOffset = sb.length
    sb.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
    offsets.forEach { off ->
      sb.append(String.format(java.util.Locale.US, "%010d 00000 n \n", off))
    }
    sb.append("trailer << /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n")
    outFile.writeText(sb.toString(), Charsets.US_ASCII)
    return outFile
  }

  private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
}
