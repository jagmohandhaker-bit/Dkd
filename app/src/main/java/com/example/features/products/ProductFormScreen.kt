package com.example.features.products

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.app.AppContainer
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.PriceTier
import com.example.domain.models.Product
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors

@Composable
fun ProductFormScreen(
  container: AppContainer,
  productId: Long? = null,
  scannedBarcode: String? = null,
  onClearScannedBarcode: () -> Unit = {},
  onOpenScanner: () -> Unit,
  onNavigateBack: () -> Unit,
  onSaved: (Long) -> Unit,
) {
  val viewModel: ProductsViewModel =
    viewModel(
      factory = ProductsViewModel.Factory(container.productRepository, container.inventoryRepository)
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var initialized by remember { mutableStateOf(false) }
  var productName by remember { mutableStateOf("") }
  var sku by remember { mutableStateOf("") }
  var barcode by remember { mutableStateOf("") }
  var brand by remember { mutableStateOf("") }
  var hsnCode by remember { mutableStateOf("") }
  var description by remember { mutableStateOf("") }
  var imageUri by remember { mutableStateOf<String?>(null) }
  var selectedCategoryId by remember { mutableStateOf<Long?>(null) }
  var selectedUnitId by remember { mutableStateOf<Long?>(null) }
  var purchasePriceStr by remember { mutableStateOf("") }
  var sellingPriceStr by remember { mutableStateOf("") }
  var mrpStr by remember { mutableStateOf("") }
  var wholesalePriceStr by remember { mutableStateOf("") }
  var customPriceStr by remember { mutableStateOf("") }
  var gstRateBps by remember { mutableIntStateOf(0) }
  var isTaxInclusive by remember { mutableStateOf(false) }
  var openingStockStr by remember { mutableStateOf("0") }
  var minStockStr by remember { mutableStateOf("5") }
  var maxStockStr by remember { mutableStateOf("0") }
  var trackInventory by remember { mutableStateOf(true) }
  var trackExpiry by remember { mutableStateOf(false) }
  var initialBatchNumber by remember { mutableStateOf("") }
  var formError by remember { mutableStateOf<String?>(null) }

  val photoPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
      if (uri != null) {
        imageUri = uri.toString()
      }
    }

  LaunchedEffect(productId) {
    if (productId != null && productId > 0L) {
      viewModel.loadProductDetail(productId)
    }
  }

  LaunchedEffect(uiState.selectedProduct, uiState.selectedPrices, productId) {
    val p = uiState.selectedProduct
    if (productId != null && productId > 0L && p != null && p.id == productId && !initialized) {
      initialized = true
      productName = p.productName
      sku = p.sku.orEmpty()
      barcode = p.barcode.orEmpty()
      brand = p.brand.orEmpty()
      hsnCode = p.hsnCode.orEmpty()
      description = p.description.orEmpty()
      imageUri = p.imageUri
      selectedCategoryId = p.categoryId
      selectedUnitId = p.unitId
      purchasePriceStr = if (p.purchasePricePaise > 0) MoneyFormatter.formatPaise(p.purchasePricePaise, false).replace(",", "") else ""
      sellingPriceStr = if (p.sellingPricePaise > 0) MoneyFormatter.formatPaise(p.sellingPricePaise, false).replace(",", "") else ""
      mrpStr = if (p.mrpPaise > 0) MoneyFormatter.formatPaise(p.mrpPaise, false).replace(",", "") else ""
      gstRateBps = p.gstRateBps
      isTaxInclusive = p.isTaxInclusive
      openingStockStr = MoneyFormatter.formatMilliQty(p.openingStockMilli)
      minStockStr = MoneyFormatter.formatMilliQty(p.minimumStockMilli)
      maxStockStr = MoneyFormatter.formatMilliQty(p.maximumStockMilli)
      trackInventory = p.trackInventory
      trackExpiry = p.trackExpiry
      uiState.selectedPrices.firstOrNull { it.priceTier == PriceTier.WHOLESALE }?.let {
        wholesalePriceStr = MoneyFormatter.formatPaise(it.pricePaise, false).replace(",", "")
      }
      uiState.selectedPrices.firstOrNull { it.priceTier == PriceTier.CUSTOM }?.let {
        customPriceStr = MoneyFormatter.formatPaise(it.pricePaise, false).replace(",", "")
      }
    }
  }

  LaunchedEffect(uiState.units) {
    if (selectedUnitId == null && uiState.units.isNotEmpty()) {
      selectedUnitId = uiState.units.firstOrNull { it.shortName == "PCS" }?.id ?: uiState.units.first().id
    }
  }

  LaunchedEffect(scannedBarcode) {
    if (!scannedBarcode.isNullOrBlank()) {
      barcode = scannedBarcode
      onClearScannedBarcode()
    }
  }

  Column(modifier = Modifier.fillMaxSize().testTag("product_form_screen")) {
    DkdTopBar(
      title = if (productId != null && productId > 0L) "Edit Product" else "Add Product",
      subtitle = "Item Details, Tax, Pricing & Stock",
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
        val displayErr = formError ?: uiState.errorMessage
        if (!displayErr.isNullOrBlank()) {
          DkdStatusBadge(
            text = displayErr,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }

        // Photo & Identity
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (!imageUri.isNullOrBlank()) {
              AsyncImage(
                model = imageUri,
                contentDescription = "Product image",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)),
              )
            }
            DkdOutlinedButton(
              text = if (imageUri == null) "Pick Product Photo (Zero Permission)" else "Change Product Photo",
              onClick = {
                photoPickerLauncher.launch(
                  PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
              },
              testTag = "pick_product_photo_btn",
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          DkdTextField(
            value = productName,
            onValueChange = { productName = it; formError = null },
            label = "Product Name *",
            testTag = "product_name_input",
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdTextField(
              value = sku,
              onValueChange = { sku = it },
              label = "SKU",
              modifier = Modifier.weight(1f),
              testTag = "product_sku_input",
            )
            DkdTextField(
              value = hsnCode,
              onValueChange = { hsnCode = it },
              label = "HSN / SAC",
              modifier = Modifier.weight(1f),
              testTag = "product_hsn_input",
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            DkdTextField(
              value = barcode,
              onValueChange = { barcode = it },
              label = "Barcode (EAN-13 / Code 128)",
              modifier = Modifier.weight(1f),
              testTag = "product_barcode_input",
            )
            IconButton(
              onClick = { barcode = viewModel.generateBarcode() },
              modifier = Modifier.minimumInteractiveComponentSize().testTag("generate_barcode_btn"),
            ) {
              Icon(Icons.Outlined.AutoAwesome, contentDescription = "Auto-generate barcode")
            }
            IconButton(
              onClick = onOpenScanner,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("scan_product_barcode_btn"),
            ) {
              Icon(Icons.Outlined.QrCodeScanner, contentDescription = "Scan barcode")
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DkdTextField(
            value = brand,
            onValueChange = { brand = it },
            label = "Brand (Optional)",
            testTag = "product_brand_input",
          )
        }

        // Category & Unit
        DkdSectionCard {
          Text("Category", style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            FilterChip(
              selected = selectedCategoryId == null,
              onClick = { selectedCategoryId = null },
              label = { Text("Uncategorized") },
              modifier = Modifier.minimumInteractiveComponentSize(),
            )
            uiState.categories.forEach { cat ->
              FilterChip(
                selected = selectedCategoryId == cat.id,
                onClick = { selectedCategoryId = cat.id },
                label = { Text(cat.name) },
                modifier = Modifier.minimumInteractiveComponentSize(),
              )
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Text("Primary Unit", style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            uiState.units.forEach { unit ->
              FilterChip(
                selected = selectedUnitId == unit.id,
                onClick = { selectedUnitId = unit.id },
                label = { Text("${unit.shortName} (${unit.name})") },
                modifier = Modifier.minimumInteractiveComponentSize(),
              )
            }
          }
        }

        // Pricing & GST
        DkdSectionCard {
          Text("Pricing & GST", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdTextField(
              value = purchasePriceStr,
              onValueChange = { purchasePriceStr = it },
              label = "Purchase Rate (₹)",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
              testTag = "product_purchase_price_input",
            )
            DkdTextField(
              value = sellingPriceStr,
              onValueChange = { sellingPriceStr = it; formError = null },
              label = "Selling Price (₹) *",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
              testTag = "product_selling_price_input",
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            DkdTextField(
              value = mrpStr,
              onValueChange = { mrpStr = it },
              label = "MRP (₹)",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
              testTag = "product_mrp_input",
            )
            DkdTextField(
              value = wholesalePriceStr,
              onValueChange = { wholesalePriceStr = it },
              label = "Wholesale Price (₹)",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
              modifier = Modifier.weight(1f),
              testTag = "product_wholesale_price_input",
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DkdTextField(
            value = customPriceStr,
            onValueChange = { customPriceStr = it },
            label = "Custom Tier Price (₹ Optional)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            testTag = "product_custom_price_input",
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Text("GST Slab", style = MaterialTheme.typography.titleSmall)
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(0, 500, 1200, 1800, 2800).forEach { bps ->
              FilterChip(
                selected = gstRateBps == bps,
                onClick = { gstRateBps = bps },
                label = { Text(MoneyFormatter.formatBpsPercent(bps)) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("gst_slab_${bps / 100}"),
              )
            }
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Tax-Inclusive Selling Price", style = MaterialTheme.typography.titleSmall)
              Text("Rate already includes GST", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
            }
            Switch(
              checked = isTaxInclusive,
              onCheckedChange = { isTaxInclusive = it },
              modifier = Modifier.testTag("switch_tax_inclusive"),
            )
          }
        }

        // Inventory & Batch
        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Track Inventory Stock", style = MaterialTheme.typography.titleSmall)
              Text("Disable for services or non-stock items", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
            }
            Switch(
              checked = trackInventory,
              onCheckedChange = { trackInventory = it },
              modifier = Modifier.testTag("switch_track_inventory"),
            )
          }
          if (trackInventory) {
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              if (productId == null || productId == 0L) {
                DkdTextField(
                  value = openingStockStr,
                  onValueChange = { openingStockStr = it },
                  label = "Opening Stock",
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                  modifier = Modifier.weight(1f),
                  testTag = "product_opening_stock_input",
                )
              }
              DkdTextField(
                value = minStockStr,
                onValueChange = { minStockStr = it },
                label = "Min Alert Stock",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                testTag = "product_min_stock_input",
              )
              DkdTextField(
                value = maxStockStr,
                onValueChange = { maxStockStr = it },
                label = "Max Stock",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
                testTag = "product_max_stock_input",
              )
            }
            Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("Track Batches / Expiry", style = MaterialTheme.typography.titleSmall)
              Switch(checked = trackExpiry, onCheckedChange = { trackExpiry = it })
            }
            if ((productId == null || productId == 0L) && trackExpiry) {
              DkdTextField(
                value = initialBatchNumber,
                onValueChange = { initialBatchNumber = it },
                label = "Initial Batch Number (Optional)",
              )
            }
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DkdTextField(
            value = description,
            onValueChange = { description = it },
            label = "Description / Notes",
            singleLine = false,
            minLines = 2,
          )
        }

        DkdPrimaryButton(
          text = if (productId != null && productId > 0L) "Update Product" else "Save Product",
          enabled = !uiState.isLoading,
          testTag = "save_product_btn",
          onClick = {
            if (productName.isBlank()) {
              formError = "Product name is required"
              return@DkdPrimaryButton
            }
            val sellPaise = MoneyFormatter.parseRupeesToPaise(sellingPriceStr)
            if (sellPaise == null || sellPaise <= 0L) {
              formError = "Enter a valid selling price"
              return@DkdPrimaryButton
            }
            val buyPaise = MoneyFormatter.parseRupeesToPaise(purchasePriceStr) ?: 0L
            val mrpPaise = MoneyFormatter.parseRupeesToPaise(mrpStr) ?: sellPaise
            val openMilli = MoneyFormatter.parseQtyToMilli(openingStockStr) ?: 0L
            val minMilli = MoneyFormatter.parseQtyToMilli(minStockStr) ?: 5000L
            val maxMilli = MoneyFormatter.parseQtyToMilli(maxStockStr) ?: 0L
            val existing = uiState.selectedProduct

            viewModel.saveProduct(
              existingId = productId,
              product =
                Product(
                  id = productId ?: 0L,
                  productName = productName.trim(),
                  sku = sku.trim().takeIf { it.isNotEmpty() },
                  barcode = barcode.trim().takeIf { it.isNotEmpty() },
                  categoryId = selectedCategoryId,
                  description = description.trim().takeIf { it.isNotEmpty() },
                  brand = brand.trim().takeIf { it.isNotEmpty() },
                  hsnCode = hsnCode.trim().takeIf { it.isNotEmpty() },
                  imageUri = imageUri,
                  unitId = selectedUnitId,
                  purchasePricePaise = buyPaise,
                  sellingPricePaise = sellPaise,
                  mrpPaise = mrpPaise,
                  gstRateBps = gstRateBps,
                  isTaxInclusive = isTaxInclusive,
                  openingStockMilli = existing?.openingStockMilli ?: openMilli,
                  currentStockMilli = existing?.currentStockMilli ?: openMilli,
                  minimumStockMilli = minMilli,
                  maximumStockMilli = maxMilli,
                  trackInventory = trackInventory,
                  trackExpiry = trackExpiry,
                ),
              wholesalePricePaise = MoneyFormatter.parseRupeesToPaise(wholesalePriceStr),
              customPricePaise = MoneyFormatter.parseRupeesToPaise(customPriceStr),
              initialBatchNumber = initialBatchNumber.takeIf { it.isNotBlank() },
              initialBatchExpiryMillis = null,
              onSaved = onSaved,
            )
          },
        )
        Spacer(modifier = Modifier.height(24.dp))
      }
    }
  }
}
