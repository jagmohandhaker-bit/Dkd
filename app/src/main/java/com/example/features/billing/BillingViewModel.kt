package com.example.features.billing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.finance.FinancialCalculationService
import com.example.core.finance.InvoiceTotalsResult
import com.example.core.finance.LineCalculationInput
import com.example.core.finance.TaxCalculationService
import com.example.core.finance.TaxSupplyType
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.PageRequest
import com.example.domain.models.BusinessProfile
import com.example.domain.models.BusinessSettings
import com.example.domain.models.BusinessTaxSettings
import com.example.domain.models.Customer
import com.example.domain.models.DocumentStatus
import com.example.domain.models.InvoiceSettings
import com.example.domain.models.InvoiceType
import com.example.domain.models.Payment
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentStatus
import com.example.domain.models.Product
import com.example.domain.models.SalesInvoice
import com.example.domain.models.SalesReturn
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.CreateSalesInvoiceItemInput
import com.example.domain.repositories.CreateSalesInvoiceRequest
import com.example.domain.repositories.CreateSalesReturnItemInput
import com.example.domain.repositories.CreateSalesReturnRequest
import com.example.domain.repositories.CustomerRepository
import com.example.domain.repositories.InvoiceRepository
import com.example.domain.repositories.PaymentAllocationInput
import com.example.domain.repositories.PaymentRepository
import com.example.domain.repositories.ProductRepository
import com.example.domain.repositories.RecordPaymentRequest
import com.example.domain.repositories.SettingsRepository
import com.example.domain.repositories.UdhaarAndReminderRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class BillingCartLine(
  val product: Product,
  val quantityMilli: Long = 1000L,
  val unitPricePaise: Long = product.sellingPricePaise,
  val discountPaise: Long = 0L,
  val gstRateBps: Int = product.gstRateBps,
  val cessRateBps: Int = 0,
  val isTaxInclusive: Boolean = product.isTaxInclusive,
  val lineTotalPaise: Long = 0L,
  val lineTaxPaise: Long = 0L,
)

data class BillingUiState(
  val isLoading: Boolean = false,
  val editingInvoiceId: Long? = null,
  val invoiceType: InvoiceType = InvoiceType.TAX_INVOICE,
  val customInvoiceNumber: String = "",
  val selectedCustomer: Customer? = null,
  val walkInName: String = "",
  val cartLines: List<BillingCartLine> = emptyList(),
  val invoiceDiscountPaise: Long = 0L,
  val paidAmountPaise: Long = 0L,
  val paidManuallyEdited: Boolean = false,
  val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
  val transactionRef: String = "",
  val dueDaysFromNow: Int = 7,
  val notes: String = "",
  val totals: InvoiceTotalsResult? = null,
  val creditLimitWarning: String? = null,
  val productsCatalog: List<Product> = emptyList(),
  val customersCatalog: List<Customer> = emptyList(),
  val invoices: List<SalesInvoice> = emptyList(),
  val salesReturns: List<SalesReturn> = emptyList(),
  val selectedInvoice: SalesInvoice? = null,
  val invoicePayments: List<Payment> = emptyList(),
  val returnedQtyByItemId: Map<Long, Long> = emptyMap(),
  val businessProfile: BusinessProfile? = null,
  val taxSettings: BusinessTaxSettings? = null,
  val invoiceSettings: InvoiceSettings? = null,
  val businessSettings: BusinessSettings? = null,
  val appSettings: Map<String, String> = emptyMap(),
  val errorMessage: String? = null,
  val statusMessage: String? = null,
)

