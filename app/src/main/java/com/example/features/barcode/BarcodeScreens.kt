package com.example.features.barcode

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FlashlightOff
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.app.AppContainer
import com.example.core.barcode.BarcodeService
import com.example.core.errors.AppResult
import com.example.core.printing.BarcodeLabelSpec
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.BarcodeFormatType
import com.example.domain.models.Product
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import java.io.File
import java.util.concurrent.Executors

@Composable
fun BarcodeScannerScreen(
  onNavigateBack: () -> Unit,
  onBarcodeDetected: (String) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val semantic = LocalDkdSemanticColors.current

  var hasPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      hasPermission = granted
    }

  var torchOn by remember { mutableStateOf(false) }
  var cameraRef by remember { mutableStateOf<Camera?>(null) }
  var manualCode by remember { mutableStateOf("") }
  var lastScanTime by remember { mutableLongStateOf(0L) }
  var scanFinished by remember { mutableStateOf(false) }

  LaunchedEffect(Unit) {
    if (!hasPermission) {
      permissionLauncher.launch(Manifest.permission.CAMERA)
    }
  }

  Column(modifier = Modifier.fillMaxSize().testTag("barcode_scanner_screen")) {
    DkdTopBar(
      title = "Barcode & QR Scanner",
      subtitle = "Point camera at EAN-13, UPC-A, Code 128 or QR",
      onNavigateBack = onNavigateBack,
      actions = {
        if (hasPermission) {
          IconButton(
            onClick = {
              torchOn = !torchOn
              cameraRef?.cameraControl?.enableTorch(torchOn)
            },
            modifier = Modifier.minimumInteractiveComponentSize().testTag("scanner_torch_btn"),
          ) {
            Icon(
              imageVector = if (torchOn) Icons.Outlined.FlashlightOn else Icons.Outlined.FlashlightOff,
              contentDescription = "Toggle flashlight",
            )
          }
        }
      },
    )

    Column(
      modifier = Modifier.fillMaxSize().padding(AppDimensions.SpaceMd),
      verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
    ) {
      if (hasPermission) {
        val executor = remember { Executors.newSingleThreadExecutor() }
        DisposableEffect(Unit) { onDispose { executor.shutdown() } }

        Surface(
          modifier = Modifier.fillMaxWidth().weight(1f),
          shape = RoundedCornerShape(16.dp),
          color = Color.Black,
        ) {
          AndroidView(
            factory = { ctx ->
              val previewView = PreviewView(ctx)
              val providerFuture = ProcessCameraProvider.getInstance(ctx)
              providerFuture.addListener(
                {
                  runCatching {
                    val provider = providerFuture.get()
                    val preview =
                      Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                      }
                    val analysis =
                      ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { ia ->
                          ia.setAnalyzer(executor) { imageProxy ->
                            val now = System.currentTimeMillis()
                            if (!scanFinished && now - lastScanTime > 1500L) {
                              val decoded = BarcodeService.decodeCameraImageProxy(imageProxy)
                              if (!decoded.isNullOrBlank()) {
                                lastScanTime = now
                                scanFinished = true
                                previewView.post { onBarcodeDetected(decoded) }
                              }
                            }
                            imageProxy.close()
                          }
                        }
                    provider.unbindAll()
                    cameraRef =
                      provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                      )
                  }
                },
                ContextCompat.getMainExecutor(ctx),
              )
              previewView
            },
            modifier = Modifier.fillMaxSize(),
          )
        }
      } else {
        DkdSectionCard {
          Text("Camera Permission Needed", style = MaterialTheme.typography.titleMedium)
          Text(
            "Allow camera access to scan product barcodes, or enter a barcode manually below.",
            style = MaterialTheme.typography.bodySmall,
            color = semantic.secondaryText,
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DkdPrimaryButton(
            text = "Grant Camera Permission",
            onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            testTag = "grant_camera_permission_btn",
          )
        }
      }

      DkdSectionCard {
        Text("Manual Barcode Entry", style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DkdTextField(
            value = manualCode,
            onValueChange = { manualCode = it },
            label = "Enter Barcode / SKU",
            modifier = Modifier.weight(1f),
            testTag = "manual_barcode_input",
          )
          DkdPrimaryButton(
            text = "Use",
            enabled = manualCode.isNotBlank(),
            onClick = { onBarcodeDetected(manualCode.trim()) },
            modifier = Modifier.widthIn(min = 84.dp, max = 100.dp),
            testTag = "manual_barcode_submit_btn",
          )
        }
      }
    }
  }
}

