package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.finance.FinancialCalculationService
import com.example.core.finance.LineCalculationInput
import com.example.core.finance.TaxCalculationService
import com.example.core.finance.TaxSupplyType
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.CashbookEntryEntity
import com.example.data.database.entities.DaybookEntryEntity
import com.example.data.database.entities.InvoiceSettingsEntity
import com.example.data.database.entities.PaymentAllocationEntity
import com.example.data.database.entities.PaymentEntity
import com.example.data.database.entities.PaymentTransactionEntity
import com.example.data.database.entities.PurchaseInvoiceEntity
import com.example.data.database.entities.PurchaseInvoiceItemEntity
import com.example.data.database.entities.PurchaseReturnEntity
import com.example.data.database.entities.PurchaseReturnItemEntity
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.data.services.LedgerService
import com.example.data.services.StockMovementRequest
import com.example.data.services.StockService
import com.example.data.services.SupplierLedgerRequest
import com.example.domain.models.DocumentStatus
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PurchaseInvoice
import com.example.domain.models.PurchaseInvoiceItem
import com.example.domain.models.PurchaseReturn
import com.example.domain.models.PurchaseReturnItem
import com.example.domain.models.StockMovementType
import com.example.domain.repositories.CreatePurchaseRequest
import com.example.domain.repositories.CreatePurchaseReturnRequest
import com.example.domain.repositories.PurchaseRepository
import java.util.Locale

class PurchaseRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val financialCalculationService: FinancialCalculationService,
  private val taxCalculationService: TaxCalculationService,
  private val stockService: StockService,
  private val ledgerService: LedgerService,
  private val auditService: AuditService,
) : PurchaseRepository {

  private val purchaseDao = database.purchaseAndPaymentDao()
  private val productDao = database.productDao()
  private val partyDao = database.partyDao()
  private val businessDao = database.businessProfileDao()
  private val inventoryDao = database.inventoryAndSystemDao()

  override suspend fun createPurchase(request: CreatePurchaseRequest): AppResult<PurchaseInvoice> {
    if (request.items.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Purchase must contain at least one item"))
    }
    if (request.discountPaise < 0L || request.paidAmountPaise < 0L) {
      return AppResult.Failure(
        AppError.ValidationError("Discount and paid amounts cannot be negative")
      )
    }

    return databaseService.runInTransaction {
      val cleanKey = request.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
      if (cleanKey != null) {
        val existing = purchaseDao.getPurchaseByIdempotencyKey(cleanKey)
        if (existing != null) {
          return@runInTransaction loadCompletePurchase(existing)
        }
      }

      val now = System.currentTimeMillis()
      val taxSettings = businessDao.getBusinessTaxSettings()
      val businessProfile = businessDao.getProfileOnce()
      val invoiceSettings = businessDao.getInvoiceSettings() ?: InvoiceSettingsEntity(updatedAt = now)

      val resolvedPurchaseNumber =
        request.purchaseNumber?.trim()?.takeIf { it.isNotEmpty() }
          ?: "${invoiceSettings.purchasePrefix}${String.format(Locale.US, "%04d", invoiceSettings.nextPurchaseNumber)}"

      if (request.purchaseNumber.isNullOrBlank()) {
        businessDao.upsertInvoiceSettings(
          invoiceSettings.copy(
            nextPurchaseNumber = invoiceSettings.nextPurchaseNumber + 1L,
            updatedAt = now,
          )
        )
      }

      val supplier = request.supplierId?.let {
        partyDao.getSupplierById(it)
          ?: throw IllegalArgumentException("Supplier not found (id=$it)")
      }

      val isGstRegistered = taxSettings?.isGstRegistered ?: businessProfile?.isGstRegistered ?: true
      val businessGstinOrState = taxSettings?.gstin ?: taxSettings?.stateCode ?: businessProfile?.gstin
      val supplierGstinOrState = request.supplierStateOrGstinOverride ?: supplier?.gstin ?: supplier?.state
      val supplyType =
        taxCalculationService.determineSupplyType(
          businessGstinOrStateCode = businessGstinOrState,
          partyGstinOrStateCode = supplierGstinOrState,
          isGstRegistered = isGstRegistered,
        )

      val computed =
        request.items.map { item ->
          val product =
            productDao.getProductById(item.productId)
              ?: throw IllegalArgumentException("Product not found (id=${item.productId})")
          val unitShort = product.unitId?.let { productDao.getUnitById(it)?.shortName }
          val calc =
            financialCalculationService.calculateLine(
              LineCalculationInput(
                quantityMilli = item.quantityMilli,
                unitPricePaise = item.purchaseRatePaise,
                discountPaise = item.discountPaise,
                gstRateBps = item.gstRateBps,
                isTaxInclusive = item.isTaxInclusive,
              ),
              supplyType = supplyType,
            )
          PurchaseLineComputed(item, product, unitShort, calc)
        }

      val totals =
        financialCalculationService.calculateInvoiceTotals(
          lines = computed.map { it.calc },
          invoiceDiscountPaise = request.discountPaise,
          paidAmountPaise = request.paidAmountPaise,
          enableRoundOff = false,
        )

      val taxTotal = totals.cgstPaise + totals.sgstPaise + totals.igstPaise + totals.cessPaise
      val entity =
        PurchaseInvoiceEntity(
          purchaseNumber = resolvedPurchaseNumber,
          supplierId = supplier?.id,
          supplierNameSnapshot = supplier?.supplierName ?: request.supplierNameFallback,
          supplierGstinSnapshot = supplier?.gstin,
          purchaseDate = request.purchaseDateMillis,
          subtotalPaise = totals.subtotalPaise,
          discountPaise = request.discountPaise + totals.itemDiscountPaise,
          taxPaise = taxTotal,
          cgstAmountPaise = totals.cgstPaise,
          sgstAmountPaise = totals.sgstPaise,
          igstAmountPaise = totals.igstPaise,
          totalAmountPaise = totals.grandTotalPaise,
          paidAmountPaise = totals.paidAmountPaise,
          outstandingAmountPaise = totals.dueAmountPaise,
          purchaseStatus = DocumentStatus.FINALIZED.name,
          idempotencyKey = cleanKey,
          notes = request.notes,
          createdAt = now,
          updatedAt = now,
        )

      val purchaseId = purchaseDao.insertPurchase(entity)
      val itemEntities =
        computed.map { (input, product, unitShort, calc) ->
          PurchaseInvoiceItemEntity(
            purchaseId = purchaseId,
            productId = product.id,
            productNameSnapshot = product.productName,
            hsnSnapshot = product.hsnCode,
            unitSnapshot = unitShort,
            quantityMilli = input.quantityMilli,
            purchaseRatePaise = input.purchaseRatePaise,
            discountPaise = calc.discountPaise,
            taxableAmountPaise = calc.taxableAmountPaise,
            gstRateBps = input.gstRateBps,
            gstAmountPaise = calc.totalTaxPaise,
            totalAmountPaise = calc.totalAmountPaise,
          )
        }
      purchaseDao.insertPurchaseItems(itemEntities)

      computed.forEachIndexed { idx, (input, product, _, _) ->
        if (product.trackInventory) {
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = product.id,
              batchId = input.batchId,
              movementType = StockMovementType.PURCHASE,
              quantityMilli = input.quantityMilli,
              referenceType = "PURCHASE_INVOICE",
              referenceId = purchaseId,
              referenceNumber = resolvedPurchaseNumber,
              idempotencyKey = cleanKey?.let { "$it:stock:$idx" },
              movementDateMillis = request.purchaseDateMillis,
              notes = "Purchase $resolvedPurchaseNumber",
            )
          )
        }
      }

      if (supplier != null && totals.grandTotalPaise > 0L) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = supplier.id,
            entryType = LedgerEntryType.PURCHASE,
            direction = LedgerDirection.CREDIT,
            amountPaise = totals.grandTotalPaise,
            referenceType = "PURCHASE_INVOICE",
            referenceId = purchaseId,
            referenceNumber = resolvedPurchaseNumber,
            idempotencyKey = cleanKey?.let { "$it:ledger_purchase" },
            entryDateMillis = request.purchaseDateMillis,
            notes = "Purchase $resolvedPurchaseNumber",
          )
        )
      }

      if (totals.paidAmountPaise > 0L) {
        recordPurchaseImmediatePayment(
          purchaseId = purchaseId,
          purchaseNumber = resolvedPurchaseNumber,
          purchaseDateMillis = request.purchaseDateMillis,
          supplierId = supplier?.id,
          paidAmountPaise = totals.paidAmountPaise,
          paymentMethod = request.paymentMethod,
          cleanKey = cleanKey,
          now = now,
        )
      }

      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = request.purchaseDateMillis,
          voucherType = "PURCHASE",
          voucherNumber = resolvedPurchaseNumber,
          partyName = supplier?.supplierName ?: request.supplierNameFallback,
          debitPaise = 0L,
          creditPaise = totals.grandTotalPaise,
          referenceType = "PURCHASE_INVOICE",
          referenceId = purchaseId,
          createdAt = now,
        )
      )

      auditService.log(
        entityType = "purchase_invoices",
        entityId = purchaseId,
        operationType = "CREATE_PURCHASE",
        newValue = "$resolvedPurchaseNumber:${totals.grandTotalPaise}",
        summary = "Recorded purchase $resolvedPurchaseNumber",
        timestampMillis = now,
      )

      loadCompletePurchase(entity.copy(id = purchaseId))
    }
  }

  override suspend fun updatePurchase(
    purchaseId: Long,
    request: CreatePurchaseRequest,
  ): AppResult<PurchaseInvoice> {
    if (request.items.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Purchase must contain at least one item"))
    }
    return databaseService.runInTransaction {
      val existing =
        purchaseDao.getPurchaseById(purchaseId)
          ?: throw IllegalArgumentException("Purchase not found (id=$purchaseId)")
      check(existing.purchaseStatus != DocumentStatus.CANCELLED.name) {
        "Cancelled purchase ${existing.purchaseNumber} cannot be edited"
      }

      val now = System.currentTimeMillis()
      val oldItems = purchaseDao.getPurchaseItems(purchaseId)

      // Reverse prior stock additions and prior supplier ledger payable before re-applying
      oldItems.forEachIndexed { idx, item ->
        val prodId = item.productId ?: return@forEachIndexed
        val prod = productDao.getProductById(prodId)
        if (prod != null && prod.trackInventory) {
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = prodId,
              movementType = StockMovementType.STOCK_OUT,
              quantityMilli = item.quantityMilli,
              referenceType = "PURCHASE_EDIT_REVERSAL",
              referenceId = purchaseId,
              referenceNumber = existing.purchaseNumber,
              idempotencyKey = "pur_edit_rev_stock_${purchaseId}_${now}_$idx",
              movementDateMillis = now,
              notes = "Stock reversal for editing purchase ${existing.purchaseNumber}",
            )
          )
        }
      }
      if (existing.supplierId != null && existing.totalAmountPaise > 0L) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = existing.supplierId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = LedgerDirection.DEBIT,
            amountPaise = existing.totalAmountPaise,
            referenceType = "PURCHASE_EDIT_REVERSAL",
            referenceId = purchaseId,
            referenceNumber = existing.purchaseNumber,
            idempotencyKey = "pur_edit_rev_ledger_${purchaseId}_$now",
            entryDateMillis = now,
            notes = "Ledger reversal for editing purchase ${existing.purchaseNumber}",
          )
        )
      }

      val taxSettings = businessDao.getBusinessTaxSettings()
      val businessProfile = businessDao.getProfileOnce()
      val supplier = request.supplierId?.let {
        partyDao.getSupplierById(it)
          ?: throw IllegalArgumentException("Supplier not found (id=$it)")
      }
      val isGstRegistered = taxSettings?.isGstRegistered ?: businessProfile?.isGstRegistered ?: true
      val businessGstinOrState = taxSettings?.gstin ?: taxSettings?.stateCode ?: businessProfile?.gstin
      val supplierGstinOrState = request.supplierStateOrGstinOverride ?: supplier?.gstin ?: supplier?.state
      val supplyType =
        taxCalculationService.determineSupplyType(
          businessGstinOrStateCode = businessGstinOrState,
          partyGstinOrStateCode = supplierGstinOrState,
          isGstRegistered = isGstRegistered,
        )

      val computed =
        request.items.map { item ->
          val product =
            productDao.getProductById(item.productId)
              ?: throw IllegalArgumentException("Product not found (id=${item.productId})")
          val unitShort = product.unitId?.let { productDao.getUnitById(it)?.shortName }
          val calc =
            financialCalculationService.calculateLine(
              LineCalculationInput(
                quantityMilli = item.quantityMilli,
                unitPricePaise = item.purchaseRatePaise,
                discountPaise = item.discountPaise,
                gstRateBps = item.gstRateBps,
                isTaxInclusive = item.isTaxInclusive,
              ),
              supplyType = supplyType,
            )
          PurchaseLineComputed(item, product, unitShort, calc)
        }

      val effectivePaid = maxOf(existing.paidAmountPaise, request.paidAmountPaise)
      val totals =
        financialCalculationService.calculateInvoiceTotals(
          lines = computed.map { it.calc },
          invoiceDiscountPaise = request.discountPaise,
          paidAmountPaise = effectivePaid,
          enableRoundOff = false,
        )

      val resolvedNumber =
        request.purchaseNumber?.trim()?.takeIf { it.isNotEmpty() } ?: existing.purchaseNumber
      val taxTotal = totals.cgstPaise + totals.sgstPaise + totals.igstPaise + totals.cessPaise
      val updated =
        existing.copy(
          purchaseNumber = resolvedNumber,
          supplierId = supplier?.id,
          supplierNameSnapshot = supplier?.supplierName ?: request.supplierNameFallback,
          supplierGstinSnapshot = supplier?.gstin,
          purchaseDate = request.purchaseDateMillis,
          subtotalPaise = totals.subtotalPaise,
          discountPaise = request.discountPaise + totals.itemDiscountPaise,
          taxPaise = taxTotal,
          cgstAmountPaise = totals.cgstPaise,
          sgstAmountPaise = totals.sgstPaise,
          igstAmountPaise = totals.igstPaise,
          totalAmountPaise = totals.grandTotalPaise,
          paidAmountPaise = totals.paidAmountPaise,
          outstandingAmountPaise = totals.dueAmountPaise,
          notes = request.notes,
          updatedAt = now,
        )
      purchaseDao.updatePurchase(updated)
      purchaseDao.deletePurchaseItems(purchaseId)

      val itemEntities =
        computed.map { (input, product, unitShort, calc) ->
          PurchaseInvoiceItemEntity(
            purchaseId = purchaseId,
            productId = product.id,
            productNameSnapshot = product.productName,
            hsnSnapshot = product.hsnCode,
            unitSnapshot = unitShort,
            quantityMilli = input.quantityMilli,
            purchaseRatePaise = input.purchaseRatePaise,
            discountPaise = calc.discountPaise,
            taxableAmountPaise = calc.taxableAmountPaise,
            gstRateBps = input.gstRateBps,
            gstAmountPaise = calc.totalTaxPaise,
            totalAmountPaise = calc.totalAmountPaise,
          )
        }
      purchaseDao.insertPurchaseItems(itemEntities)

      computed.forEachIndexed { idx, (input, product, _, _) ->
        if (product.trackInventory) {
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = product.id,
              batchId = input.batchId,
              movementType = StockMovementType.PURCHASE,
              quantityMilli = input.quantityMilli,
              referenceType = "PURCHASE_INVOICE",
              referenceId = purchaseId,
              referenceNumber = resolvedNumber,
              idempotencyKey = "pur_edit_stock_${purchaseId}_${now}_$idx",
              movementDateMillis = request.purchaseDateMillis,
              notes = "Updated purchase $resolvedNumber",
            )
          )
        }
      }

      if (supplier != null && totals.grandTotalPaise > 0L) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = supplier.id,
            entryType = LedgerEntryType.PURCHASE,
            direction = LedgerDirection.CREDIT,
            amountPaise = totals.grandTotalPaise,
            referenceType = "PURCHASE_INVOICE",
            referenceId = purchaseId,
            referenceNumber = resolvedNumber,
            idempotencyKey = "pur_edit_ledger_${purchaseId}_$now",
            entryDateMillis = request.purchaseDateMillis,
            notes = "Updated purchase $resolvedNumber",
          )
        )
      }

      val additionalPaid = (totals.paidAmountPaise - existing.paidAmountPaise).coerceAtLeast(0L)
      if (additionalPaid > 0L) {
        recordPurchaseImmediatePayment(
          purchaseId = purchaseId,
          purchaseNumber = resolvedNumber,
          purchaseDateMillis = request.purchaseDateMillis,
          supplierId = supplier?.id,
          paidAmountPaise = additionalPaid,
          paymentMethod = request.paymentMethod,
          cleanKey = "pur_edit_pay_${purchaseId}_$now",
          now = now,
        )
      }

      auditService.log(
        entityType = "purchase_invoices",
        entityId = purchaseId,
        operationType = "UPDATE_PURCHASE",
        previousValue = "${existing.purchaseNumber}:${existing.totalAmountPaise}",
        newValue = "$resolvedNumber:${totals.grandTotalPaise}",
        summary = "Updated purchase $resolvedNumber",
        timestampMillis = now,
      )

      loadCompletePurchase(updated)
    }
  }

  override suspend fun cancelPurchase(purchaseId: Long, reason: String?): AppResult<PurchaseInvoice> {
    val cleanReason = reason?.trim()?.takeIf { it.isNotEmpty() } ?: "Cancelled by user"
    return databaseService.runInTransaction {
      val existing =
        purchaseDao.getPurchaseById(purchaseId)
          ?: throw IllegalArgumentException("Purchase not found (id=$purchaseId)")
      check(existing.purchaseStatus != DocumentStatus.CANCELLED.name) {
        "Purchase ${existing.purchaseNumber} is already cancelled"
      }
      val now = System.currentTimeMillis()
      val items = purchaseDao.getPurchaseItems(purchaseId)
      items.forEachIndexed { idx, item ->
        val prodId = item.productId ?: return@forEachIndexed
        val prod = productDao.getProductById(prodId)
        if (prod != null && prod.trackInventory) {
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = prodId,
              movementType = StockMovementType.STOCK_OUT,
              quantityMilli = item.quantityMilli,
              referenceType = "PURCHASE_CANCEL",
              referenceId = purchaseId,
              referenceNumber = existing.purchaseNumber,
              idempotencyKey = "pur_cancel_stock_${purchaseId}_$idx",
              movementDateMillis = now,
              notes = "Cancelled purchase ${existing.purchaseNumber}: $cleanReason",
            )
          )
        }
      }
      if (existing.supplierId != null && existing.outstandingAmountPaise > 0L) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = existing.supplierId,
            entryType = LedgerEntryType.ADJUSTMENT,
            direction = LedgerDirection.DEBIT,
            amountPaise = existing.outstandingAmountPaise,
            referenceType = "PURCHASE_CANCEL",
            referenceId = purchaseId,
            referenceNumber = existing.purchaseNumber,
            idempotencyKey = "pur_cancel_ledger_$purchaseId",
            entryDateMillis = now,
            notes = "Cancelled purchase ${existing.purchaseNumber}: $cleanReason",
          )
        )
      }
      purchaseDao.markPurchaseCancelled(purchaseId, now)
      auditService.log(
        entityType = "purchase_invoices",
        entityId = purchaseId,
        operationType = "CANCEL_PURCHASE",
        previousValue = existing.purchaseStatus,
        newValue = DocumentStatus.CANCELLED.name,
        summary = "Cancelled purchase ${existing.purchaseNumber}: $cleanReason",
        timestampMillis = now,
      )
      loadCompletePurchase(
        purchaseDao.getPurchaseById(purchaseId) ?: existing.copy(purchaseStatus = DocumentStatus.CANCELLED.name)
      )
    }
  }

  override suspend fun getPurchaseById(purchaseId: Long): AppResult<PurchaseInvoice?> {
    return runDatabaseSafely {
      val entity = purchaseDao.getPurchaseById(purchaseId) ?: return@runDatabaseSafely null
      loadCompletePurchase(entity)
    }
  }

  override suspend fun searchPurchases(
    request: PageRequest
  ): AppResult<PagedResult<PurchaseInvoice>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val rows =
        purchaseDao.searchPurchasesPaged(
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        purchaseDao.countPurchases(cleanQuery, request.fromDateMillis, request.toDateMillis)
      PagedResult(
        items = rows.map { it.toDomain(emptyList()) },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getSupplierPendingPurchases(supplierId: Long): AppResult<List<PurchaseInvoice>> {
    return runDatabaseSafely {
      purchaseDao.getSupplierPendingPurchases(supplierId).map { it.toDomain(emptyList()) }
    }
  }

  override suspend fun createPurchaseReturn(
    request: CreatePurchaseReturnRequest
  ): AppResult<PurchaseReturn> {
    if (request.items.isEmpty()) {
      return AppResult.Failure(
        AppError.ValidationError("Purchase return must contain at least one item")
      )
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val returnNumber =
        request.returnNumber?.trim()?.takeIf { it.isNotEmpty() } ?: "PRN-$now"
      val original = request.originalPurchaseId?.let { purchaseDao.getPurchaseById(it) }
      val originalItemsById =
        if (original != null) purchaseDao.getPurchaseItems(original.id).associateBy { it.id } else emptyMap()
      val resolvedSupplierId = request.supplierId ?: original?.supplierId

      val computed =
        request.items.map { item ->
          require(item.quantityMilli > 0L) { "Return quantity must be greater than zero" }
          if (item.purchaseItemId != null) {
            val origLine =
              originalItemsById[item.purchaseItemId]
                ?: throw IllegalArgumentException("Original purchase item not found (id=${item.purchaseItemId})")
            val alreadyReturned = purchaseDao.getAlreadyReturnedQtyForPurchaseItem(item.purchaseItemId)
            val remaining = origLine.quantityMilli - alreadyReturned
            require(item.quantityMilli <= remaining) {
              "Cannot return more than remaining purchased quantity for ${origLine.productNameSnapshot}"
            }
          }
          val product =
            productDao.getProductById(item.productId)
              ?: throw IllegalArgumentException("Product not found (id=${item.productId})")
          val calc =
            financialCalculationService.calculateLine(
              LineCalculationInput(
                quantityMilli = item.quantityMilli,
                unitPricePaise = item.unitCostPaise,
                gstRateBps = item.gstRateBps,
              ),
              supplyType = TaxSupplyType.INTRA_STATE,
            )
          Triple(item, product, calc)
        }

      val subtotal = computed.sumOf { it.third.taxableAmountPaise }
      val taxTotal = computed.sumOf { it.third.totalTaxPaise }
      val total = computed.sumOf { it.third.totalAmountPaise }

      val returnEntity =
        PurchaseReturnEntity(
          returnNumber = returnNumber,
          originalPurchaseId = request.originalPurchaseId,
          supplierId = resolvedSupplierId,
          returnDate = request.returnDateMillis,
          subtotalPaise = subtotal,
          taxPaise = taxTotal,
          totalPaise = total,
          status = DocumentStatus.FINALIZED.name,
          reason = request.reason,
          createdAt = now,
        )
      val returnId = purchaseDao.insertPurchaseReturn(returnEntity)

      val itemEntities =
        computed.map { (input, product, calc) ->
          PurchaseReturnItemEntity(
            purchaseReturnId = returnId,
            purchaseItemId = input.purchaseItemId,
            productId = product.id,
            productNameSnapshot = product.productName,
            quantityMilli = input.quantityMilli,
            unitCostPaise = input.unitCostPaise,
            taxPaise = calc.totalTaxPaise,
            totalAmountPaise = calc.totalAmountPaise,
          )
        }
      purchaseDao.insertPurchaseReturnItems(itemEntities)

      computed.forEachIndexed { idx, (input, product, _) ->
        if (product.trackInventory) {
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = product.id,
              movementType = StockMovementType.PURCHASE_RETURN,
              quantityMilli = input.quantityMilli,
              referenceType = "PURCHASE_RETURN",
              referenceId = returnId,
              referenceNumber = returnNumber,
              idempotencyKey = "purchase_return_${returnId}_$idx",
              movementDateMillis = request.returnDateMillis,
              notes = "Purchase return $returnNumber",
            )
          )
        }
      }

      if (resolvedSupplierId != null && total > 0L) {
        ledgerService.postSupplierEntryInTransaction(
          SupplierLedgerRequest(
            supplierId = resolvedSupplierId,
            entryType = LedgerEntryType.PURCHASE_RETURN,
            direction = LedgerDirection.DEBIT,
            amountPaise = total,
            referenceType = "PURCHASE_RETURN",
            referenceId = returnId,
            referenceNumber = returnNumber,
            idempotencyKey = "purchase_return_ledger_$returnId",
            entryDateMillis = request.returnDateMillis,
            notes = "Debit note $returnNumber",
          )
        )
      }

      if (original != null && original.outstandingAmountPaise > 0L && total > 0L) {
        val creditApplied = minOf(original.outstandingAmountPaise, total)
        val newOutstanding = original.outstandingAmountPaise - creditApplied
        purchaseDao.updatePurchasePaymentTotals(
          purchaseId = original.id,
          paidPaise = original.paidAmountPaise,
          outstandingPaise = newOutstanding,
          updatedAt = now,
        )
      }

      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = request.returnDateMillis,
          voucherType = "PURCHASE_RETURN",
          voucherNumber = returnNumber,
          partyName = original?.supplierNameSnapshot,
          debitPaise = total,
          creditPaise = 0L,
          referenceType = "PURCHASE_RETURN",
          referenceId = returnId,
          createdAt = now,
        )
      )

      auditService.log(
        entityType = "purchase_returns",
        entityId = returnId,
        operationType = "CREATE_PURCHASE_RETURN",
        newValue = "$returnNumber:$total",
        summary = "Recorded purchase return $returnNumber",
        timestampMillis = now,
      )

      loadCompletePurchaseReturn(returnEntity.copy(id = returnId))
    }
  }

  override suspend fun getPurchaseReturnById(returnId: Long): AppResult<PurchaseReturn?> {
    return runDatabaseSafely {
      val entity = purchaseDao.getPurchaseReturnById(returnId) ?: return@runDatabaseSafely null
      loadCompletePurchaseReturn(entity)
    }
  }

  override suspend fun searchPurchaseReturns(
    request: PageRequest
  ): AppResult<PagedResult<PurchaseReturn>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val rows =
        purchaseDao.searchPurchaseReturnsPaged(
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        purchaseDao.countPurchaseReturns(cleanQuery, request.fromDateMillis, request.toDateMillis)
      PagedResult(
        items = rows.map { loadCompletePurchaseReturn(it) },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  private suspend fun recordPurchaseImmediatePayment(
    purchaseId: Long,
    purchaseNumber: String,
    purchaseDateMillis: Long,
    supplierId: Long?,
    paidAmountPaise: Long,
    paymentMethod: com.example.domain.models.PaymentMethodType,
    cleanKey: String?,
    now: Long,
  ) {
    val payNum = "PAY-$purchaseNumber"
    val paymentId =
      purchaseDao.insertPayment(
        PaymentEntity(
          paymentNumber = payNum,
          paymentDate = purchaseDateMillis,
          amountPaise = paidAmountPaise,
          paymentDirection = PaymentDirection.OUTBOUND.name,
          paymentMethod = paymentMethod.code,
          supplierId = supplierId,
          purchaseId = purchaseId,
          idempotencyKey = cleanKey?.let { "$it:payment" },
          notes = "Payment for purchase $purchaseNumber",
          createdAt = now,
        )
      )
    purchaseDao.insertPaymentAllocations(
      listOf(
        PaymentAllocationEntity(
          paymentId = paymentId,
          targetType = "PURCHASE_INVOICE",
          targetId = purchaseId,
          allocatedAmountPaise = paidAmountPaise,
          createdAt = now,
        )
      )
    )
    purchaseDao.insertPaymentTransaction(
      PaymentTransactionEntity(
        paymentId = paymentId,
        methodCode = paymentMethod.code,
        amountPaise = paidAmountPaise,
        recordedAt = now,
      )
    )
    if (supplierId != null) {
      ledgerService.postSupplierEntryInTransaction(
        SupplierLedgerRequest(
          supplierId = supplierId,
          entryType = LedgerEntryType.PAYMENT,
          direction = LedgerDirection.DEBIT,
          amountPaise = paidAmountPaise,
          referenceType = "PAYMENT",
          referenceId = paymentId,
          referenceNumber = payNum,
          idempotencyKey = cleanKey?.let { "$it:ledger_payment" },
          entryDateMillis = purchaseDateMillis,
          notes = "Paid on $purchaseNumber",
        )
      )
    }
    inventoryDao.insertCashbookEntry(
      CashbookEntryEntity(
        entryDate = purchaseDateMillis,
        entryType = "PURCHASE_PAYMENT",
        direction = "OUT",
        amountPaise = paidAmountPaise,
        paymentMethod = paymentMethod.code,
        referenceType = "PURCHASE_INVOICE",
        referenceId = purchaseId,
        referenceNumber = purchaseNumber,
        notes = "Payment on $purchaseNumber",
        createdAt = now,
      )
    )
  }

  private suspend fun loadCompletePurchase(entity: PurchaseInvoiceEntity): PurchaseInvoice {
    val items =
      purchaseDao.getPurchaseItems(entity.id).map {
        PurchaseInvoiceItem(
          id = it.id,
          purchaseId = it.purchaseId,
          productId = it.productId,
          productNameSnapshot = it.productNameSnapshot,
          hsnSnapshot = it.hsnSnapshot,
          unitSnapshot = it.unitSnapshot,
          quantityMilli = it.quantityMilli,
          purchaseRatePaise = it.purchaseRatePaise,
          discountPaise = it.discountPaise,
          taxableAmountPaise = it.taxableAmountPaise,
          gstRateBps = it.gstRateBps,
          gstAmountPaise = it.gstAmountPaise,
          totalAmountPaise = it.totalAmountPaise,
        )
      }
    return entity.toDomain(items)
  }

  private suspend fun loadCompletePurchaseReturn(entity: PurchaseReturnEntity): PurchaseReturn {
    val items =
      purchaseDao.getPurchaseReturnItems(entity.id).map {
        PurchaseReturnItem(
          id = it.id,
          purchaseReturnId = it.purchaseReturnId,
          purchaseItemId = it.purchaseItemId,
          productId = it.productId,
          productNameSnapshot = it.productNameSnapshot,
          quantityMilli = it.quantityMilli,
          unitCostPaise = it.unitCostPaise,
          taxPaise = it.taxPaise,
          totalAmountPaise = it.totalAmountPaise,
        )
      }
    return PurchaseReturn(
      id = entity.id,
      returnNumber = entity.returnNumber,
      originalPurchaseId = entity.originalPurchaseId,
      supplierId = entity.supplierId,
      returnDateMillis = entity.returnDate,
      subtotalPaise = entity.subtotalPaise,
      taxPaise = entity.taxPaise,
      totalPaise = entity.totalPaise,
      status = DocumentStatus.valueOf(entity.status),
      reason = entity.reason,
      items = items,
      createdAtMillis = entity.createdAt,
    )
  }

  private fun PurchaseInvoiceEntity.toDomain(
    items: List<PurchaseInvoiceItem>
  ): PurchaseInvoice {
    return PurchaseInvoice(
      id = id,
      purchaseNumber = purchaseNumber,
      supplierId = supplierId,
      supplierNameSnapshot = supplierNameSnapshot,
      supplierGstinSnapshot = supplierGstinSnapshot,
      purchaseDateMillis = purchaseDate,
      subtotalPaise = subtotalPaise,
      discountPaise = discountPaise,
      taxPaise = taxPaise,
      cgstAmountPaise = cgstAmountPaise,
      sgstAmountPaise = sgstAmountPaise,
      igstAmountPaise = igstAmountPaise,
      totalAmountPaise = totalAmountPaise,
      paidAmountPaise = paidAmountPaise,
      outstandingAmountPaise = outstandingAmountPaise,
      purchaseStatus = DocumentStatus.valueOf(purchaseStatus),
      idempotencyKey = idempotencyKey,
      notes = notes,
      items = items,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )
  }

  private data class PurchaseLineComputed(
    val input: com.example.domain.repositories.CreatePurchaseItemInput,
    val product: com.example.data.database.entities.ProductEntity,
    val unitShort: String?,
    val calc: com.example.core.finance.LineCalculationResult,
  )
}