class BillingViewModel(
  private val invoiceRepository: InvoiceRepository,
  private val productRepository: ProductRepository,
  private val customerRepository: CustomerRepository,
  private val paymentRepository: PaymentRepository,
  private val businessProfileRepository: BusinessProfileRepository,
  private val settingsRepository: SettingsRepository,
  private val udhaarAndReminderRepository: UdhaarAndReminderRepository,
  private val financialCalculationService: FinancialCalculationService,
  private val taxCalculationService: TaxCalculationService,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BillingUiState())
  val uiState: StateFlow<BillingUiState> = _uiState.asStateFlow()

  init {
    refreshCatalogsAndConfig()
  }

  fun refreshCatalogsAndConfig() {
    viewModelScope.launch {
      val prods = (productRepository.getAllProducts(false) as? AppResult.Success)?.data.orEmpty()
      val custs = (customerRepository.getAllCustomers() as? AppResult.Success)?.data.orEmpty()
      val biz = (businessProfileRepository.getProfileOnce() as? AppResult.Success)?.data
      val tax = (settingsRepository.getBusinessTaxSettings() as? AppResult.Success)?.data
      val invSet = (settingsRepository.getInvoiceSettings() as? AppResult.Success)?.data
      val bizSet = (settingsRepository.getBusinessSettings() as? AppResult.Success)?.data
      val appSet = (settingsRepository.getAllAppSettings() as? AppResult.Success)?.data.orEmpty()

      val defaultDueDays = appSet["inv.default_due_days"]?.toIntOrNull() ?: 7
      val defaultType =
        runCatching { InvoiceType.valueOf(appSet["inv.default_type"] ?: "TAX_INVOICE") }
          .getOrDefault(if (tax?.isGstRegistered == false) InvoiceType.RETAIL_RECEIPT else InvoiceType.TAX_INVOICE)
      val defaultMethod = PaymentMethodType.fromCode(appSet["pay.default_method"])

      _uiState.update { state ->
        val nextState =
          if (state.cartLines.isEmpty() && state.editingInvoiceId == null) {
            state.copy(
              invoiceType = defaultType,
              paymentMethod = defaultMethod,
              dueDaysFromNow = defaultDueDays,
            )
          } else state
        nextState.copy(
          productsCatalog = prods.filter { it.isActive },
          customersCatalog = custs.filter { !it.isDeleted },
          businessProfile = biz,
          taxSettings = tax,
          invoiceSettings = invSet,
          businessSettings = bizSet,
          appSettings = appSet,
        )
      }
      recalculateTotals()
    }
  }

  fun setInvoiceType(type: InvoiceType) {
    _uiState.update { it.copy(invoiceType = type) }
    recalculateTotals()
  }

  fun selectCustomer(customer: Customer?) {
    _uiState.update { it.copy(selectedCustomer = customer) }
    recalculateTotals()
  }

  fun setWalkInName(name: String) {
    _uiState.update { it.copy(walkInName = name) }
  }

  fun setCustomInvoiceNumber(num: String) {
    _uiState.update { it.copy(customInvoiceNumber = num) }
  }

  fun addProductToCart(product: Product) {
    _uiState.update { state ->
      val idx = state.cartLines.indexOfFirst { it.product.id == product.id }
      val updatedLines =
        if (idx >= 0) {
          state.cartLines.mapIndexed { i, line ->
            if (i == idx) line.copy(quantityMilli = line.quantityMilli + 1000L) else line
          }
        } else {
          state.cartLines + BillingCartLine(product = product)
        }
      state.copy(cartLines = updatedLines, errorMessage = null)
    }
    recalculateTotals()
  }

  fun addProductByBarcode(code: String) {
    viewModelScope.launch {
      when (val res = productRepository.findByBarcode(code.trim())) {
        is AppResult.Success -> {
          val prod = res.data
          if (prod != null) {
            addProductToCart(prod)
            _uiState.update { it.copy(statusMessage = "Added ${prod.productName}") }
          } else {
            _uiState.update { it.copy(errorMessage = "No product found for barcode: $code") }
          }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun updateCartLine(
    index: Int,
    quantityMilli: Long? = null,
    unitPricePaise: Long? = null,
    discountPaise: Long? = null,
    gstRateBps: Int? = null,
    cessRateBps: Int? = null,
    isTaxInclusive: Boolean? = null,
  ) {
    _uiState.update { state ->
      val updated =
        state.cartLines.mapIndexed { i, line ->
          if (i != index) line
          else
            line.copy(
              quantityMilli = (quantityMilli ?: line.quantityMilli).coerceAtLeast(1L),
              unitPricePaise = (unitPricePaise ?: line.unitPricePaise).coerceAtLeast(0L),
              discountPaise = (discountPaise ?: line.discountPaise).coerceAtLeast(0L),
              gstRateBps = (gstRateBps ?: line.gstRateBps).coerceAtLeast(0),
              cessRateBps = (cessRateBps ?: line.cessRateBps).coerceAtLeast(0),
              isTaxInclusive = isTaxInclusive ?: line.isTaxInclusive,
            )
        }
      state.copy(cartLines = updated)
    }
    recalculateTotals()
  }

  fun removeCartLine(index: Int) {
    _uiState.update { state ->
      state.copy(cartLines = state.cartLines.filterIndexed { i, _ -> i != index })
    }
    recalculateTotals()
  }

  fun setInvoiceDiscount(paise: Long) {
    _uiState.update { it.copy(invoiceDiscountPaise = paise.coerceAtLeast(0L)) }
    recalculateTotals()
  }

  fun setPaymentMethod(method: PaymentMethodType) {
    _uiState.update { state ->
      val paid =
        if (!state.paidManuallyEdited) {
          if (method == PaymentMethodType.CREDIT) 0L else state.totals?.grandTotalPaise ?: 0L
        } else state.paidAmountPaise
      state.copy(paymentMethod = method, paidAmountPaise = paid)
    }
    recalculateTotals()
  }

  fun setPaidAmount(paise: Long, manual: Boolean = true) {
    _uiState.update { it.copy(paidAmountPaise = paise.coerceAtLeast(0L), paidManuallyEdited = manual) }
    recalculateTotals()
  }

  fun setTransactionRef(ref: String) {
    _uiState.update { it.copy(transactionRef = ref) }
  }

  fun setDueDays(days: Int) {
    _uiState.update { it.copy(dueDaysFromNow = days.coerceAtLeast(0)) }
  }

  fun setNotes(notes: String) {
    _uiState.update { it.copy(notes = notes) }
  }

  private fun recalculateTotals() {
    _uiState.update { state ->
      if (state.cartLines.isEmpty()) {
        return@update state.copy(totals = null, creditLimitWarning = null)
      }
      val isGstBill = state.invoiceType == InvoiceType.TAX_INVOICE
      val supplyType =
        if (!isGstBill) TaxSupplyType.EXEMPT
        else
          taxCalculationService.determineSupplyType(
            businessGstinOrStateCode = state.taxSettings?.gstin ?: state.taxSettings?.stateCode,
            partyGstinOrStateCode = state.selectedCustomer?.gstin ?: state.selectedCustomer?.state,
            isGstRegistered = state.taxSettings?.isGstRegistered ?: (state.businessProfile?.isGstRegistered == true),
          )

      val computedLines = mutableListOf<BillingCartLine>()
      val lineResults =
        state.cartLines.mapNotNull { line ->
          runCatching {
            val res =
              financialCalculationService.calculateLine(
                LineCalculationInput(
                  quantityMilli = line.quantityMilli,
                  unitPricePaise = line.unitPricePaise,
                  discountPaise = line.discountPaise.coerceAtMost((line.quantityMilli * line.unitPricePaise) / 1000L),
                  gstRateBps = if (isGstBill) line.gstRateBps else 0,
                  cessRateBps = if (isGstBill) line.cessRateBps else 0,
                  isTaxInclusive = line.isTaxInclusive,
                ),
                supplyType = supplyType,
              )
            computedLines += line.copy(lineTotalPaise = res.totalAmountPaise, lineTaxPaise = res.totalTaxPaise)
            res
          }.getOrNull()
        }

      if (lineResults.isEmpty()) return@update state
      val preTotals =
        runCatching {
          val maxDisc = lineResults.sumOf { it.taxableAmountPaise }
          val effDisc = state.invoiceDiscountPaise.coerceAtMost(maxDisc)
          val initialPaid =
            if (!state.paidManuallyEdited) {
              if (state.paymentMethod == PaymentMethodType.CREDIT) 0L else Long.MAX_VALUE
            } else state.paidAmountPaise
          val tmp =
            financialCalculationService.calculateInvoiceTotals(
              lines = lineResults,
              invoiceDiscountPaise = effDisc,
              paidAmountPaise = if (initialPaid == Long.MAX_VALUE) 0L else initialPaid,
              enableRoundOff = state.businessSettings?.enableRoundOff ?: true,
            )
          if (initialPaid == Long.MAX_VALUE) {
            tmp.copy(paidAmountPaise = tmp.grandTotalPaise, dueAmountPaise = 0L, paymentStatus = PaymentStatus.PAID)
          } else tmp
        }.getOrNull()

      val cust = state.selectedCustomer
      val warning =
        if (cust != null && cust.creditLimitPaise > 0L && preTotals != null) {
          val projected = cust.currentBalancePaise + preTotals.dueAmountPaise
          if (projected > cust.creditLimitPaise) {
            "Credit limit (${com.example.core.utils.MoneyFormatter.formatPaise(cust.creditLimitPaise)}) will be exceeded!"
          } else null
        } else null

      state.copy(
        cartLines = computedLines,
        totals = preTotals,
        paidAmountPaise = preTotals?.paidAmountPaise ?: state.paidAmountPaise,
        creditLimitWarning = warning,
      )
    }
  }

  fun submitInvoice(saveAsDraft: Boolean, onSuccess: (Long) -> Unit) {
    val state = _uiState.value
    if (state.cartLines.isEmpty()) {
      _uiState.update { it.copy(errorMessage = "Add at least one item to create a bill") }
      return
    }
    val blockOverLimit = state.appSettings["pay.block_over_limit"] == "true"
    if (blockOverLimit && state.creditLimitWarning != null && !saveAsDraft) {
      _uiState.update { it.copy(errorMessage = state.creditLimitWarning) }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val now = System.currentTimeMillis()
      val dueMillis =
        if ((state.totals?.dueAmountPaise ?: 0L) > 0L) DateTimeHelper.addDaysIst(now, state.dueDaysFromNow)
        else null
      val req =
        CreateSalesInvoiceRequest(
          invoiceNumber = state.customInvoiceNumber.trim().takeIf { it.isNotEmpty() },
          invoiceType = state.invoiceType,
          invoiceDateMillis = now,
          dueDateMillis = dueMillis,
          customerId = state.selectedCustomer?.id,
          customerNameFallback = state.walkInName.trim().takeIf { it.isNotEmpty() },
          items =
            state.cartLines.map { line ->
              CreateSalesInvoiceItemInput(
                productId = line.product.id,
                quantityMilli = line.quantityMilli,
                unitPricePaiseOverride = line.unitPricePaise,
                discountPaise = line.discountPaise,
                gstRateBpsOverride = if (state.invoiceType == InvoiceType.TAX_INVOICE) line.gstRateBps else 0,
                cessRateBps = if (state.invoiceType == InvoiceType.TAX_INVOICE) line.cessRateBps else 0,
                isTaxInclusive = line.isTaxInclusive,
              )
            },
          invoiceDiscountPaise = state.invoiceDiscountPaise,
          paidAmountPaise = if (saveAsDraft) 0L else state.paidAmountPaise,
          paymentMethod = state.paymentMethod,
          transactionReference = state.transactionRef.trim().takeIf { it.isNotEmpty() },
          notes = state.notes.trim().takeIf { it.isNotEmpty() },
          saveAsDraft = saveAsDraft,
        )

      val res =
        if (state.editingInvoiceId != null && state.editingInvoiceId > 0L) {
          invoiceRepository.updateInvoice(state.editingInvoiceId, req)
        } else {
          invoiceRepository.createInvoice(req)
        }

      when (res) {
        is AppResult.Success -> {
          val inv = res.data
          val autoSched = state.appSettings["pay.auto_schedule_udhaar"] != "false"
          if (!saveAsDraft && inv.dueAmountPaise > 0L && inv.customerId != null && autoSched) {
            udhaarAndReminderRepository.generateConfiguredFollowUpSchedule(
              customerId = inv.customerId,
              invoiceId = inv.id,
              baseDueDateMillis = inv.dueDateMillis ?: now,
            )
          }
          clearCart()
          _uiState.update { it.copy(isLoading = false, statusMessage = "${inv.invoiceNumber} saved") }
          onSuccess(inv.id)
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(isLoading = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun clearCart() {
    _uiState.update {
      it.copy(
        editingInvoiceId = null,
        customInvoiceNumber = "",
        selectedCustomer = null,
        walkInName = "",
        cartLines = emptyList(),
        invoiceDiscountPaise = 0L,
        paidAmountPaise = 0L,
        paidManuallyEdited = false,
        transactionRef = "",
        notes = "",
        totals = null,
        creditLimitWarning = null,
      )
    }
  }

  fun loadInvoiceForEdit(invoiceId: Long) {
    viewModelScope.launch {
      val invRes = invoiceRepository.getInvoiceById(invoiceId)
      val inv = (invRes as? AppResult.Success)?.data ?: return@launch
      val prods = _uiState.value.productsCatalog.ifEmpty {
        (productRepository.getAllProducts(true) as? AppResult.Success)?.data.orEmpty()
      }
      val prodMap = prods.associateBy { it.id }
      val cust = inv.customerId?.let { (customerRepository.getCustomerById(it) as? AppResult.Success)?.data }
      val lines =
        inv.items.mapNotNull { item ->
          val p = item.productId?.let { prodMap[it] } ?: return@mapNotNull null
          BillingCartLine(
            product = p,
            quantityMilli = item.quantityMilli,
            unitPricePaise = item.unitPricePaise,
            discountPaise = item.discountPaise,
            gstRateBps = item.gstRateBps,
            isTaxInclusive = false,
          )
        }
      _uiState.update {
        it.copy(
          editingInvoiceId = inv.id,
          invoiceType = inv.invoiceType,
          customInvoiceNumber = inv.invoiceNumber,
          selectedCustomer = cust,
          walkInName = inv.customerNameSnapshot.orEmpty(),
          cartLines = lines,
          invoiceDiscountPaise = inv.invoiceDiscountPaise,
          paidAmountPaise = inv.paidAmountPaise,
          paidManuallyEdited = true,
          paymentMethod = inv.paymentMethod,
          notes = inv.notes.orEmpty(),
        )
      }
      recalculateTotals()
    }
  }

  fun loadInvoices(
    query: String = "",
    status: DocumentStatus? = null,
    paymentStatus: PaymentStatus? = null,
  ) {
    viewModelScope.launch {
      when (
        val res =
          invoiceRepository.searchInvoicesFiltered(
            request = PageRequest(query = query, pageSize = 150),
            status = status,
            paymentStatus = paymentStatus,
          )
      ) {
        is AppResult.Success -> _uiState.update { it.copy(invoices = res.data.items) }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun loadInvoiceDetail(invoiceId: Long) {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true, errorMessage = null) }
      val invRes = invoiceRepository.getInvoiceById(invoiceId)
      val inv = (invRes as? AppResult.Success)?.data
      val pays =
        if (inv != null) {
          (paymentRepository.getPaymentsForInvoice(inv.id) as? AppResult.Success)?.data.orEmpty()
        } else emptyList()
      val returnedMap = mutableMapOf<Long, Long>()
      inv?.items?.forEach { item ->
        val retRes = invoiceRepository.getAlreadyReturnedQtyForInvoiceItem(item.id)
        returnedMap[item.id] = (retRes as? AppResult.Success)?.data ?: 0L
      }
      _uiState.update {
        it.copy(
          isLoading = false,
          selectedInvoice = inv,
          invoicePayments = pays,
          returnedQtyByItemId = returnedMap,
        )
      }
    }
  }

  fun finalizeDraft(invoiceId: Long) {
    viewModelScope.launch {
      when (val res = invoiceRepository.finalizeDraftInvoice(invoiceId)) {
        is AppResult.Success -> {
          loadInvoiceDetail(invoiceId)
          loadInvoices()
          _uiState.update { it.copy(statusMessage = "Invoice finalized") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun duplicateInvoice(invoiceId: Long, onDuplicated: (Long) -> Unit) {
    viewModelScope.launch {
      when (val res = invoiceRepository.duplicateInvoice(invoiceId, saveAsDraft = true)) {
        is AppResult.Success -> {
          _uiState.update { it.copy(statusMessage = "Duplicated as draft ${res.data.invoiceNumber}") }
          onDuplicated(res.data.id)
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun cancelInvoice(invoiceId: Long, reason: String) {
    viewModelScope.launch {
      when (val res = invoiceRepository.cancelInvoice(invoiceId, reason)) {
        is AppResult.Success -> {
          loadInvoiceDetail(invoiceId)
          loadInvoices()
          _uiState.update { it.copy(statusMessage = "Invoice cancelled and stock/ledger reversed") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun collectPaymentForInvoice(
    invoice: SalesInvoice,
    amountPaise: Long,
    method: PaymentMethodType,
    reference: String?,
  ) {
    viewModelScope.launch {
      when (
        val res =
          paymentRepository.recordPayment(
            RecordPaymentRequest(
              amountPaise = amountPaise,
              paymentDirection = PaymentDirection.INBOUND,
              paymentMethod = method,
              customerId = invoice.customerId,
              transactionReference = reference?.takeIf { it.isNotBlank() },
              allocations =
                listOf(
                  PaymentAllocationInput(
                    targetType = "SALES_INVOICE",
                    targetId = invoice.id,
                    allocatedAmountPaise = amountPaise,
                  )
                ),
            )
          )
      ) {
        is AppResult.Success -> {
          loadInvoiceDetail(invoice.id)
          _uiState.update { it.copy(statusMessage = "Payment recorded (${res.data.paymentNumber})") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun createSalesReturn(
    invoice: SalesInvoice,
    items: List<CreateSalesReturnItemInput>,
    refundPaise: Long,
    refundMethod: PaymentMethodType,
    reason: String?,
    onCreated: () -> Unit,
  ) {
    viewModelScope.launch {
      when (
        val res =
          invoiceRepository.createSalesReturn(
            CreateSalesReturnRequest(
              originalInvoiceId = invoice.id,
              customerId = invoice.customerId,
              items = items,
              refundAmountPaise = refundPaise,
              refundMethod = refundMethod,
              reason = reason,
            )
          )
      ) {
        is AppResult.Success -> {
          loadInvoiceDetail(invoice.id)
          _uiState.update { it.copy(statusMessage = "Sales return ${res.data.returnNumber} recorded") }
          onCreated()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun loadSalesReturns(query: String = "") {
    viewModelScope.launch {
      val res = invoiceRepository.searchSalesReturns(PageRequest(query = query, pageSize = 100))
      if (res is AppResult.Success) {
        _uiState.update { it.copy(salesReturns = res.data.items) }
      }
    }
  }

  fun clearMessages() {
    _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
  }

  class Factory(
    private val invoiceRepository: InvoiceRepository,
    private val productRepository: ProductRepository,
    private val customerRepository: CustomerRepository,
    private val paymentRepository: PaymentRepository,
    private val businessProfileRepository: BusinessProfileRepository,
    private val settingsRepository: SettingsRepository,
    private val udhaarAndReminderRepository: UdhaarAndReminderRepository,
    private val financialCalculationService: FinancialCalculationService,
    private val taxCalculationService: TaxCalculationService,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return BillingViewModel(
        invoiceRepository,
        productRepository,
        customerRepository,
        paymentRepository,
        businessProfileRepository,
        settingsRepository,
        udhaarAndReminderRepository,
        financialCalculationService,
        taxCalculationService,
      ) as T
    }
  }
}