@Composable
fun BarcodeStudioScreen(
  container: AppContainer,
  initialProductId: Long? = null,
  onNavigateBack: () -> Unit,
) {
  val context = LocalContext.current
  val semantic = LocalDkdSemanticColors.current

  var products by remember { mutableStateOf<List<Product>>(emptyList()) }
  var selectedProduct by remember { mutableStateOf<Product?>(null) }
  var labelTitle by remember { mutableStateOf("Sample Item") }
  var labelSku by remember { mutableStateOf("") }
  var priceStr by remember { mutableStateOf("100.00") }
  var codeValue by remember { mutableStateOf(BarcodeService.generateEan13(890123456L)) }
  var format by remember { mutableStateOf(BarcodeFormatType.EAN_13) }
  var copies by remember { mutableIntStateOf(6) }
  var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
  var validationError by remember { mutableStateOf<String?>(null) }
  var generatedPdf by remember { mutableStateOf<File?>(null) }
  val printQueue = remember { mutableStateListOf<BarcodeLabelSpec>() }

  LaunchedEffect(initialProductId) {
    val res = container.productRepository.getAllProducts(false)
    if (res is AppResult.Success) {
      products = res.data
      val match = initialProductId?.let { id -> res.data.firstOrNull { it.id == id } } ?: res.data.firstOrNull()
      if (match != null) {
        selectedProduct = match
        labelTitle = match.productName
        labelSku = match.sku.orEmpty()
        priceStr = MoneyFormatter.formatPaise(match.mrpPaise.takeIf { it > 0 } ?: match.sellingPricePaise, false).replace(",", "")
        val existingCode = match.barcode
        if (!existingCode.isNullOrBlank()) {
          codeValue = existingCode
          format = BarcodeService.detectBarcodeType(existingCode)
        }
      }
    }
  }

  LaunchedEffect(codeValue, format) {
    val valid = BarcodeService.validateBarcode(codeValue, format)
    if (valid is AppResult.Success) {
      validationError = null
      previewBitmap =
        runCatching {
          BarcodeService.generateBarcodeBitmap(
            code = codeValue.trim(),
            format = format,
            widthPx = if (format == BarcodeFormatType.QR_CODE) 360 else 640,
            heightPx = if (format == BarcodeFormatType.QR_CODE) 360 else 220,
          )
        }.getOrNull()
    } else if (valid is AppResult.Failure) {
      validationError = valid.error.userMessage
      previewBitmap = null
    }
  }

  Column(modifier = Modifier.fillMaxSize().testTag("barcode_studio_screen")) {
    DkdTopBar(
      title = "Barcode & Label Studio",
      subtitle = "Generate EAN-13, EAN-8, UPC-A, Code 128 & QR stickers",
      onNavigateBack = onNavigateBack,
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        if (products.isNotEmpty()) {
          DkdSectionCard {
            Text("Pick Product (Optional)", style = MaterialTheme.typography.titleSmall)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              products.take(20).forEach { prod ->
                FilterChip(
                  selected = selectedProduct?.id == prod.id,
                  onClick = {
                    selectedProduct = prod
                    labelTitle = prod.productName
                    labelSku = prod.sku.orEmpty()
                    priceStr = MoneyFormatter.formatPaise(prod.mrpPaise.takeIf { it > 0 } ?: prod.sellingPricePaise, false).replace(",", "")
                    val c = prod.barcode ?: BarcodeService.generateForFormat(format, prod.id)
                    codeValue = c
                    format = BarcodeService.detectBarcodeType(c)
                  },
                  label = { Text(prod.productName) },
                )
              }
            }
          }
        }

        DkdSectionCard {
          Text("Format & Code", style = MaterialTheme.typography.titleMedium)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            BarcodeFormatType.entries.forEach { fmt ->
              FilterChip(
                selected = format == fmt,
                onClick = { format = fmt },
                label = { Text(fmt.label) },
                modifier = Modifier.testTag("barcode_fmt_${fmt.name.lowercase()}"),
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            DkdTextField(
              value = codeValue,
              onValueChange = { codeValue = it },
              label = "Barcode Payload",
              errorText = validationError,
              modifier = Modifier.weight(1f),
              testTag = "barcode_studio_code_input",
            )
            IconButton(
              onClick = { codeValue = BarcodeService.generateForFormat(format) },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("barcode_studio_generate_btn"),
            ) {
              Icon(Icons.Outlined.AutoAwesome, contentDescription = "Auto generate valid code")
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DkdTextField(value = labelTitle, onValueChange = { labelTitle = it }, label = "Sticker Title")
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdTextField(
              value = priceStr,
              onValueChange = { priceStr = it },
              label = "MRP (₹)",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
            )
            DkdTextField(
              value = copies.toString(),
              onValueChange = { copies = it.toIntOrNull()?.coerceIn(1, 50) ?: 1 },
              label = "Copies",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Live Sticker Preview
        DkdSectionCard {
          Text("Sticker Preview", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Surface(
            color = Color.White,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
            ) {
              Text(labelTitle, color = Color.Black, fontWeight = FontWeight.Bold)
              Text("MRP: ₹$priceStr", color = Color.DarkGray, style = MaterialTheme.typography.bodySmall)
              Spacer(modifier = Modifier.height(6.dp))
              if (previewBitmap != null) {
                Image(
                  bitmap = previewBitmap!!.asImageBitmap(),
                  contentDescription = "Generated barcode preview",
                  modifier = Modifier.height(if (format == BarcodeFormatType.QR_CODE) 140.dp else 84.dp),
                )
              }
              Text(codeValue, color = Color.Black, style = MaterialTheme.typography.labelMedium)
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdOutlinedButton(
              text = "Add to Sheet (${printQueue.size})",
              enabled = validationError == null,
              onClick = {
                val pricePaise = MoneyFormatter.parseRupeesToPaise(priceStr) ?: 0L
                printQueue.add(
                  BarcodeLabelSpec(
                    productName = labelTitle.ifBlank { "Item" },
                    sku = labelSku.takeIf { it.isNotBlank() },
                    pricePaise = pricePaise,
                    barcodeValue = codeValue.trim(),
                    format = format,
                    copies = copies,
                  )
                )
              },
              testTag = "add_label_to_queue_btn",
              modifier = Modifier.weight(1f),
            )
            DkdPrimaryButton(
              text = "Generate PDF Sheet",
              enabled = validationError == null || printQueue.isNotEmpty(),
              onClick = {
                val pricePaise = MoneyFormatter.parseRupeesToPaise(priceStr) ?: 0L
                val specs =
                  if (printQueue.isNotEmpty()) printQueue.toList()
                  else listOf(BarcodeLabelSpec(labelTitle.ifBlank { "Item" }, labelSku, pricePaise, codeValue.trim(), format, copies))
                generatedPdf = container.pdfAndPrintService.generateBarcodeLabelsPdf(specs)
              },
              testTag = "generate_barcode_pdf_btn",
              modifier = Modifier.weight(1f),
            )
          }
        }

        generatedPdf?.let { pdf ->
          DkdSectionCard {
            DkdStatusBadge(text = "Label Sheet Ready: ${pdf.name}", containerColor = semantic.successContainer, contentColor = semantic.success)
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              DkdPrimaryButton(
                text = "Print Labels",
                onClick = { container.pdfAndPrintService.printPdfWithSystemPrintManager(pdf, "DKD Barcode Labels") },
                modifier = Modifier.weight(1f),
              )
              DkdOutlinedButton(
                text = "Share PDF",
                onClick = {
                  context.startActivity(
                    container.pdfAndPrintService.createShareFileIntent(pdf, "application/pdf", "Share Barcode Labels")
                  )
                },
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }
  }
}
