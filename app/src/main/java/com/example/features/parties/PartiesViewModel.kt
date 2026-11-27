package com.example.features.parties

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.domain.models.Customer
import com.example.domain.models.CustomerLedgerEntry
import com.example.domain.models.LedgerDirection
import com.example.domain.models.Payment
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PurchaseInvoice
import com.example.domain.models.SalesInvoice
import com.example.domain.models.Supplier
import com.example.domain.models.SupplierLedgerEntry
import com.example.domain.repositories.CustomerRepository
import com.example.domain.repositories.InvoiceRepository
import com.example.domain.repositories.LedgerRepository
import com.example.domain.repositories.PaymentRepository
import com.example.domain.repositories.PurchaseRepository
import com.example.domain.repositories.RecordPaymentRequest
import com.example.domain.repositories.SupplierRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PartiesUiState(
  val isLoading: Boolean = false,
  val customers: List<Customer> = emptyList(),
  val suppliers: List<Supplier> = emptyList(),
  val query: String = "",
  val selectedCustomer: Customer? = null,
  val customerOutstandingInvoices: List<SalesInvoice> = emptyList(),
  val customerAllInvoices: List<SalesInvoice> = emptyList(),
  val customerPayments: List<Payment> = emptyList(),
  val customerLedger: List<CustomerLedgerEntry> = emptyList(),
  val customerTotalPurchasesPaise: Long = 0L,
  val customerTotalPaidPaise: Long = 0L,
  val customerOverduePaise: Long = 0L,
  val customerLastPaymentDateMillis: Long? = null,
  val customerNextDueDateMillis: Long? = null,
  val selectedSupplier: Supplier? = null,
  val supplierPendingPurchases: List<PurchaseInvoice> = emptyList(),
  val supplierPayments: List<Payment> = emptyList(),
  val supplierLedger: List<SupplierLedgerEntry> = emptyList(),
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class PartiesViewModel(
  private val customerRepository: CustomerRepository,
  private val supplierRepository: SupplierRepository,
  private val ledgerRepository: LedgerRepository,
  private val invoiceRepository: InvoiceRepository,
  private val purchaseRepository: PurchaseRepository,
  private val paymentRepository: PaymentRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(PartiesUiState())
  val uiState: StateFlow<PartiesUiState> = _uiState.asStateFlow()

  init {
    refreshAll()
  }

  fun setQuery(q: String) {
    _uiState.update { it.copy(query = q) }
    refreshAll()
  }

  fun refreshAll() {
    val q = _uiState.value.query
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      val cRes = customerRepository.searchCustomers(PageRequest(query = q, pageSize = 150))
      val sRes = supplierRepository.searchSuppliers(PageRequest(query = q, pageSize = 150))
      _uiState.update {
        it.copy(
          isLoading = false,
          customers = (cRes as? AppResult.Success)?.data?.items.orEmpty(),
          suppliers = (sRes as? AppResult.Success)?.data?.items.orEmpty(),
        )
      }
    }
  }

  fun saveCustomer(existingId: Long?, customer: Customer, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      val res =
        if (existingId == null || existingId == 0L) customerRepository.createCustomer(customer)
        else customerRepository.updateCustomer(customer.copy(id = existingId))
      when (res) {
        is AppResult.Success -> {
          refreshAll()
          if (existingId != null && existingId > 0L) loadCustomerDetail(existingId)
          _uiState.update { it.copy(statusMessage = "Customer saved", errorMessage = null) }
          onDone()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun deleteCustomer(customerId: Long, reason: String?, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      when (val res = customerRepository.deleteCustomer(customerId, reason)) {
        is AppResult.Success -> {
          refreshAll()
          _uiState.update { it.copy(statusMessage = "Customer deleted") }
          onDone()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun saveSupplier(existingId: Long?, supplier: Supplier, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      val res =
        if (existingId == null || existingId == 0L) supplierRepository.createSupplier(supplier)
        else supplierRepository.updateSupplier(supplier.copy(id = existingId))
      when (res) {
        is AppResult.Success -> {
          refreshAll()
          if (existingId != null && existingId > 0L) loadSupplierDetail(existingId)
          _uiState.update { it.copy(statusMessage = "Supplier saved", errorMessage = null) }
          onDone()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun deleteSupplier(supplierId: Long, reason: String?, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      when (val res = supplierRepository.deleteSupplier(supplierId, reason)) {
        is AppResult.Success -> {
          refreshAll()
          _uiState.update { it.copy(statusMessage = "Supplier deleted") }
          onDone()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun loadCustomerDetail(customerId: Long) {
    viewModelScope.launch {
      val cust = (customerRepository.getCustomerById(customerId) as? AppResult.Success)?.data
      val outInvs = (invoiceRepository.getCustomerOutstandingInvoices(customerId) as? AppResult.Success)?.data.orEmpty()
      val allInvs =
        (invoiceRepository.searchInvoicesFiltered(PageRequest(pageSize = 200), customerId = customerId) as? AppResult.Success)
          ?.data?.items.orEmpty()
          .filter { !it.isCancelled }
      val pays = (paymentRepository.getPaymentsForCustomer(customerId) as? AppResult.Success)?.data.orEmpty()
      val ledger = (ledgerRepository.getCustomerLedger(customerId, PageRequest(pageSize = 100)) as? AppResult.Success)?.data?.items.orEmpty()

      val now = System.currentTimeMillis()
      val totalPurchases = allInvs.sumOf { it.grandTotalPaise }
      val totalPaid = pays.filter { !it.isReversed }.sumOf { it.amountPaise }
      val overdue = outInvs.filter { it.dueDateMillis != null && it.dueDateMillis < now }.sumOf { it.dueAmountPaise }
      val lastPayDate = pays.filter { !it.isReversed }.maxOfOrNull { it.paymentDateMillis }
      val nextDue = outInvs.mapNotNull { it.dueDateMillis }.minOrNull()

      _uiState.update {
        it.copy(
          selectedCustomer = cust,
          customerOutstandingInvoices = outInvs,
          customerAllInvoices = allInvs,
          customerPayments = pays,
          customerLedger = ledger,
          customerTotalPurchasesPaise = totalPurchases,
          customerTotalPaidPaise = totalPaid,
          customerOverduePaise = overdue,
          customerLastPaymentDateMillis = lastPayDate,
          customerNextDueDateMillis = nextDue,
        )
      }
    }
  }

  fun loadSupplierDetail(supplierId: Long) {
    viewModelScope.launch {
      val sup = (supplierRepository.getSupplierById(supplierId) as? AppResult.Success)?.data
      val pending = (purchaseRepository.getSupplierPendingPurchases(supplierId) as? AppResult.Success)?.data.orEmpty()
      val pays = (paymentRepository.getPaymentsForSupplier(supplierId) as? AppResult.Success)?.data.orEmpty()
      val ledger = (ledgerRepository.getSupplierLedger(supplierId, PageRequest(pageSize = 100)) as? AppResult.Success)?.data?.items.orEmpty()
      _uiState.update {
        it.copy(
          selectedSupplier = sup,
          supplierPendingPurchases = pending,
          supplierPayments = pays,
          supplierLedger = ledger,
        )
      }
    }
  }

  fun updateCustomerReminderFlags(customerId: Long, paused: Boolean, excluded: Boolean) {
    viewModelScope.launch {
      customerRepository.updateReminderFlags(customerId, paused, excluded)
      loadCustomerDetail(customerId)
    }
  }

  fun recordCustomerPayment(customerId: Long, amountPaise: Long, method: PaymentMethodType, notes: String?) {
    viewModelScope.launch {
      when (
        val res =
          paymentRepository.recordPayment(
            RecordPaymentRequest(
              amountPaise = amountPaise,
              paymentDirection = PaymentDirection.INBOUND,
              paymentMethod = method,
              customerId = customerId,
              notes = notes,
            )
          )
      ) {
        is AppResult.Success -> {
          loadCustomerDetail(customerId)
          refreshAll()
          _uiState.update { it.copy(statusMessage = "Payment ${res.data.paymentNumber} recorded") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun recordSupplierPayment(supplierId: Long, amountPaise: Long, method: PaymentMethodType, notes: String?) {
    viewModelScope.launch {
      when (
        val res =
          paymentRepository.recordPayment(
            RecordPaymentRequest(
              amountPaise = amountPaise,
              paymentDirection = PaymentDirection.OUTBOUND,
              paymentMethod = method,
              supplierId = supplierId,
              notes = notes,
            )
          )
      ) {
        is AppResult.Success -> {
          loadSupplierDetail(supplierId)
          refreshAll()
          _uiState.update { it.copy(statusMessage = "Supplier payment ${res.data.paymentNumber} recorded") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun recordManualAdjustment(
    isCustomer: Boolean,
    partyId: Long,
    direction: LedgerDirection,
    amountPaise: Long,
    notes: String,
  ) {
    viewModelScope.launch {
      val res =
        if (isCustomer) {
          ledgerRepository.recordManualCustomerAdjustment(partyId, direction, amountPaise, notes)
        } else {
          ledgerRepository.recordManualSupplierAdjustment(partyId, direction, amountPaise, notes)
        }
      when (res) {
        is AppResult.Success -> {
          if (isCustomer) loadCustomerDetail(partyId) else loadSupplierDetail(partyId)
          refreshAll()
          _uiState.update { it.copy(statusMessage = "Manual ledger adjustment recorded") }
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  class Factory(
    private val customerRepository: CustomerRepository,
    private val supplierRepository: SupplierRepository,
    private val ledgerRepository: LedgerRepository,
    private val invoiceRepository: InvoiceRepository,
    private val purchaseRepository: PurchaseRepository,
    private val paymentRepository: PaymentRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return PartiesViewModel(
        customerRepository,
        supplierRepository,
        ledgerRepository,
        invoiceRepository,
        purchaseRepository,
        paymentRepository,
      ) as T
    }
  }
}
