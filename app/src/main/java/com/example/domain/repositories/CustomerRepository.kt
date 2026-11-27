package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.Customer
import com.example.domain.models.CustomerAddress

interface CustomerRepository {
  suspend fun createCustomer(
    customer: Customer,
    addresses: List<CustomerAddress> = emptyList(),
  ): AppResult<Customer>

  suspend fun updateCustomer(customer: Customer): AppResult<Customer>

  suspend fun getCustomerById(customerId: Long): AppResult<Customer?>

  suspend fun getAllCustomers(): AppResult<List<Customer>>

  suspend fun searchCustomers(request: PageRequest): AppResult<PagedResult<Customer>>

  suspend fun deleteCustomer(customerId: Long, reason: String? = null): AppResult<Unit>

  suspend fun restoreCustomer(customerId: Long): AppResult<Unit>

  suspend fun updateReminderFlags(
    customerId: Long,
    remindersPaused: Boolean,
    excludedFromReminders: Boolean,
  ): AppResult<Unit>

  suspend fun addAddress(address: CustomerAddress): AppResult<CustomerAddress>

  suspend fun getAddresses(customerId: Long): AppResult<List<CustomerAddress>>
}
