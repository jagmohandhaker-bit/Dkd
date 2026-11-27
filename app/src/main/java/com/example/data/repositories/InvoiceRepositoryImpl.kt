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
import com.example.data.database.entities.SalesInvoiceEntity
import com.example.data.database.entities.SalesInvoiceItemEntity
import com.example.data.database.entities.SalesInvoiceTaxEntity
import com.example.data.database.entities.SalesReturnEntity
import com.example.data.database.entities.SalesReturnItemEntity
import com.example.data.services.AuditService
import com.example.data.services.CustomerLedgerRequest
import com.example.data.services.DatabaseService
import com.example.data.services.LedgerService
import com.example.data.services.StockMovementRequest
import com.example.data.services.StockService
import com.example.domain.models.DocumentStatus
import com.example.domain.models.InvoiceType
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentStatus
import com.example.domain.models.SalesInvoice
import com.example.domain.models.SalesInvoiceItem
import com.example.domain.models.SalesInvoiceTax
import com.example.domain.models.SalesReturn
import com.example.domain.models.SalesReturnItem
import com.example.domain.models.StockMovementType
import com.example.domain.repositories.CreateSalesInvoiceItemInput
import com.example.domain.repositories.CreateSalesInvoiceRequest
import com.example.domain.repositories.CreateSalesReturnRequest
import com.example.domain.repositories.InvoiceRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale

class InvoiceRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val financialCalculationService: FinancialCalculationService,
  private val taxCalculationService: TaxCalculationService,
  private val stockService: StockService,
  private val ledgerService: LedgerService,
  private val auditService: AuditService,
) : InvoiceRepository {

  private val salesDao = database.salesDao()
  private val productDao = database.productDao()
  private val partyDao = database.partyDao()
  private val businessDao = database.businessProfileDao()
  private val purchaseAndPaymentDao = database.purchaseAndPaymentDao()
  private val inventoryDao = database.inventoryAndSystemDao()
  private val reminderDao = database.reminderDao()

  override suspend fun createInvoice(request: CreateSalesInvoiceRequest): AppResult<SalesInvoice> {
    if (request.items.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Invoice must have at least one item"))
    }
    if (request.invoiceDiscountPaise < 0L || request.paidAmountPaise < 0L) {
      return AppResult.Failure(
        AppError.ValidationError("Discount and paid amounts cannot be negative")
      )
    }

    return databaseService.runInTransaction {
      val cleanKey = request.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
      if (cleanKey != null) {
        val existing = salesDao.getInvoiceByIdempotencyKey(cleanKey)
        if (existing != null) {
          return@runInTransaction loadCompleteInvoice(existing)
        }
      }

      val now = System.currentTimeMillis()
      val businessSettings = businessDao.getBusinessSettings()
      val taxSettings = businessDao.getBusinessTaxSettings()
      val businessProfile = businessDao.getProfileOnce()
      val invoiceSettings = businessDao.getInvoiceSettings() ?: InvoiceSettingsEntity(updatedAt = now)

      val resolvedInvoiceNumber =
        request.invoiceNumber?.trim()?.takeIf { it.isNotEmpty() }
          ?: if (request.saveAsDraft) {
            "DRF-${invoiceSettings.invoicePrefix}${String.format(Locale.US, "%04d", invoiceSettings.nextInvoiceNumber)}"
          } else {
            "${invoiceSettings.invoicePrefix}${String.format(Locale.US, "%04d", invoiceSettings.nextInvoiceNumber)}"
          }

      if (request.invoiceNumber.isNullOrBlank()) {
        businessDao.upsertInvoiceSettings(
          invoiceSettings.copy(
            nextInvoiceNumber = invoiceSettings.nextInvoiceNumber + 1L,
            updatedAt = now,
          )
        )
      }

      val customer = request.customerId?.let {
        partyDao.getCustomerById(it)
          ?: throw IllegalArgumentException("Customer not found (id=$it)")
      }

      val isGstRegistered = taxSettings?.isGstRegistered ?: businessProfile?.isGstRegistered ?: false
      val businessGstinOrState = taxSettings?.gstin ?: taxSettings?.stateCode ?: businessProfile?.gstin
      val partyGstinOrState = request.customerStateOrGstinOverride ?: customer?.gstin ?: customer?.state

      val supplyType =
        when (request.invoiceType) {
          InvoiceType.BILL_OF_SUPPLY -> TaxSupplyType.EXEMPT
          InvoiceType.TAX_INVOICE, InvoiceType.RETAIL_RECEIPT ->
            taxCalculationService.determineSupplyType(
              businessGstinOrStateCode = businessGstinOrState,
              partyGstinOrStateCode = partyGstinOrState,
              isGstRegistered = isGstRegistered,
            )
        }

      val lineInputsAndProducts =
        request.items.map { item ->
          val product =
            productDao.getProductById(item.productId)
              ?: throw IllegalArgumentException("Product not found (id=${item.productId})")
          val unitShort = product.unitId?.let { productDao.getUnitById(it)?.shortName }
          val unitPrice = item.unitPricePaiseOverride ?: product.sellingPricePaise
          val gstRate =
            if (supplyType == TaxSupplyType.EXEMPT) 0
            else item.gstRateBpsOverride ?: product.gstRateBps
          val inclusive = item.isTaxInclusive ?: product.isTaxInclusive

          val calc =
            financialCalculationService.calculateLine(
              LineCalculationInput(
                quantityMilli = item.quantityMilli,
                unitPricePaise = unitPrice,
                discountPaise = item.discountPaise,
                gstRateBps = gstRate,
                cessRateBps = if (supplyType == TaxSupplyType.EXEMPT) 0 else item.cessRateBps,
                isTaxInclusive = inclusive,
              ),
              supplyType = supplyType,
            )
          LineComputed(item, product, unitShort, calc)
        }

      val totals =
        financialCalculationService.calculateInvoiceTotals(
          lines = lineInputsAndProducts.map { it.calc },
          invoiceDiscountPaise = request.invoiceDiscountPaise,
          paidAmountPaise = if (request.saveAsDraft) 0L else request.paidAmountPaise,
          enableRoundOff = businessSettings?.enableRoundOff ?: true,
        )

      val customerAddressSnapshot =
        customer?.let {
          listOfNotNull(it.address, it.city, it.state, it.pincode)
            .filter { part -> part.isNotBlank() }
            .joinToString(", ")
            .takeIf { joined -> joined.isNotEmpty() }
        }

      val docStatus = if (request.saveAsDraft) DocumentStatus.DRAFT else DocumentStatus.FINALIZED

      val invoiceEntity =
        SalesInvoiceEntity(
          invoiceNumber = resolvedInvoiceNumber,
          invoiceType = request.invoiceType.name,
          invoiceDate = request.invoiceDateMillis,
          dueDate = request.dueDateMillis,
          customerId = customer?.id,
          customerNameSnapshot = customer?.customerName ?: request.customerNameFallback,
          customerPhoneSnapshot = customer?.phone,
          customerGstinSnapshot = customer?.gstin,
          customerAddressSnapshot = customerAddressSnapshot,
          subtotalPaise = totals.subtotalPaise,
          itemDiscountPaise = totals.itemDiscountPaise,
          invoiceDiscountPaise = totals.invoiceDiscountPaise,
          taxableAmountPaise = totals.taxableAmountPaise,
          cgstAmountPaise = totals.cgstPaise,
          sgstAmountPaise = totals.sgstPaise,
          igstAmountPaise = totals.igstPaise,
          cessAmountPaise = totals.cessPaise,
          roundOffPaise = totals.roundOffPaise,
          grandTotalPaise = totals.grandTotalPaise,
          paidAmountPaise = totals.paidAmountPaise,
          dueAmountPaise = totals.dueAmountPaise,
          paymentStatus = totals.paymentStatus.name,
          paymentMethod = request.paymentMethod.code,
          notes = request.notes ?: invoiceSettings.defaultNotes,
          terms = request.terms ?: invoiceSettings.defaultTerms,
          status = docStatus.name,
          isCancelled = false,
          idempotencyKey = cleanKey,
          createdAt = now,
          updatedAt = now,
        )

      val invoiceId = salesDao.insertInvoice(invoiceEntity)

      val itemEntities =
        lineInputsAndProducts.map { (input, product, unitShort, calc) ->
          SalesInvoiceItemEntity(
            invoiceId = invoiceId,
            productId = product.id,
            productNameSnapshot = product.productName,
            skuSnapshot = product.sku,
            hsnSnapshot = product.hsnCode,
            unitSnapshot = unitShort,
            quantityMilli = input.quantityMilli,
            unitPricePaise = input.unitPricePaiseOverride ?: product.sellingPricePaise,
            discountPaise = calc.discountPaise,
            taxableAmountPaise = calc.taxableAmountPaise,
            gstRateBps = if (supplyType == TaxSupplyType.EXEMPT) 0 else (input.gstRateBpsOverride ?: product.gstRateBps),
            cgstAmountPaise = calc.cgstPaise,
            sgstAmountPaise = calc.sgstPaise,
            igstAmountPaise = calc.igstPaise,
            cessAmountPaise = calc.cessPaise,
            totalAmountPaise = calc.totalAmountPaise,
          )
        }
      salesDao.insertInvoiceItems(itemEntities)

      val taxEntities = buildTaxSummaryEntities(invoiceId, itemEntities, totals.invoiceDiscountPaise)
      if (taxEntities.isNotEmpty()) {
        salesDao.insertInvoiceTaxes(taxEntities)
      }

      if (!request.saveAsDraft) {
        applyFinalizedPosting(
          invoiceId = invoiceId,
          invoiceNumber = resolvedInvoiceNumber,
          invoiceDateMillis = request.invoiceDateMillis,
          customer = customer,
          customerNameFallback = request.customerNameFallback,
          lineInputs = lineInputsAndProducts,
          grandTotalPaise = totals.grandTotalPaise,
          paidAmountPaise = totals.paidAmountPaise,
          paymentMethod = request.paymentMethod,
          transactionReference = request.transactionReference,
          cleanKey = cleanKey,
          now = now,
        )
      }

      auditService.log(
        entityType = "sales_invoices",
        entityId = invoiceId,
        operationType = if (request.saveAsDraft) "SAVE_DRAFT_INVOICE" else "CREATE_INVOICE",
        newValue = "$resolvedInvoiceNumber:${totals.grandTotalPaise}",
        summary = "${if (request.saveAsDraft) "Saved draft" else "Created"} invoice $resolvedInvoiceNumber",
        timestampMillis = now,
      )

      loadCompleteInvoice(invoiceEntity.copy(id = invoiceId))
    }
  }

  override suspend fun updateInvoice(
    invoiceId: Long,
    request: CreateSalesInvoiceRequest,
  ): AppResult<SalesInvoice> {
    if (request.items.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Invoice must have at least one item"))
    }
    return databaseService.runInTransaction {
      val existing =
        salesDao.getInvoiceById(invoiceId)
          ?: throw IllegalArgumentException("Invoice not found (id=$invoiceId)")
      check(!existing.isCancelled) { "Cancelled invoice ${existing.invoiceNumber} cannot be edited" }

      val now = System.currentTimeMillis()
      val existingItems = salesDao.getInvoiceItems(invoiceId)
      val wasFinalized = existing.status == DocumentStatus.FINALIZED.name

      if (wasFinalized) {
        // Reverse stock and previous ledger charge before re-applying new values
        existingItems.forEachIndexed { idx, item ->
          val prodId = item.productId ?: return@forEachIndexed
          val prod = productDao.getProductById(prodId)
          if (prod != null && prod.trackInventory) {
            stockService.recordMovementInTransaction(
              StockMovementRequest(
                productId = prodId,
                movementType = StockMovementType.STOCK_IN,
                quantityMilli = item.quantityMilli,
                referenceType = "INVOICE_EDIT_REVERSAL",
                referenceId = invoiceId,
                referenceNumber = existing.invoiceNumber,
                idempotencyKey = "edit_rev_stock_${invoiceId}_${now}_$idx",
                movementDateMillis = now,
                notes = "Reversal for editing invoice ${existing.invoiceNumber}",
              )
            )
          }
        }
        if (existing.customerId != null && existing.grandTotalPaise > 0L) {
          ledgerService.postCustomerEntryInTransaction(
            CustomerLedgerRequest(
              customerId = existing.customerId,
              entryType = LedgerEntryType.ADJUSTMENT,
              direction = LedgerDirection.CREDIT,
              amountPaise = existing.grandTotalPaise,
              referenceType = "INVOICE_EDIT_REVERSAL",
              referenceId = invoiceId,
              referenceNumber = existing.invoiceNumber,
              idempotencyKey = "edit_rev_ledger_${invoiceId}_$now",
              entryDateMillis = now,
              notes = "Reversal for editing invoice ${existing.invoiceNumber}",
            )
          )
        }
      }

      val businessSettings = businessDao.getBusinessSettings()
      val taxSettings = businessDao.getBusinessTaxSettings()
      val businessProfile = businessDao.getProfileOnce()
      val customer = request.customerId?.let {
        partyDao.getCustomerById(it)
          ?: throw IllegalArgumentException("Customer not found (id=$it)")
      }
      val isGstRegistered = taxSettings?.isGstRegistered ?: businessProfile?.isGstRegistered ?: false
      val businessGstinOrState = taxSettings?.gstin ?: taxSettings?.stateCode ?: businessProfile?.gstin
      val partyGstinOrState = request.customerStateOrGstinOverride ?: customer?.gstin ?: customer?.state
      val supplyType =
        when (request.invoiceType) {
          InvoiceType.BILL_OF_SUPPLY -> TaxSupplyType.EXEMPT
          InvoiceType.TAX_INVOICE, InvoiceType.RETAIL_RECEIPT ->
            taxCalculationService.determineSupplyType(businessGstinOrState, partyGstinOrState, isGstRegistered)
        }

      val lineInputsAndProducts =
        request.items.map { item ->
          val product =
            productDao.getProductById(item.productId)
              ?: throw IllegalArgumentException("Product not found (id=${item.productId})")
          val unitShort = product.unitId?.let { productDao.getUnitById(it)?.shortName }
          val unitPrice = item.unitPricePaiseOverride ?: product.sellingPricePaise
          val gstRate =
            if (supplyType == TaxSupplyType.EXEMPT) 0
            else item.gstRateBpsOverride ?: product.gstRateBps
          val inclusive = item.isTaxInclusive ?: product.isTaxInclusive
          val calc =
            financialCalculationService.calculateLine(
              LineCalculationInput(
                quantityMilli = item.quantityMilli,
                unitPricePaise = unitPrice,
                discountPaise = item.discountPaise,
                gstRateBps = gstRate,
                cessRateBps = if (supplyType == TaxSupplyType.EXEMPT) 0 else item.cessRateBps,
                isTaxInclusive = inclusive,
              ),
              supplyType = supplyType,
            )
          LineComputed(item, product, unitShort, calc)
        }

      // Preserve existing collected amount on finalized invoice edits if user didn't pass a lower paid amount
      val effectivePaidInput =
        if (wasFinalized) maxOf(existing.paidAmountPaise, request.paidAmountPaise)
        else if (request.saveAsDraft) 0L
        else request.paidAmountPaise

      val totals =
        financialCalculationService.calculateInvoiceTotals(
          lines = lineInputsAndProducts.map { it.calc },
          invoiceDiscountPaise = request.invoiceDiscountPaise,
          paidAmountPaise = effectivePaidInput,
          enableRoundOff = businessSettings?.enableRoundOff ?: true,
        )

      val resolvedNumber =
        request.invoiceNumber?.trim()?.takeIf { it.isNotEmpty() }
          ?: if (!wasFinalized && !request.saveAsDraft && existing.invoiceNumber.startsWith("DRF-")) {
            existing.invoiceNumber.removePrefix("DRF-")
          } else {
            existing.invoiceNumber
          }

      val newStatus = if (request.saveAsDraft && !wasFinalized) DocumentStatus.DRAFT else DocumentStatus.FINALIZED
      val customerAddressSnapshot =
        customer?.let {
          listOfNotNull(it.address, it.city, it.state, it.pincode)
            .filter { part -> part.isNotBlank() }
            .joinToString(", ")
            .takeIf { joined -> joined.isNotEmpty() }
        }

      val updatedEntity =
        existing.copy(
          invoiceNumber = resolvedNumber,
          invoiceType = request.invoiceType.name,
          invoiceDate = request.invoiceDateMillis,
          dueDate = request.dueDateMillis,
          customerId = customer?.id,
          customerNameSnapshot = customer?.customerName ?: request.customerNameFallback,
          customerPhoneSnapshot = customer?.phone,
          customerGstinSnapshot = customer?.gstin,
          customerAddressSnapshot = customerAddressSnapshot,
          subtotalPaise = totals.subtotalPaise,
          itemDiscountPaise = totals.itemDiscountPaise,
          invoiceDiscountPaise = totals.invoiceDiscountPaise,
          taxableAmountPaise = totals.taxableAmountPaise,
          cgstAmountPaise = totals.cgstPaise,
          sgstAmountPaise = totals.sgstPaise,
          igstAmountPaise = totals.igstPaise,
          cessAmountPaise = totals.cessPaise,
          roundOffPaise = totals.roundOffPaise,
          grandTotalPaise = totals.grandTotalPaise,
          paidAmountPaise = totals.paidAmountPaise,
          dueAmountPaise = totals.dueAmountPaise,
          paymentStatus = totals.paymentStatus.name,
          paymentMethod = request.paymentMethod.code,
          notes = request.notes,
          terms = request.terms,
          status = newStatus.name,
          updatedAt = now,
        )

      salesDao.updateInvoice(updatedEntity)
      salesDao.deleteInvoiceItems(invoiceId)
      salesDao.deleteInvoiceTaxes(invoiceId)

      val itemEntities =
        lineInputsAndProducts.map { (input, product, unitShort, calc) ->
          SalesInvoiceItemEntity(
            invoiceId = invoiceId,
            productId = product.id,
            productNameSnapshot = product.productName,
            skuSnapshot = product.sku,
            hsnSnapshot = product.hsnCode,
            unitSnapshot = unitShort,
            quantityMilli = input.quantityMilli,
            unitPricePaise = input.unitPricePaiseOverride ?: product.sellingPricePaise,
            discountPaise = calc.discountPaise,
            taxableAmountPaise = calc.taxableAmountPaise,
            gstRateBps = if (supplyType == TaxSupplyType.EXEMPT) 0 else (input.gstRateBpsOverride ?: product.gstRateBps),
            cgstAmountPaise = calc.cgstPaise,
            sgstAmountPaise = calc.sgstPaise,
            igstAmountPaise = calc.igstPaise,
            cessAmountPaise = calc.cessPaise,
            totalAmountPaise = calc.totalAmountPaise,
          )
        }
      salesDao.insertInvoiceItems(itemEntities)
      val taxEntities = buildTaxSummaryEntities(invoiceId, itemEntities, totals.invoiceDiscountPaise)
      if (taxEntities.isNotEmpty()) {
        salesDao.insertInvoiceTaxes(taxEntities)
      }

      if (newStatus == DocumentStatus.FINALIZED) {
        val additionalPayment =
          if (wasFinalized) (totals.paidAmountPaise - existing.paidAmountPaise).coerceAtLeast(0L)
          else totals.paidAmountPaise
        applyFinalizedPosting(
          invoiceId = invoiceId,
          invoiceNumber = resolvedNumber,
          invoiceDateMillis = request.invoiceDateMillis,
          customer = customer,
          customerNameFallback = request.customerNameFallback,
          lineInputs = lineInputsAndProducts,
          grandTotalPaise = totals.grandTotalPaise,
          paidAmountPaise = additionalPayment,
          paymentMethod = request.paymentMethod,
          transactionReference = request.transactionReference,
          cleanKey = "edit_${invoiceId}_$now",
          now = now,
        )
        if (totals.dueAmountPaise == 0L) {
          reminderDao.cancelPendingRemindersForInvoice(invoiceId, now)
        }
      }

      auditService.log(
        entityType = "sales_invoices",
        entityId = invoiceId,
        operationType = "UPDATE_INVOICE",
        previousValue = "${existing.invoiceNumber}:${existing.grandTotalPaise}",
        newValue = "$resolvedNumber:${totals.grandTotalPaise}",
        summary = "Updated invoice $resolvedNumber",
        timestampMillis = now,
      )
      loadCompleteInvoice(updatedEntity)
    }
  }

  override suspend fun finalizeDraftInvoice(invoiceId: Long): AppResult<SalesInvoice> {
    return databaseService.runInTransaction {
      val draft =
        salesDao.getInvoiceById(invoiceId)
          ?: throw IllegalArgumentException("Invoice not found (id=$invoiceId)")
      check(draft.status == DocumentStatus.DRAFT.name) {
        "Invoice ${draft.invoiceNumber} is not a draft"
      }
      val items = salesDao.getInvoiceItems(invoiceId)
      require(items.isNotEmpty()) { "Draft invoice has no items" }
      val now = System.currentTimeMillis()
      val customer = draft.customerId?.let { partyDao.getCustomerById(it) }
      val finalizedNumber = draft.invoiceNumber.removePrefix("DRF-")
      val updated =
        draft.copy(
          invoiceNumber = finalizedNumber,
          status = DocumentStatus.FINALIZED.name,
          updatedAt = now,
        )
      salesDao.updateInvoice(updated)

      items.forEachIndexed { index, item ->
        val prodId = item.productId ?: return@forEachIndexed
        val product = productDao.getProductById(prodId)
        if (product != null && product.trackInventory) {
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = prodId,
              movementType = StockMovementType.SALE,
              quantityMilli = item.quantityMilli,
              referenceType = "SALES_INVOICE",
              referenceId = invoiceId,
              referenceNumber = finalizedNumber,
              idempotencyKey = "finalize_${invoiceId}_stock_$index",
              movementDateMillis = draft.invoiceDate,
              notes = "Finalized draft invoice $finalizedNumber",
            )
          )
        }
      }

      if (customer != null && updated.grandTotalPaise > 0L) {
        ledgerService.postCustomerEntryInTransaction(
          CustomerLedgerRequest(
            customerId = customer.id,
            entryType = LedgerEntryType.SALE,
            direction = LedgerDirection.DEBIT,
            amountPaise = updated.grandTotalPaise,
            referenceType = "SALES_INVOICE",
            referenceId = invoiceId,
            referenceNumber = finalizedNumber,
            idempotencyKey = "finalize_${invoiceId}_ledger_sale",
            entryDateMillis = updated.invoiceDate,
            notes = "Invoice $finalizedNumber",
          )
        )
      }

      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = updated.invoiceDate,
          voucherType = "SALES",
          voucherNumber = finalizedNumber,
          partyName = customer?.customerName ?: updated.customerNameSnapshot,
          debitPaise = updated.grandTotalPaise,
          creditPaise = 0L,
          referenceType = "SALES_INVOICE",
          referenceId = invoiceId,
          createdAt = now,
        )
      )

      auditService.log(
        entityType = "sales_invoices",
        entityId = invoiceId,
        operationType = "FINALIZE_DRAFT_INVOICE",
        newValue = "$finalizedNumber:${updated.grandTotalPaise}",
        summary = "Finalized draft invoice $finalizedNumber",
        timestampMillis = now,
      )
      loadCompleteInvoice(updated)
    }
  }

  override suspend fun duplicateInvoice(
    invoiceId: Long,
    saveAsDraft: Boolean,
  ): AppResult<SalesInvoice> {
    val existing =
      when (val res = getInvoiceById(invoiceId)) {
        is AppResult.Success -> res.data ?: return AppResult.Failure(AppError.ValidationError("Invoice not found"))
        is AppResult.Failure -> return res
      }
    val validItems =
      existing.items.mapNotNull { item ->
        val prodId = item.productId ?: return@mapNotNull null
        CreateSalesInvoiceItemInput(
          productId = prodId,
          quantityMilli = item.quantityMilli,
          unitPricePaiseOverride = item.unitPricePaise,
          discountPaise = item.discountPaise,
          gstRateBpsOverride = item.gstRateBps,
        )
      }
    if (validItems.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Cannot duplicate invoice without linked products"))
    }
    return createInvoice(
      CreateSalesInvoiceRequest(
        invoiceType = existing.invoiceType,
        invoiceDateMillis = System.currentTimeMillis(),
        dueDateMillis = existing.dueDateMillis,
        customerId = existing.customerId,
        customerNameFallback = existing.customerNameSnapshot,
        items = validItems,
        invoiceDiscountPaise = existing.invoiceDiscountPaise,
        paidAmountPaise = 0L,
        paymentMethod = existing.paymentMethod,
        notes = existing.notes,
        terms = existing.terms,
        saveAsDraft = saveAsDraft,
      )
    )
  }

  private suspend fun applyFinalizedPosting(
    invoiceId: Long,
    invoiceNumber: String,
    invoiceDateMillis: Long,
    customer: com.example.data.database.entities.CustomerEntity?,
    customerNameFallback: String?,
    lineInputs: List<LineComputed>,
    grandTotalPaise: Long,
    paidAmountPaise: Long,
    paymentMethod: PaymentMethodType,
    transactionReference: String?,
    cleanKey: String?,
    now: Long,
  ) {
    lineInputs.forEachIndexed { index, (input, product, _, _) ->
      if (product.trackInventory) {
        stockService.recordMovementInTransaction(
          StockMovementRequest(
            productId = product.id,
            batchId = input.batchId,
            movementType = StockMovementType.SALE,
            quantityMilli = input.quantityMilli,
            referenceType = "SALES_INVOICE",
            referenceId = invoiceId,
            referenceNumber = invoiceNumber,
            idempotencyKey = cleanKey?.let { "$it:stock:$index" },
            movementDateMillis = invoiceDateMillis,
            notes = "Sale invoice $invoiceNumber",
          )
        )
      }
    }

    if (customer != null && grandTotalPaise > 0L) {
      ledgerService.postCustomerEntryInTransaction(
        CustomerLedgerRequest(
          customerId = customer.id,
          entryType = LedgerEntryType.SALE,
          direction = LedgerDirection.DEBIT,
          amountPaise = grandTotalPaise,
          referenceType = "SALES_INVOICE",
          referenceId = invoiceId,
          referenceNumber = invoiceNumber,
          idempotencyKey = cleanKey?.let { "$it:ledger_sale" },
          entryDateMillis = invoiceDateMillis,
          notes = "Invoice $invoiceNumber",
        )
      )
    }

    if (paidAmountPaise > 0L) {
      val paymentNumber = "PAY-$invoiceNumber-${now % 1000}"
      val paymentId =
        purchaseAndPaymentDao.insertPayment(
          PaymentEntity(
            paymentNumber = paymentNumber,
            transactionReference = transactionReference,
            paymentDate = invoiceDateMillis,
            amountPaise = paidAmountPaise,
            paymentDirection = PaymentDirection.INBOUND.name,
            paymentMethod = paymentMethod.code,
            customerId = customer?.id,
            invoiceId = invoiceId,
            idempotencyKey = cleanKey?.let { "$it:payment" },
            notes = "Payment against invoice $invoiceNumber",
            createdAt = now,
          )
        )
      purchaseAndPaymentDao.insertPaymentAllocations(
        listOf(
          PaymentAllocationEntity(
            paymentId = paymentId,
            targetType = "SALES_INVOICE",
            targetId = invoiceId,
            allocatedAmountPaise = paidAmountPaise,
            createdAt = now,
          )
        )
      )
      purchaseAndPaymentDao.insertPaymentTransaction(
        PaymentTransactionEntity(
          paymentId = paymentId,
          methodCode = paymentMethod.code,
          amountPaise = paidAmountPaise,
          referenceNumber = transactionReference,
          recordedAt = now,
        )
      )
      if (customer != null) {
        ledgerService.postCustomerEntryInTransaction(
          CustomerLedgerRequest(
            customerId = customer.id,
            entryType = LedgerEntryType.RECEIPT,
            direction = LedgerDirection.CREDIT,
            amountPaise = paidAmountPaise,
            referenceType = "PAYMENT",
            referenceId = paymentId,
            referenceNumber = paymentNumber,
            idempotencyKey = cleanKey?.let { "$it:ledger_receipt" },
            entryDateMillis = invoiceDateMillis,
            notes = "Payment received on $invoiceNumber",
          )
        )
      }
      inventoryDao.insertCashbookEntry(
        CashbookEntryEntity(
          entryDate = invoiceDateMillis,
          entryType = "SALES_RECEIPT",
          direction = "IN",
          amountPaise = paidAmountPaise,
          paymentMethod = paymentMethod.code,
          referenceType = "SALES_INVOICE",
          referenceId = invoiceId,
          referenceNumber = invoiceNumber,
          notes = "Receipt on $invoiceNumber",
          createdAt = now,
        )
      )
    }

    inventoryDao.insertDaybookEntry(
      DaybookEntryEntity(
        entryDate = invoiceDateMillis,
        voucherType = "SALES",
        voucherNumber = invoiceNumber,
        partyName = customer?.customerName ?: customerNameFallback,
        debitPaise = grandTotalPaise,
        creditPaise = 0L,
        referenceType = "SALES_INVOICE",
        referenceId = invoiceId,
        createdAt = now,
      )
    )
  }

  override suspend fun getInvoiceById(invoiceId: Long): AppResult<SalesInvoice?> {
    return runDatabaseSafely {
      val entity = salesDao.getInvoiceById(invoiceId) ?: return@runDatabaseSafely null
      loadCompleteInvoice(entity)
    }
  }

  override suspend fun searchInvoices(request: PageRequest): AppResult<PagedResult<SalesInvoice>> {
    return searchInvoicesFiltered(request)
  }

  override suspend fun searchInvoicesFiltered(
    request: PageRequest,
    status: DocumentStatus?,
    paymentStatus: PaymentStatus?,
    invoiceType: InvoiceType?,
    customerId: Long?,
  ): AppResult<PagedResult<SalesInvoice>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val rows =
        salesDao.searchInvoicesFilteredPaged(
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          statusFilter = status?.name,
          paymentStatusFilter = paymentStatus?.name,
          invoiceTypeFilter = invoiceType?.name,
          customerId = customerId,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total =
        salesDao.countInvoicesFiltered(
          query = cleanQuery,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          statusFilter = status?.name,
          paymentStatusFilter = paymentStatus?.name,
          invoiceTypeFilter = invoiceType?.name,
          customerId = customerId,
        )
      PagedResult(
        items = rows.map { it.toDomain(emptyList(), emptyList()) },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getCustomerOutstandingInvoices(customerId: Long): AppResult<List<SalesInvoice>> {
    return runDatabaseSafely {
      salesDao.getCustomerOutstandingInvoices(customerId).map { it.toDomain(emptyList(), emptyList()) }
    }
  }

  override suspend fun cancelInvoice(invoiceId: Long, reason: String): AppResult<SalesInvoice> {
    if (reason.isBlank()) {
      return AppResult.Failure(AppError.ValidationError("Cancellation reason is required"))
    }
    return databaseService.runInTransaction {
      val invoice =
        salesDao.getInvoiceById(invoiceId)
          ?: throw IllegalArgumentException("Invoice not found (id=$invoiceId)")
      check(!invoice.isCancelled) { "Invoice ${invoice.invoiceNumber} is already cancelled" }

      val now = System.currentTimeMillis()
      val items = salesDao.getInvoiceItems(invoiceId)

      if (invoice.status == DocumentStatus.FINALIZED.name) {
        items.forEachIndexed { idx, item ->
          val prodId = item.productId
          if (prodId != null) {
            val product = productDao.getProductById(prodId)
            if (product != null && product.trackInventory) {
              stockService.recordMovementInTransaction(
                StockMovementRequest(
                  productId = prodId,
                  movementType = StockMovementType.STOCK_IN,
                  quantityMilli = item.quantityMilli,
                  referenceType = "INVOICE_CANCELLATION",
                  referenceId = invoiceId,
                  referenceNumber = invoice.invoiceNumber,
                  idempotencyKey = "cancel_invoice_${invoiceId}_$idx",
                  movementDateMillis = now,
                  notes = "Stock restored on invoice cancellation: $reason",
                )
              )
            }
          }
        }

        if (invoice.customerId != null && invoice.grandTotalPaise > 0L) {
          val entry =
            ledgerService.postCustomerEntryInTransaction(
              CustomerLedgerRequest(
                customerId = invoice.customerId,
                entryType = LedgerEntryType.ADJUSTMENT,
                direction = LedgerDirection.CREDIT,
                amountPaise = invoice.grandTotalPaise,
                referenceType = "INVOICE_CANCELLATION",
                referenceId = invoiceId,
                referenceNumber = invoice.invoiceNumber,
                idempotencyKey = "cancel_invoice_ledger_$invoiceId",
                entryDateMillis = now,
                notes = "Reversal for cancelled invoice ${invoice.invoiceNumber}",
              )
            )
          if (entry.runningBalancePaise <= 0L) {
            reminderDao.cancelPendingRemindersForCustomer(invoice.customerId, now)
          }
        }
      }

      salesDao.markInvoiceCancelled(invoiceId, now, reason.trim())
      reminderDao.cancelPendingRemindersForInvoice(invoiceId, now)

      auditService.log(
        entityType = "sales_invoices",
        entityId = invoiceId,
        operationType = "CANCEL_INVOICE",
        previousValue = invoice.status,
        newValue = DocumentStatus.CANCELLED.name,
        summary = "Cancelled invoice ${invoice.invoiceNumber}: $reason",
        timestampMillis = now,
      )

      val refreshed = salesDao.getInvoiceById(invoiceId)!!
      loadCompleteInvoice(refreshed)
    }
  }

  override suspend fun createSalesReturn(request: CreateSalesReturnRequest): AppResult<SalesReturn> {
    if (request.items.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("Sales return must contain at least one item"))
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val returnNumber =
        request.returnNumber?.trim()?.takeIf { it.isNotEmpty() } ?: "SRN-$now"

      val originalInvoice = request.originalInvoiceId?.let { salesDao.getInvoiceById(it) }
      if (originalInvoice != null) {
        check(!originalInvoice.isCancelled) {
          "Cannot record return for cancelled invoice ${originalInvoice.invoiceNumber}"
        }
      }
      val resolvedCustomerId = request.customerId ?: originalInvoice?.customerId
      val originalItemsById =
        request.originalInvoiceId?.let { salesDao.getInvoiceItems(it).associateBy { item -> item.id } }
          ?: emptyMap()

      val computedItems =
        request.items.map { item ->
          require(item.quantityMilli > 0L) { "Return quantity must be greater than zero" }
          if (item.invoiceItemId != null) {
            val origLine =
              originalItemsById[item.invoiceItemId]
                ?: throw IllegalArgumentException("Original invoice item not found")
            val alreadyReturned = salesDao.getAlreadyReturnedQtyForInvoiceItem(item.invoiceItemId)
            val remaining = origLine.quantityMilli - alreadyReturned
            require(item.quantityMilli <= remaining) {
              "Return quantity exceeds remaining returnable quantity for ${origLine.productNameSnapshot}"
            }
          }
          val product =
            productDao.getProductById(item.productId)
              ?: throw IllegalArgumentException("Product not found (id=${item.productId})")
          val calc =
            financialCalculationService.calculateLine(
              LineCalculationInput(
                quantityMilli = item.quantityMilli,
                unitPricePaise = item.unitPricePaise,
                gstRateBps = item.gstRateBps,
              ),
              supplyType = TaxSupplyType.INTRA_STATE,
            )
          Triple(item, product, calc)
        }

      val subtotal = computedItems.sumOf { it.third.taxableAmountPaise }
      val taxTotal = computedItems.sumOf { it.third.totalTaxPaise }
      val total = computedItems.sumOf { it.third.totalAmountPaise }

      val entity =
        SalesReturnEntity(
          returnNumber = returnNumber,
          originalInvoiceId = request.originalInvoiceId,
          customerId = resolvedCustomerId,
          returnDate = request.returnDateMillis,
          subtotalPaise = subtotal,
          taxPaise = taxTotal,
          totalPaise = total,
          refundAmountPaise = request.refundAmountPaise,
          status = DocumentStatus.FINALIZED.name,
          reason = request.reason,
          createdAt = now,
        )

      val returnId = salesDao.insertSalesReturn(entity)
      val itemEntities =
        computedItems.map { (input, product, calc) ->
          SalesReturnItemEntity(
            salesReturnId = returnId,
            invoiceItemId = input.invoiceItemId,
            productId = product.id,
            productNameSnapshot = product.productName,
            quantityMilli = input.quantityMilli,
            unitPricePaise = input.unitPricePaise,
            taxPaise = calc.totalTaxPaise,
            totalAmountPaise = calc.totalAmountPaise,
          )
        }
      salesDao.insertSalesReturnItems(itemEntities)

      computedItems.forEachIndexed { idx, (input, product, _) ->
        if (product.trackInventory && !input.isDamaged) {
          stockService.recordMovementInTransaction(
            StockMovementRequest(
              productId = product.id,
              movementType = StockMovementType.SALES_RETURN,
              quantityMilli = input.quantityMilli,
              referenceType = "SALES_RETURN",
              referenceId = returnId,
              referenceNumber = returnNumber,
              idempotencyKey = "sales_return_${returnId}_$idx",
              movementDateMillis = request.returnDateMillis,
              notes = "Sales return $returnNumber",
            )
          )
        }
      }

      if (resolvedCustomerId != null && total > 0L) {
        val ledgerEntry =
          ledgerService.postCustomerEntryInTransaction(
            CustomerLedgerRequest(
              customerId = resolvedCustomerId,
              entryType = LedgerEntryType.SALES_RETURN,
              direction = LedgerDirection.CREDIT,
              amountPaise = total,
              referenceType = "SALES_RETURN",
              referenceId = returnId,
              referenceNumber = returnNumber,
              idempotencyKey = "sales_return_ledger_$returnId",
              entryDateMillis = request.returnDateMillis,
              notes = "Credit note $returnNumber",
            )
          )
        if (ledgerEntry.runningBalancePaise <= 0L) {
          reminderDao.cancelPendingRemindersForCustomer(resolvedCustomerId, now)
        }
      }

      if (originalInvoice != null && originalInvoice.dueAmountPaise > 0L && total > 0L) {
        val creditApplied = minOf(originalInvoice.dueAmountPaise, total)
        val newDue = (originalInvoice.dueAmountPaise - creditApplied).coerceAtLeast(0L)
        val newStatus =
          when {
            newDue == 0L -> PaymentStatus.PAID
            originalInvoice.paidAmountPaise > 0L -> PaymentStatus.PARTIAL
            else -> PaymentStatus.UNPAID
          }
        salesDao.updateInvoicePaymentTotals(
          invoiceId = originalInvoice.id,
          paidPaise = originalInvoice.paidAmountPaise,
          duePaise = newDue,
          paymentStatus = newStatus.name,
          updatedAt = now,
        )
        if (newDue == 0L) {
          reminderDao.cancelPendingRemindersForInvoice(originalInvoice.id, now)
        }
      }

      if (request.refundAmountPaise > 0L) {
        inventoryDao.insertCashbookEntry(
          CashbookEntryEntity(
            entryDate = request.returnDateMillis,
            entryType = "SALES_REFUND",
            direction = "OUT",
            amountPaise = request.refundAmountPaise,
            paymentMethod = request.refundMethod.code,
            referenceType = "SALES_RETURN",
            referenceId = returnId,
            referenceNumber = returnNumber,
            notes = "Refund for $returnNumber",
            createdAt = now,
          )
        )
      }

      inventoryDao.insertDaybookEntry(
        DaybookEntryEntity(
          entryDate = request.returnDateMillis,
          voucherType = "SALES_RETURN",
          voucherNumber = returnNumber,
          partyName = originalInvoice?.customerNameSnapshot,
          debitPaise = 0L,
          creditPaise = total,
          referenceType = "SALES_RETURN",
          referenceId = returnId,
          createdAt = now,
        )
      )

      auditService.log(
        entityType = "sales_returns",
        entityId = returnId,
        operationType = "CREATE_SALES_RETURN",
        newValue = "$returnNumber:$total",
        summary = "Recorded sales return $returnNumber",
        timestampMillis = now,
      )

      SalesReturn(
        id = returnId,
        returnNumber = returnNumber,
        originalInvoiceId = request.originalInvoiceId,
        customerId = resolvedCustomerId,
        returnDateMillis = request.returnDateMillis,
        subtotalPaise = subtotal,
        taxPaise = taxTotal,
        totalPaise = total,
        refundAmountPaise = request.refundAmountPaise,
        status = DocumentStatus.FINALIZED,
        reason = request.reason,
        items =
          itemEntities.map {
            SalesReturnItem(
              salesReturnId = returnId,
              invoiceItemId = it.invoiceItemId,
              productId = it.productId,
              productNameSnapshot = it.productNameSnapshot,
              quantityMilli = it.quantityMilli,
              unitPricePaise = it.unitPricePaise,
              taxPaise = it.taxPaise,
              totalAmountPaise = it.totalAmountPaise,
            )
          },
        createdAtMillis = now,
      )
    }
  }

  override suspend fun getSalesReturnById(returnId: Long): AppResult<SalesReturn?> {
    return runDatabaseSafely {
      val sr = salesDao.getSalesReturnById(returnId) ?: return@runDatabaseSafely null
      val items =
        salesDao.getSalesReturnItems(returnId).map {
          SalesReturnItem(
            id = it.id,
            salesReturnId = it.salesReturnId,
            invoiceItemId = it.invoiceItemId,
            productId = it.productId,
            productNameSnapshot = it.productNameSnapshot,
            quantityMilli = it.quantityMilli,
            unitPricePaise = it.unitPricePaise,
            taxPaise = it.taxPaise,
            totalAmountPaise = it.totalAmountPaise,
          )
        }
      SalesReturn(
        id = sr.id,
        returnNumber = sr.returnNumber,
        originalInvoiceId = sr.originalInvoiceId,
        customerId = sr.customerId,
        returnDateMillis = sr.returnDate,
        subtotalPaise = sr.subtotalPaise,
        taxPaise = sr.taxPaise,
        totalPaise = sr.totalPaise,
        refundAmountPaise = sr.refundAmountPaise,
        status = DocumentStatus.valueOf(sr.status),
        reason = sr.reason,
        items = items,
        createdAtMillis = sr.createdAt,
      )
    }
  }

  override suspend fun searchSalesReturns(request: PageRequest): AppResult<PagedResult<SalesReturn>> {
    return runDatabaseSafely {
      val clean = request.query.trim()
      val rows =
        salesDao.searchSalesReturnsPaged(
          query = clean,
          fromDate = request.fromDateMillis,
          toDate = request.toDateMillis,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total = salesDao.countSalesReturns(clean, request.fromDateMillis, request.toDateMillis)
      PagedResult(
        items =
          rows.map { sr ->
            SalesReturn(
              id = sr.id,
              returnNumber = sr.returnNumber,
              originalInvoiceId = sr.originalInvoiceId,
              customerId = sr.customerId,
              returnDateMillis = sr.returnDate,
              subtotalPaise = sr.subtotalPaise,
              taxPaise = sr.taxPaise,
              totalPaise = sr.totalPaise,
              refundAmountPaise = sr.refundAmountPaise,
              status = DocumentStatus.valueOf(sr.status),
              reason = sr.reason,
              createdAtMillis = sr.createdAt,
            )
          },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun getAlreadyReturnedQtyForInvoiceItem(invoiceItemId: Long): AppResult<Long> {
    return runDatabaseSafely {
      salesDao.getAlreadyReturnedQtyForInvoiceItem(invoiceItemId)
    }
  }

  private fun buildTaxSummaryEntities(
    invoiceId: Long,
    items: List<SalesInvoiceItemEntity>,
    invoiceDiscountPaise: Long,
  ): List<SalesInvoiceTaxEntity> {
    val rawTaxable = items.sumOf { it.taxableAmountPaise }
    val scaleRatio =
      if (invoiceDiscountPaise > 0L && rawTaxable > 0L) {
        BigDecimal.valueOf(rawTaxable - invoiceDiscountPaise)
          .divide(BigDecimal.valueOf(rawTaxable), 10, RoundingMode.HALF_UP)
      } else {
        null
      }

    return items
      .groupBy { it.gstRateBps }
      .map { (rateBps, bucket) ->
        val rawBucketTaxable = bucket.sumOf { it.taxableAmountPaise }
        val rawBucketCgst = bucket.sumOf { it.cgstAmountPaise }
        val rawBucketSgst = bucket.sumOf { it.sgstAmountPaise }
        val rawBucketIgst = bucket.sumOf { it.igstAmountPaise }
        val rawBucketCess = bucket.sumOf { it.cessAmountPaise }

        val taxable = scaleRatio?.let { BigDecimal.valueOf(rawBucketTaxable).multiply(it).setScale(0, RoundingMode.HALF_UP).longValueExact() } ?: rawBucketTaxable
        val cgst = scaleRatio?.let { BigDecimal.valueOf(rawBucketCgst).multiply(it).setScale(0, RoundingMode.HALF_UP).longValueExact() } ?: rawBucketCgst
        val sgst = scaleRatio?.let { BigDecimal.valueOf(rawBucketSgst).multiply(it).setScale(0, RoundingMode.HALF_UP).longValueExact() } ?: rawBucketSgst
        val igst = scaleRatio?.let { BigDecimal.valueOf(rawBucketIgst).multiply(it).setScale(0, RoundingMode.HALF_UP).longValueExact() } ?: rawBucketIgst
        val cess = scaleRatio?.let { BigDecimal.valueOf(rawBucketCess).multiply(it).setScale(0, RoundingMode.HALF_UP).longValueExact() } ?: rawBucketCess

        SalesInvoiceTaxEntity(
          invoiceId = invoiceId,
          gstRateBps = rateBps,
          taxableAmountPaise = taxable,
          cgstAmountPaise = cgst,
          sgstAmountPaise = sgst,
          igstAmountPaise = igst,
          cessAmountPaise = cess,
          totalTaxPaise = cgst + sgst + igst + cess,
        )
      }
  }

  private suspend fun loadCompleteInvoice(entity: SalesInvoiceEntity): SalesInvoice {
    val items =
      salesDao.getInvoiceItems(entity.id).map {
        SalesInvoiceItem(
          id = it.id,
          invoiceId = it.invoiceId,
          productId = it.productId,
          productNameSnapshot = it.productNameSnapshot,
          skuSnapshot = it.skuSnapshot,
          hsnSnapshot = it.hsnSnapshot,
          unitSnapshot = it.unitSnapshot,
          quantityMilli = it.quantityMilli,
          unitPricePaise = it.unitPricePaise,
          discountPaise = it.discountPaise,
          taxableAmountPaise = it.taxableAmountPaise,
          gstRateBps = it.gstRateBps,
          cgstAmountPaise = it.cgstAmountPaise,
          sgstAmountPaise = it.sgstAmountPaise,
          igstAmountPaise = it.igstAmountPaise,
          cessAmountPaise = it.cessAmountPaise,
          totalAmountPaise = it.totalAmountPaise,
        )
      }
    val taxes =
      salesDao.getInvoiceTaxes(entity.id).map {
        SalesInvoiceTax(
          id = it.id,
          invoiceId = it.invoiceId,
          gstRateBps = it.gstRateBps,
          taxableAmountPaise = it.taxableAmountPaise,
          cgstAmountPaise = it.cgstAmountPaise,
          sgstAmountPaise = it.sgstAmountPaise,
          igstAmountPaise = it.igstAmountPaise,
          cessAmountPaise = it.cessAmountPaise,
          totalTaxPaise = it.totalTaxPaise,
        )
      }
    return entity.toDomain(items, taxes)
  }

  private fun SalesInvoiceEntity.toDomain(
    items: List<SalesInvoiceItem>,
    taxes: List<SalesInvoiceTax>,
  ): SalesInvoice {
    return SalesInvoice(
      id = id,
      invoiceNumber = invoiceNumber,
      invoiceType = InvoiceType.valueOf(invoiceType),
      invoiceDateMillis = invoiceDate,
      dueDateMillis = dueDate,
      customerId = customerId,
      customerNameSnapshot = customerNameSnapshot,
      customerPhoneSnapshot = customerPhoneSnapshot,
      customerGstinSnapshot = customerGstinSnapshot,
      customerAddressSnapshot = customerAddressSnapshot,
      subtotalPaise = subtotalPaise,
      itemDiscountPaise = itemDiscountPaise,
      invoiceDiscountPaise = invoiceDiscountPaise,
      taxableAmountPaise = taxableAmountPaise,
      cgstAmountPaise = cgstAmountPaise,
      sgstAmountPaise = sgstAmountPaise,
      igstAmountPaise = igstAmountPaise,
      cessAmountPaise = cessAmountPaise,
      roundOffPaise = roundOffPaise,
      grandTotalPaise = grandTotalPaise,
      paidAmountPaise = paidAmountPaise,
      dueAmountPaise = dueAmountPaise,
      paymentStatus = PaymentStatus.valueOf(paymentStatus),
      paymentMethod = PaymentMethodType.fromCode(paymentMethod),
      notes = notes,
      terms = terms,
      status = DocumentStatus.valueOf(status),
      isCancelled = isCancelled,
      cancelledAtMillis = cancelledAt,
      cancellationReason = cancellationReason,
      idempotencyKey = idempotencyKey,
      items = items,
      taxes = taxes,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )
  }

  private data class LineComputed(
    val input: CreateSalesInvoiceItemInput,
    val product: com.example.data.database.entities.ProductEntity,
    val unitShort: String?,
    val calc: com.example.core.finance.LineCalculationResult,
  )
}
