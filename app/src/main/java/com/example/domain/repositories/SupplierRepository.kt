package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.Supplier
import com.example.domain.models.SupplierAddress

interface SupplierRepository {
  suspend fun createSupplier(
    supplier: Supplier,
    addresses: List<SupplierAddress> = emptyList(),
  ): AppResult<Supplier>

  suspend fun updateSupplier(supplier: Supplier): AppResult<Supplier>

  suspend fun getSupplierById(supplierId: Long): AppResult<Supplier?>

  suspend fun getAllSuppliers(): AppResult<List<Supplier>>

  suspend fun searchSuppliers(request: PageRequest): AppResult<PagedResult<Supplier>>

  suspend fun deleteSupplier(supplierId: Long, reason: String? = null): AppResult<Unit>

  suspend fun addAddress(address: SupplierAddress): AppResult<SupplierAddress>

  suspend fun getAddresses(supplierId: Long): AppResult<List<SupplierAddress>>
}
