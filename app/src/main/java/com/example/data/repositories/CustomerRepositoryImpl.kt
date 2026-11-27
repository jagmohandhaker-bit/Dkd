package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.CustomerAddressEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.CustomerOpeningBalanceEntity
import com.example.data.services.AuditService
import com.example.data.services.CustomerLedgerRequest
import com.example.data.services.DatabaseService
import com.example.data.services.LedgerService
import com.example.domain.models.Customer
import com.example.domain.models.CustomerAddress
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.repositories.CustomerRepository
import kotlin.math.abs

class CustomerRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val ledgerService: LedgerService,
  private val auditService: AuditService,
) : CustomerRepository {

  private val partyDao = database.partyDao()
  private val reminderDao = database.reminderDao()
  private val inventoryDao = database.inventoryAndSystemDao()

  override suspend fun createCustomer(
    customer: Customer,
    addresses: List<CustomerAddress>,
  ): AppResult<Customer> {
    val cleanName = customer.customerName.trim()
    if (cleanName.isEmpty()) {
      return AppResult.Failure(
        AppError.ValidationError("Customer name is required", "customerName")
      )
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        CustomerEntity(
          customerName = cleanName,
          phone = customer.phone?.trim()?.takeIf { it.isNotEmpty() },
          alternatePhone = customer.alternatePhone?.trim()?.takeIf { it.isNotEmpty() },
          email = customer.email?.trim()?.takeIf { it.isNotEmpty() },
          address = customer.address?.trim()?.takeIf { it.isNotEmpty() },
          city = customer.city?.trim()?.takeIf { it.isNotEmpty() },
          state = customer.state?.trim()?.takeIf { it.isNotEmpty() },
          pincode = customer.pincode?.trim()?.takeIf { it.isNotEmpty() },
          gstin = customer.gstin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
          openingBalancePaise = customer.openingBalancePaise,
          currentBalancePaise = 0L,
          creditLimitPaise = customer.creditLimitPaise,
          notes = customer.notes?.trim()?.takeIf { it.isNotEmpty() },
          remindersPaused = customer.remindersPaused,
          excludedFromReminders = customer.excludedFromReminders,
          isActive = customer.isActive,
          isDeleted = false,
          createdAt = now,
          updatedAt = now,
        )

      val customerId = partyDao.insertCustomer(entity)

      for (addr in addresses) {
        partyDao.insertCustomerAddress(
          CustomerAddressEntity(
            customerId = customerId,
            addressType = addr.addressType,
            addressLine = addr.addressLine.trim(),
            city = addr.city?.trim(),
            state = addr.state?.trim(),
            pincode = addr.pincode?.trim(),
            isDefault = addr.isDefault,
            createdAt = now,
          )
        )
      }

      var finalBalancePaise = 0L
      if (customer.openingBalancePaise != 0L) {
        val direction =
          if (customer.openingBalancePaise > 0L) LedgerDirection.DEBIT else LedgerDirection.CREDIT
        partyDao.upsertCustomerOpeningBalance(
          CustomerOpeningBalanceEntity(
            customerId = customerId,
            amountPaise = abs(customer.openingBalancePaise),
            balanceType = if (direction == LedgerDirection.DEBIT) "RECEIVABLE" else "ADVANCE",
            asOfDate = now,
            notes = "Initial opening balance",
            createdAt = now,
          )
        )
        val entry =
          ledgerService.postCustomerEntryInTransaction(
            CustomerLedgerRequest(
              customerId = customerId,
              entryType = LedgerEntryType.OPENING_BALANCE,
              direction = direction,
              amountPaise = abs(customer.openingBalancePaise),
              referenceType = "CUSTOMER_OPENING",
              referenceId = customerId,
              idempotencyKey = "customer_opening_$customerId",
              entryDateMillis = now,
              notes = "Opening balance",
            )
          )
        finalBalancePaise = entry.runningBalancePaise
      }

      auditService.log(
        entityType = "customers",
        entityId = customerId,
        operationType = "CREATE_CUSTOMER",
        newValue = cleanName,
        summary = "Created customer '$cleanName'",
        timestampMillis = now,
      )

      entity.copy(id = customerId, currentBalancePaise = finalBalancePaise).toDomain()
    }
  }

  override suspend fun updateCustomer(customer: Customer): AppResult<Customer> {
    val cleanName = customer.customerName.trim()
    if (cleanName.isEmpty()) {
      return AppResult.Failure(
        AppError.ValidationError("Customer name is required", "customerName")
      )
    }

    return databaseService.runInTransaction {
      val existing =
        partyDao.getCustomerById(customer.id)
          ?: throw IllegalArgumentException("Customer not found (id=${customer.id})")
      val now = System.currentTimeMillis()
      val updated =
        existing.copy(
          customerName = cleanName,
          phone = customer.phone?.trim()?.takeIf { it.isNotEmpty() },
          alternatePhone = customer.alternatePhone?.trim()?.takeIf { it.isNotEmpty() },
          email = customer.email?.trim()?.takeIf { it.isNotEmpty() },
          address = customer.address?.trim()?.takeIf { it.isNotEmpty() },
          city = customer.city?.trim()?.takeIf { it.isNotEmpty() },
          state = customer.state?.trim()?.takeIf { it.isNotEmpty() },
          pincode = customer.pincode?.trim()?.takeIf { it.isNotEmpty() },
          gstin = customer.gstin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
          creditLimitPaise = customer.creditLimitPaise,
          notes = customer.notes?.trim()?.takeIf { it.isNotEmpty() },
          remindersPaused = customer.remindersPaused,
          excludedFromReminders = customer.excludedFromReminders,
          isActive = customer.isActive,
          updatedAt = now,
        )
      partyDao.updateCustomer(updated)
      auditService.log(
        entityType = "customers",
        entityId = updated.id,
        operationType = "UPDATE_CUSTOMER",
        previousValue = existing.customerName,
        newValue = updated.customerName,
        summary = "Updated customer '${updated.customerName}'",
        timestampMillis = now,
      )
      updated.toDomain()
    }
  }

  override suspend fun getCustomerById(customerId: Long): AppResult<Customer?> {
    return runDatabaseSafely { partyDao.getCustomerById(customerId)?.toDomain() }
  }

  override suspend fun getAllCustomers(): AppResult<List<Customer>> {
    return runDatabaseSafely { partyDao.getAllCustomers().map { it.toDomain() } }
  }

  override suspend fun searchCustomers(request: PageRequest): AppResult<PagedResult<Customer>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val items = partyDao.searchCustomersPaged(cleanQuery, request.pageSize, request.offset)
      val total = partyDao.countCustomers(cleanQuery)
      PagedResult(
        items = items.map { it.toDomain() },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun deleteCustomer(customerId: Long, reason: String?): AppResult<Unit> {
    val existing =
      partyDao.getCustomerById(customerId)
        ?: return AppResult.Failure(AppError.ValidationError("Customer not found"))

    if (partyDao.countCustomerInvoiceReferences(customerId) > 0 || existing.currentBalancePaise != 0L) {
      return AppResult.Failure(
        AppError.ValidationError(
          "Cannot delete '${existing.customerName}' because they have invoices or an unsettled balance."
        )
      )
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      partyDao.softDeleteCustomer(customerId, now)
      reminderDao.cancelPendingRemindersForCustomer(customerId, now)
      auditService.recordSoftDelete(
        entityType = "customers",
        entityId = customerId,
        snapshotJson = "{\"id\":$customerId,\"name\":\"${existing.customerName.replace("\"", "'")}\"}",
        reason = reason,
        deletedAtMillis = now,
      )
      auditService.log(
        entityType = "customers",
        entityId = customerId,
        operationType = "DELETE_CUSTOMER",
        previousValue = existing.customerName,
        summary = "Soft-deleted customer '${existing.customerName}'",
        timestampMillis = now,
      )
    }
  }

  override suspend fun restoreCustomer(customerId: Long): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      partyDao.restoreDeletedCustomer(customerId, now)
      inventoryDao.removeDeletedRecordSnapshot("customers", customerId)
      auditService.log(
        entityType = "customers",
        entityId = customerId,
        operationType = "RESTORE_CUSTOMER",
        summary = "Restored customer #$customerId",
        timestampMillis = now,
      )
    }
  }

  override suspend fun updateReminderFlags(
    customerId: Long,
    remindersPaused: Boolean,
    excludedFromReminders: Boolean,
  ): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      partyDao.updateCustomerReminderFlags(
        customerId = customerId,
        paused = remindersPaused,
        excluded = excludedFromReminders,
        updatedAt = now,
      )
      if (excludedFromReminders) {
        reminderDao.cancelPendingRemindersForCustomer(customerId, now)
      } else {
        reminderDao.setRemindersPausedForCustomer(customerId, remindersPaused, now)
      }
      auditService.log(
        entityType = "customers",
        entityId = customerId,
        operationType = "UPDATE_REMINDER_FLAGS",
        newValue = "paused=$remindersPaused,excluded=$excludedFromReminders",
        summary = "Updated reminder preferences for customer #$customerId",
        timestampMillis = now,
      )
    }
  }

  override suspend fun addAddress(address: CustomerAddress): AppResult<CustomerAddress> {
    if (address.addressLine.isBlank()) {
      return AppResult.Failure(AppError.ValidationError("Address line is required"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        CustomerAddressEntity(
          customerId = address.customerId,
          addressType = address.addressType,
          addressLine = address.addressLine.trim(),
          city = address.city?.trim(),
          state = address.state?.trim(),
          pincode = address.pincode?.trim(),
          isDefault = address.isDefault,
          createdAt = now,
        )
      val id = partyDao.insertCustomerAddress(entity)
      address.copy(id = id, createdAtMillis = now)
    }
  }

  override suspend fun getAddresses(customerId: Long): AppResult<List<CustomerAddress>> {
    return runDatabaseSafely {
      partyDao.getCustomerAddresses(customerId).map {
        CustomerAddress(
          id = it.id,
          customerId = it.customerId,
          addressType = it.addressType,
          addressLine = it.addressLine,
          city = it.city,
          state = it.state,
          pincode = it.pincode,
          isDefault = it.isDefault,
          createdAtMillis = it.createdAt,
        )
      }
    }
  }

  private fun CustomerEntity.toDomain(): Customer {
    return Customer(
      id = id,
      customerName = customerName,
      phone = phone,
      alternatePhone = alternatePhone,
      email = email,
      address = address,
      city = city,
      state = state,
      pincode = pincode,
      gstin = gstin,
      openingBalancePaise = openingBalancePaise,
      currentBalancePaise = currentBalancePaise,
      creditLimitPaise = creditLimitPaise,
      notes = notes,
      remindersPaused = remindersPaused,
      excludedFromReminders = excludedFromReminders,
      isActive = isActive,
      isDeleted = isDeleted,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )
  }
}
