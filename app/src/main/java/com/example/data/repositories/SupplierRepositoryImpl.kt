package com.example.data.repositories

import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.SupplierAddressEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.SupplierOpeningBalanceEntity
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.data.services.LedgerService
import com.example.data.services.SupplierLedgerRequest
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.models.Supplier
import com.example.domain.models.SupplierAddress
import com.example.domain.repositories.SupplierRepository
import kotlin.math.abs

class SupplierRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val ledgerService: LedgerService,
  private val auditService: AuditService,
) : SupplierRepository {

  private val partyDao = database.partyDao()

  override suspend fun createSupplier(
    supplier: Supplier,
    addresses: List<SupplierAddress>,
  ): AppResult<Supplier> {
    val cleanName = supplier.supplierName.trim()
    if (cleanName.isEmpty()) {
      return AppResult.Failure(
        AppError.ValidationError("Supplier name is required", "supplierName")
      )
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        SupplierEntity(
          supplierName = cleanName,
          phone = supplier.phone?.trim()?.takeIf { it.isNotEmpty() },
          alternatePhone = supplier.alternatePhone?.trim()?.takeIf { it.isNotEmpty() },
          email = supplier.email?.trim()?.takeIf { it.isNotEmpty() },
          address = supplier.address?.trim()?.takeIf { it.isNotEmpty() },
          city = supplier.city?.trim()?.takeIf { it.isNotEmpty() },
          state = supplier.state?.trim()?.takeIf { it.isNotEmpty() },
          pincode = supplier.pincode?.trim()?.takeIf { it.isNotEmpty() },
          gstin = supplier.gstin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
          openingBalancePaise = supplier.openingBalancePaise,
          currentBalancePaise = 0L, // Updated atomically via LedgerService when opening != 0
          notes = supplier.notes?.trim()?.takeIf { it.isNotEmpty() },
          isActive = supplier.isActive,
          isDeleted = false,
          createdAt = now,
          updatedAt = now,
        )

      val supplierId = partyDao.insertSupplier(entity)

      for (addr in addresses) {
        partyDao.insertSupplierAddress(
          SupplierAddressEntity(
            supplierId = supplierId,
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
      if (supplier.openingBalancePaise != 0L) {
        val direction =
          if (supplier.openingBalancePaise > 0L) LedgerDirection.CREDIT else LedgerDirection.DEBIT
        partyDao.upsertSupplierOpeningBalance(
          SupplierOpeningBalanceEntity(
            supplierId = supplierId,
            amountPaise = abs(supplier.openingBalancePaise),
            balanceType = if (direction == LedgerDirection.CREDIT) "PAYABLE" else "ADVANCE",
            asOfDate = now,
            notes = "Initial opening balance",
            createdAt = now,
          )
        )
        val entry =
          ledgerService.postSupplierEntryInTransaction(
            SupplierLedgerRequest(
              supplierId = supplierId,
              entryType = LedgerEntryType.OPENING_BALANCE,
              direction = direction,
              amountPaise = abs(supplier.openingBalancePaise),
              referenceType = "SUPPLIER_OPENING",
              referenceId = supplierId,
              idempotencyKey = "supplier_opening_$supplierId",
              entryDateMillis = now,
              notes = "Opening balance",
            )
          )
        finalBalancePaise = entry.runningBalancePaise
      }

      auditService.log(
        entityType = "suppliers",
        entityId = supplierId,
        operationType = "CREATE_SUPPLIER",
        newValue = cleanName,
        summary = "Created supplier '$cleanName'",
        timestampMillis = now,
      )

      entity.copy(id = supplierId, currentBalancePaise = finalBalancePaise).toDomain()
    }
  }

  override suspend fun updateSupplier(supplier: Supplier): AppResult<Supplier> {
    val cleanName = supplier.supplierName.trim()
    if (cleanName.isEmpty()) {
      return AppResult.Failure(
        AppError.ValidationError("Supplier name is required", "supplierName")
      )
    }

    return databaseService.runInTransaction {
      val existing =
        partyDao.getSupplierById(supplier.id)
          ?: throw IllegalArgumentException("Supplier not found (id=${supplier.id})")
      val now = System.currentTimeMillis()
      val updated =
        existing.copy(
          supplierName = cleanName,
          phone = supplier.phone?.trim()?.takeIf { it.isNotEmpty() },
          alternatePhone = supplier.alternatePhone?.trim()?.takeIf { it.isNotEmpty() },
          email = supplier.email?.trim()?.takeIf { it.isNotEmpty() },
          address = supplier.address?.trim()?.takeIf { it.isNotEmpty() },
          city = supplier.city?.trim()?.takeIf { it.isNotEmpty() },
          state = supplier.state?.trim()?.takeIf { it.isNotEmpty() },
          pincode = supplier.pincode?.trim()?.takeIf { it.isNotEmpty() },
          gstin = supplier.gstin?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
          notes = supplier.notes?.trim()?.takeIf { it.isNotEmpty() },
          isActive = supplier.isActive,
          updatedAt = now,
        )
      partyDao.updateSupplier(updated)
      auditService.log(
        entityType = "suppliers",
        entityId = updated.id,
        operationType = "UPDATE_SUPPLIER",
        previousValue = existing.supplierName,
        newValue = updated.supplierName,
        summary = "Updated supplier '${updated.supplierName}'",
        timestampMillis = now,
      )
      updated.toDomain()
    }
  }

  override suspend fun getSupplierById(supplierId: Long): AppResult<Supplier?> {
    return runDatabaseSafely { partyDao.getSupplierById(supplierId)?.toDomain() }
  }

  override suspend fun getAllSuppliers(): AppResult<List<Supplier>> {
    return runDatabaseSafely { partyDao.getAllSuppliers().map { it.toDomain() } }
  }

  override suspend fun searchSuppliers(request: PageRequest): AppResult<PagedResult<Supplier>> {
    return runDatabaseSafely {
      val cleanQuery = request.query.trim()
      val items = partyDao.searchSuppliersPaged(cleanQuery, request.pageSize, request.offset)
      val total = partyDao.countSuppliers(cleanQuery)
      PagedResult(
        items = items.map { it.toDomain() },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun deleteSupplier(supplierId: Long, reason: String?): AppResult<Unit> {
    val existing =
      partyDao.getSupplierById(supplierId)
        ?: return AppResult.Failure(AppError.ValidationError("Supplier not found"))

    if (partyDao.countSupplierPurchaseReferences(supplierId) > 0 || existing.currentBalancePaise != 0L) {
      return AppResult.Failure(
        AppError.ValidationError(
          "Cannot delete '${existing.supplierName}' because they have purchases or an unsettled balance."
        )
      )
    }

    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      partyDao.softDeleteSupplier(supplierId, now)
      auditService.recordSoftDelete(
        entityType = "suppliers",
        entityId = supplierId,
        snapshotJson = "{\"id\":$supplierId,\"name\":\"${existing.supplierName.replace("\"", "'")}\"}",
        reason = reason,
        deletedAtMillis = now,
      )
      auditService.log(
        entityType = "suppliers",
        entityId = supplierId,
        operationType = "DELETE_SUPPLIER",
        previousValue = existing.supplierName,
        summary = "Soft-deleted supplier '${existing.supplierName}'",
        timestampMillis = now,
      )
    }
  }

  override suspend fun addAddress(address: SupplierAddress): AppResult<SupplierAddress> {
    if (address.addressLine.isBlank()) {
      return AppResult.Failure(AppError.ValidationError("Address line is required"))
    }
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      val entity =
        SupplierAddressEntity(
          supplierId = address.customerIdFix(),
          addressType = address.addressType,
          addressLine = address.addressLine.trim(),
          city = address.city?.trim(),
          state = address.state?.trim(),
          pincode = address.pincode?.trim(),
          isDefault = address.isDefault,
          createdAt = now,
        )
      val id = partyDao.insertSupplierAddress(entity)
      address.copy(id = id, createdAtMillis = now)
    }
  }

  private fun SupplierAddress.customerIdFix(): Long = supplierId

  override suspend fun getAddresses(supplierId: Long): AppResult<List<SupplierAddress>> {
    return runDatabaseSafely {
      partyDao.getSupplierAddresses(supplierId).map {
        SupplierAddress(
          id = it.id,
          supplierId = it.supplierId,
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

  private fun SupplierEntity.toDomain(): Supplier {
    return Supplier(
      id = id,
      supplierName = supplierName,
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
      notes = notes,
      isActive = isActive,
      isDeleted = isDeleted,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )
  }
}
