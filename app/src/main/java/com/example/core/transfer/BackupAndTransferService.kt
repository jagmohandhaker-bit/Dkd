package com.example.core.transfer

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.storage.LocalPreferencesDataSource
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.BackupHistoryEntity
import com.example.data.services.AuditService
import com.example.domain.models.Customer
import com.example.domain.models.DuplicateHandlingStrategy
import com.example.domain.models.Product
import com.example.domain.models.Supplier
import com.example.domain.repositories.CustomerRepository
import com.example.domain.repositories.ProductRepository
import com.example.domain.repositories.SupplierRepository
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONArray
import org.json.JSONObject

enum class TransferModule(val label: String, val supportsImport: Boolean) {
  PRODUCTS("Products", true),
  CATEGORIES("Categories", true),
  UNITS("Units", true),
  CUSTOMERS("Customers", true),
  SUPPLIERS("Suppliers", true),
  SALES_INVOICES("Sales Invoices", false),
  PURCHASE_INVOICES("Purchases", false),
  STOCK_MOVEMENTS("Stock Movements", false),
  PAYMENTS("Payments", false),
}

enum class ExportFileFormat(val extension: String, val mimeType: String, val label: String) {
  CSV("csv", "text/csv", "CSV"),
  XLSX("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel (.xlsx)"),
  JSON("json", "application/json", "JSON"),
}

enum class BackupRestoreMode(val label: String) {
  COMPLETE_REPLACE("Complete Replace (Snapshot Restore)"),
  MERGE_KEEP_EXISTING("Merge (Keep Existing & Add Missing)"),
}

data class BackupPreview(
  val schemaVersion: Int,
  val createdAtMillis: Long,
  val checksumSha256: String,
  val tableCounts: Map<String, Int>,
  val totalRecords: Int,
)

data class BackupArchiveSummary(
  val file: File,
  val preview: BackupPreview,
  val sizeBytes: Long,
)

data class BackupRestoreResult(
  val tablesRestored: Int,
  val rowsRestored: Int,
  val safetyBackupFile: File,
)

data class ModuleImportSummary(
  val module: TransferModule,
  val importedCount: Int,
  val updatedCount: Int,
  val skippedCount: Int,
  val errors: List<String>,
)

class BackupAndTransferService(
  private val database: DkdDatabase,
  private val localPreferences: LocalPreferencesDataSource,
  private val productRepository: ProductRepository,
  private val customerRepository: CustomerRepository,
  private val supplierRepository: SupplierRepository,
  private val auditService: AuditService,
) {
  private val secureRandom = SecureRandom()

  // Ordered parent -> child for safe FK insertion; reversed for deletion
  private val backupTableOrder =
    listOf(
      "businesses",
      "business_settings",
      "business_tax_settings",
      "invoice_settings",
      "app_settings",
      "product_categories",
      "product_units",
      "products",
      "product_unit_conversions",
      "product_barcodes",
      "product_prices",
      "product_batches",
      "stock_locations",
      "stock_opening_balances",
      "stock_adjustments",
      "stock_movements",
      "customers",
      "customer_addresses",
      "customer_opening_balances",
      "customer_ledger",
      "suppliers",
      "supplier_addresses",
      "supplier_opening_balances",
      "supplier_ledger",
      "sales_invoices",
      "sales_invoice_items",
      "sales_invoice_taxes",
      "sales_returns",
      "sales_return_items",
      "quotations",
      "quotation_items",
      "purchase_invoices",
      "purchase_invoice_items",
      "purchase_returns",
      "purchase_return_items",
      "payment_methods",
      "payments",
      "payment_allocations",
      "payment_transactions",
      "expense_categories",
      "expenses",
      "cashbook_entries",
      "daybook_entries",
      "payment_reminders",
    )

  suspend fun createEncryptedBackup(
    passphrase: String,
    customFileName: String? = null,
  ): AppResult<BackupArchiveSummary> {
    val cleanPass = passphrase.trim()
    if (cleanPass.length < 4) {
      return AppResult.Failure(
        AppError.ValidationError("Backup passphrase must be at least 4 characters")
      )
    }
    return try {
      val db = database.openHelper.readableDatabase
      val now = System.currentTimeMillis()
      val tablesJson = JSONObject()
      val countsMap = linkedMapOf<String, Int>()
      var totalRows = 0

      for (table in backupTableOrder) {
        val rowsArray = exportTableRows(db, table)
        tablesJson.put(table, rowsArray)
        countsMap[table] = rowsArray.length()
        totalRows += rowsArray.length()
      }

      val payloadObj =
        JSONObject().apply {
          put("schemaVersion", AppConstants.DATABASE_VERSION)
          put("createdAtMillis", now)
          put("tables", tablesJson)
        }
      val payloadBytes = payloadObj.toString().toByteArray(StandardCharsets.UTF_8)
      val checksum = sha256Hex(payloadBytes)

      val salt = ByteArray(16).also { secureRandom.nextBytes(it) }
      val iv = ByteArray(12).also { secureRandom.nextBytes(it) }
      val key = deriveAesKey(cleanPass, salt)
      val cipher = Cipher.getInstance("AES/GCM/NoPadding")
      cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
      val ciphertext = cipher.doFinal(payloadBytes)

      val envelope =
        JSONObject().apply {
          put("magic", BACKUP_MAGIC)
          put("schemaVersion", AppConstants.DATABASE_VERSION)
          put("createdAtMillis", now)
          put("saltHex", salt.toHex())
          put("ivHex", iv.toHex())
          put("sha256", checksum)
          put("totalRecords", totalRows)
          put("counts", JSONObject(countsMap))
          put("cipherBase64", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
        }

      val dir = localPreferences.getDefaultBackupDirectory().apply { mkdirs() }
      val fileName =
        customFileName?.trim()?.takeIf { it.isNotEmpty() }
          ?: "dkd_backup_${DateTimeHelper.formatDateIst(now, "yyyyMMdd_HHmmss")}.dkdbackup"
      val outFile = File(dir, fileName)
      outFile.writeText(envelope.toString(), StandardCharsets.UTF_8)

      database.inventoryAndSystemDao().insertBackupHistory(
        BackupHistoryEntity(
          fileName = outFile.name,
          filePath = outFile.absolutePath,
          sizeBytes = outFile.length(),
          isEncrypted = true,
          status = "SUCCESS",
          createdAt = now,
        )
      )
      auditService.log(
        entityType = "backup_history",
        entityId = null,
        operationType = "CREATE_ENCRYPTED_BACKUP",
        newValue = "${outFile.name}:$totalRows",
        summary = "Created encrypted backup ${outFile.name} ($totalRows records)",
        timestampMillis = now,
      )

      AppResult.Success(
        BackupArchiveSummary(
          file = outFile,
          preview =
            BackupPreview(
              schemaVersion = AppConstants.DATABASE_VERSION,
              createdAtMillis = now,
              checksumSha256 = checksum,
              tableCounts = countsMap,
              totalRecords = totalRows,
            ),
          sizeBytes = outFile.length(),
        )
      )
    } catch (t: Throwable) {
      AppResult.Failure(AppError.StorageError("Backup creation failed: ${t.message}", t))
    }
  }

  suspend fun inspectBackupArchive(
    inputStream: InputStream,
    passphrase: String,
  ): AppResult<BackupPreview> {
    return try {
      val text = inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
      val decrypted = decryptAndValidateEnvelope(text, passphrase.trim())
      val tablesObj = decrypted.getJSONObject("tables")
      val counts = linkedMapOf<String, Int>()
      var total = 0
      tablesObj.keys().forEach { table ->
        val len = tablesObj.getJSONArray(table).length()
        if (len > 0) counts[table] = len
        total += len
      }
      AppResult.Success(
        BackupPreview(
          schemaVersion = decrypted.getInt("schemaVersion"),
          createdAtMillis = decrypted.getLong("createdAtMillis"),
          checksumSha256 = sha256Hex(decrypted.toString().toByteArray(StandardCharsets.UTF_8)),
          tableCounts = counts,
          totalRecords = total,
        )
      )
    } catch (t: Throwable) {
      AppResult.Failure(
        AppError.ValidationError(
          "Could not verify backup file: ${t.message ?: "Incorrect passphrase or corrupted archive"}"
        )
      )
    }
  }

  suspend fun restoreBackupArchive(
    inputStream: InputStream,
    passphrase: String,
    mode: BackupRestoreMode,
  ): AppResult<BackupRestoreResult> {
    return try {
      val text = inputStream.bufferedReader(StandardCharsets.UTF_8).readText()
      val payload = decryptAndValidateEnvelope(text, passphrase.trim())
      val schemaVersion = payload.getInt("schemaVersion")
      if (schemaVersion > AppConstants.DATABASE_VERSION) {
        return AppResult.Failure(
          AppError.ValidationError(
            "Backup schema v$schemaVersion is newer than installed app schema v${AppConstants.DATABASE_VERSION}"
          )
        )
      }

      // Create automatic pre-restore safety snapshot before changing any database state
      val safetyRes =
        createEncryptedBackup(
          passphrase = passphrase.trim(),
          customFileName = "safety_prerestore_${System.currentTimeMillis()}.dkdbackup",
        )
      val safetyFile =
        when (safetyRes) {
          is AppResult.Success -> safetyRes.data.file
          is AppResult.Failure ->
            return AppResult.Failure(
              AppError.StorageError("Aborted restore because pre-restore safety snapshot failed")
            )
        }

      val tablesJson = payload.getJSONObject("tables")
      var tablesRestored = 0
      var rowsRestored = 0

      database.withTransaction {
        val db = database.openHelper.writableDatabase
        if (mode == BackupRestoreMode.COMPLETE_REPLACE) {
          backupTableOrder.asReversed().forEach { table ->
            db.execSQL("DELETE FROM $table")
          }
        }

        val conflictAlg =
          if (mode == BackupRestoreMode.COMPLETE_REPLACE) SQLiteDatabase.CONFLICT_REPLACE
          else SQLiteDatabase.CONFLICT_IGNORE

        for (table in backupTableOrder) {
          if (!tablesJson.has(table)) continue
          val arr = tablesJson.getJSONArray(table)
          if (arr.length() == 0) continue
          tablesRestored++
          for (i in 0 until arr.length()) {
            val rowObj = arr.getJSONObject(i)
            val cv = jsonToContentValues(rowObj)
            val inserted = db.insert(table, conflictAlg, cv)
            if (inserted != -1L) rowsRestored++
          }
        }
      }

      auditService.log(
        entityType = "backup_history",
        entityId = null,
        operationType = "RESTORE_BACKUP",
        newValue = "${mode.name}:$rowsRestored",
        summary = "Restored $rowsRestored records across $tablesRestored tables",
      )

      AppResult.Success(
        BackupRestoreResult(
          tablesRestored = tablesRestored,
          rowsRestored = rowsRestored,
          safetyBackupFile = safetyFile,
        )
      )
    } catch (t: Throwable) {
      AppResult.Failure(
        AppError.DatabaseError("Restore rolled back safely: ${t.message ?: "Invalid archive"}", t)
      )
    }
  }

  suspend fun getBackupHistory(): AppResult<List<BackupHistoryEntity>> {
    return try {
      AppResult.Success(database.inventoryAndSystemDao().getBackupHistory())
    } catch (t: Throwable) {
      AppResult.Failure(AppError.DatabaseError(cause = t))
    }
  }

  suspend fun exportModule(module: TransferModule, format: ExportFileFormat): AppResult<File> {
    return try {
      val (headers, rows) = buildModuleTable(module)
      val dir = localPreferences.getExportDirectory().apply { mkdirs() }
      val ts = DateTimeHelper.formatDateIst(System.currentTimeMillis(), "yyyyMMdd_HHmmss")
      val outFile = File(dir, "dkd_${module.name.lowercase()}_$ts.${format.extension}")

      when (format) {
        ExportFileFormat.CSV -> SpreadsheetAndCsvService.exportCsv(outFile, headers, rows)
        ExportFileFormat.XLSX -> SpreadsheetAndCsvService.exportXlsx(outFile, module.label, headers, rows)
        ExportFileFormat.JSON -> {
          val jsonArray = JSONArray()
          rows.forEach { r ->
            val obj = JSONObject()
            headers.forEachIndexed { idx, h -> obj.put(h, r.getOrElse(idx) { "" }) }
            jsonArray.put(obj)
          }
          outFile.writeText(jsonArray.toString(2), StandardCharsets.UTF_8)
        }
      }

      auditService.log(
        entityType = "data_transfer",
        entityId = null,
        operationType = "EXPORT_${module.name}",
        newValue = "${outFile.name}:${rows.size}",
        summary = "Exported ${rows.size} ${module.label} rows as ${format.label}",
      )
      AppResult.Success(outFile)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.StorageError("Export failed: ${t.message}", t))
    }
  }

  suspend fun importModule(
    module: TransferModule,
    inputStream: InputStream,
    format: ExportFileFormat,
    duplicateStrategy: DuplicateHandlingStrategy,
  ): AppResult<ModuleImportSummary> {
    if (!module.supportsImport) {
      return AppResult.Failure(
        AppError.ValidationError("${module.label} is export-only for financial ledger integrity; use encrypted .dkdbackup restore for full transactions.")
      )
    }
    return try {
      val rowsTable: List<List<String>> =
        when (format) {
          ExportFileFormat.CSV -> SpreadsheetAndCsvService.parseCsv(inputStream)
          ExportFileFormat.XLSX -> SpreadsheetAndCsvService.parseXlsx(inputStream)
          ExportFileFormat.JSON -> parseJsonToTable(inputStream)
        }
      if (rowsTable.size < 2) {
        return AppResult.Failure(
          AppError.ValidationError("File must include a header row and at least one data row")
        )
      }
      val headers = rowsTable.first().map { it.trim().lowercase() }
      val dataRows = rowsTable.drop(1)

      when (module) {
        TransferModule.CATEGORIES -> importCategories(headers, dataRows, duplicateStrategy)
        TransferModule.UNITS -> importUnits(headers, dataRows, duplicateStrategy)
        TransferModule.PRODUCTS -> importProducts(headers, dataRows, duplicateStrategy)
        TransferModule.CUSTOMERS -> importCustomers(headers, dataRows, duplicateStrategy)
        TransferModule.SUPPLIERS -> importSuppliers(headers, dataRows, duplicateStrategy)
        else -> AppResult.Failure(AppError.ValidationError("Unsupported import module"))
      }
    } catch (t: Throwable) {
      AppResult.Failure(AppError.ValidationError("Import failed: ${t.message}"))
    }
  }

  private suspend fun importCategories(
    headers: List<String>,
    rows: List<List<String>>,
    strategy: DuplicateHandlingStrategy,
  ): AppResult<ModuleImportSummary> {
    val nameIdx = headers.indexOfFirst { it.contains("name") }.takeIf { it >= 0 } ?: 0
    val descIdx = headers.indexOfFirst { it.contains("desc") }
    val existing = database.productDao().getAllCategories().associateBy { it.name.lowercase() }
    var imported = 0
    var updated = 0
    var skipped = 0
    val errors = mutableListOf<String>()

    rows.forEachIndexed { idx, row ->
      val name = row.getOrNull(nameIdx)?.trim().orEmpty()
      val desc = if (descIdx >= 0) row.getOrNull(descIdx)?.trim() else null
      if (name.isEmpty()) {
        errors += "Row ${idx + 2}: missing category name"
        return@forEachIndexed
      }
      val match = existing[name.lowercase()]
      if (match != null) {
        when (strategy) {
          DuplicateHandlingStrategy.SKIP_DUPLICATES,
          DuplicateHandlingStrategy.IMPORT_NEW -> skipped++
          DuplicateHandlingStrategy.UPDATE_MATCHING -> {
            val res = productRepository.updateCategory(match.id, name, desc ?: match.description)
            if (res is AppResult.Success) updated++ else skipped++
          }
        }
      } else {
        val res = productRepository.createCategory(name, desc)
        if (res is AppResult.Success) imported++ else errors += "Row ${idx + 2}: ${(res as AppResult.Failure).error.userMessage}"
      }
    }
    return AppResult.Success(ModuleImportSummary(TransferModule.CATEGORIES, imported, updated, skipped, errors))
  }

  private suspend fun importUnits(
    headers: List<String>,
    rows: List<List<String>>,
    strategy: DuplicateHandlingStrategy,
  ): AppResult<ModuleImportSummary> {
    val nameIdx = headers.indexOfFirst { it == "name" || it.contains("unit name") }.takeIf { it >= 0 } ?: 0
    val shortIdx = headers.indexOfFirst { it.contains("short") || it.contains("code") }.takeIf { it >= 0 } ?: 1
    val existing = database.productDao().getAllUnits().associateBy { it.shortName.lowercase() }
    var imported = 0
    var updated = 0
    var skipped = 0
    val errors = mutableListOf<String>()

    rows.forEachIndexed { idx, row ->
      val name = row.getOrNull(nameIdx)?.trim().orEmpty()
      val short = row.getOrNull(shortIdx)?.trim()?.uppercase().orEmpty()
      if (name.isEmpty() || short.isEmpty()) {
        errors += "Row ${idx + 2}: name and short code required"
        return@forEachIndexed
      }
      val match = existing[short.lowercase()]
      if (match != null) {
        if (strategy == DuplicateHandlingStrategy.UPDATE_MATCHING) {
          val res = productRepository.updateUnit(match.id, name, short)
          if (res is AppResult.Success) updated++ else skipped++
        } else {
          skipped++
        }
      } else {
        val res = productRepository.createUnit(name, short)
        if (res is AppResult.Success) imported++ else errors += "Row ${idx + 2}: ${(res as AppResult.Failure).error.userMessage}"
      }
    }
    return AppResult.Success(ModuleImportSummary(TransferModule.UNITS, imported, updated, skipped, errors))
  }

  private suspend fun importProducts(
    headers: List<String>,
    rows: List<List<String>>,
    strategy: DuplicateHandlingStrategy,
  ): AppResult<ModuleImportSummary> {
    fun col(vararg aliases: String): Int =
      headers.indexOfFirst { h -> aliases.any { h.contains(it) } }

    val nameCol = col("product name", "name").takeIf { it >= 0 } ?: 0
    val skuCol = col("sku")
    val barcodeCol = col("barcode")
    val hsnCol = col("hsn")
    val catCol = col("category")
    val unitCol = col("unit")
    val buyCol = col("purchase", "cost")
    val sellCol = col("selling", "price")
    val mrpCol = col("mrp")
    val gstCol = col("gst")
    val stockCol = col("stock", "qty")
    val minCol = col("min")

    val categoriesByName = database.productDao().getAllCategories().associateBy { it.name.lowercase() }.toMutableMap()
    val unitsByShort = database.productDao().getAllUnits().associateBy { it.shortName.lowercase() }
    var imported = 0
    var updated = 0
    var skipped = 0
    val errors = mutableListOf<String>()

    rows.forEachIndexed { idx, row ->
      val name = row.getOrNull(nameCol)?.trim().orEmpty()
      if (name.isEmpty()) {
        errors += "Row ${idx + 2}: missing product name"
        return@forEachIndexed
      }
      val sku = if (skuCol >= 0) row.getOrNull(skuCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val barcode = if (barcodeCol >= 0) row.getOrNull(barcodeCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val hsn = if (hsnCol >= 0) row.getOrNull(hsnCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val catName = if (catCol >= 0) row.getOrNull(catCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val unitShort = if (unitCol >= 0) row.getOrNull(unitCol)?.trim()?.takeIf { it.isNotEmpty() } else null

      val catId =
        catName?.let { cname ->
          categoriesByName[cname.lowercase()]?.id ?: run {
            val res = productRepository.createCategory(cname)
            (res as? AppResult.Success)?.data?.also {
              categoriesByName[cname.lowercase()] =
                com.example.data.database.entities.ProductCategoryEntity(
                  id = it.id,
                  name = it.name,
                  description = it.description,
                  createdAt = it.createdAtMillis,
                  updatedAt = it.updatedAtMillis,
                )
            }?.id
          }
        }
      val unitId = unitShort?.let { unitsByShort[it.lowercase()]?.id }

      val buyPaise = if (buyCol >= 0) MoneyFormatter.parseRupeesToPaise(row.getOrNull(buyCol).orEmpty()) ?: 0L else 0L
      val sellPaise = if (sellCol >= 0) MoneyFormatter.parseRupeesToPaise(row.getOrNull(sellCol).orEmpty()) ?: 0L else 0L
      val mrpPaise = if (mrpCol >= 0) MoneyFormatter.parseRupeesToPaise(row.getOrNull(mrpCol).orEmpty()) ?: sellPaise else sellPaise
      val gstPct =
        if (gstCol >= 0) {
          val cleanGst = row.getOrNull(gstCol).orEmpty().replace("%", "").trim().toDoubleOrNull() ?: 0.0
          (cleanGst * 100).toInt()
        } else 0
      val openingStock = if (stockCol >= 0) MoneyFormatter.parseQtyToMilli(row.getOrNull(stockCol).orEmpty()) ?: 0L else 0L
      val minStock = if (minCol >= 0) MoneyFormatter.parseQtyToMilli(row.getOrNull(minCol).orEmpty()) ?: 5000L else 5000L

      val existingEntity =
        (sku?.let { database.productDao().getProductBySku(it) })
          ?: database.productDao().getProductByNameIgnoreCase(name)

      if (existingEntity != null) {
        when (strategy) {
          DuplicateHandlingStrategy.SKIP_DUPLICATES,
          DuplicateHandlingStrategy.IMPORT_NEW -> skipped++
          DuplicateHandlingStrategy.UPDATE_MATCHING -> {
            // Preserve currentStockMilli — never silently double stock on import update
            val updateRes =
              productRepository.updateProduct(
                Product(
                  id = existingEntity.id,
                  productName = name,
                  sku = sku ?: existingEntity.sku,
                  barcode = barcode ?: existingEntity.barcode,
                  categoryId = catId ?: existingEntity.categoryId,
                  description = existingEntity.description,
                  brand = existingEntity.brand,
                  hsnCode = hsn ?: existingEntity.hsnCode,
                  imageUri = existingEntity.imageUri,
                  unitId = unitId ?: existingEntity.unitId,
                  purchasePricePaise = if (buyPaise > 0L) buyPaise else existingEntity.purchasePricePaise,
                  sellingPricePaise = if (sellPaise > 0L) sellPaise else existingEntity.sellingPricePaise,
                  mrpPaise = if (mrpPaise > 0L) mrpPaise else existingEntity.mrpPaise,
                  gstRateBps = gstPct,
                  isTaxInclusive = existingEntity.isTaxInclusive,
                  openingStockMilli = existingEntity.openingStockMilli,
                  currentStockMilli = existingEntity.currentStockMilli,
                  minimumStockMilli = minStock,
                  maximumStockMilli = existingEntity.maximumStockMilli,
                  trackInventory = existingEntity.trackInventory,
                  trackExpiry = existingEntity.trackExpiry,
                  isActive = existingEntity.isActive,
                )
              )
            if (updateRes is AppResult.Success) updated++
            else errors += "Row ${idx + 2}: ${(updateRes as AppResult.Failure).error.userMessage}"
          }
        }
      } else {
        val createRes =
          productRepository.createProduct(
            Product(
              productName = name,
              sku = sku,
              barcode = barcode,
              categoryId = catId,
              hsnCode = hsn,
              unitId = unitId,
              purchasePricePaise = buyPaise,
              sellingPricePaise = sellPaise,
              mrpPaise = mrpPaise,
              gstRateBps = gstPct,
              openingStockMilli = openingStock,
              minimumStockMilli = minStock,
            )
          )
        if (createRes is AppResult.Success) imported++
        else errors += "Row ${idx + 2}: ${(createRes as AppResult.Failure).error.userMessage}"
      }
    }

    return AppResult.Success(ModuleImportSummary(TransferModule.PRODUCTS, imported, updated, skipped, errors))
  }

  private suspend fun importCustomers(
    headers: List<String>,
    rows: List<List<String>>,
    strategy: DuplicateHandlingStrategy,
  ): AppResult<ModuleImportSummary> {
    fun col(vararg aliases: String): Int =
      headers.indexOfFirst { h -> aliases.any { h.contains(it) } }

    val nameCol = col("customer name", "name").takeIf { it >= 0 } ?: 0
    val phoneCol = col("phone")
    val gstCol = col("gstin")
    val addrCol = col("address")
    val cityCol = col("city")
    val stateCol = col("state")
    val limitCol = col("credit limit", "limit")
    val existing = database.partyDao().getAllCustomers()

    var imported = 0
    var updated = 0
    var skipped = 0
    val errors = mutableListOf<String>()

    rows.forEachIndexed { idx, row ->
      val name = row.getOrNull(nameCol)?.trim().orEmpty()
      if (name.isEmpty()) {
        errors += "Row ${idx + 2}: missing customer name"
        return@forEachIndexed
      }
      val phone = if (phoneCol >= 0) row.getOrNull(phoneCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val gstin = if (gstCol >= 0) row.getOrNull(gstCol)?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } else null
      val addr = if (addrCol >= 0) row.getOrNull(addrCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val city = if (cityCol >= 0) row.getOrNull(cityCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val state = if (stateCol >= 0) row.getOrNull(stateCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val limit = if (limitCol >= 0) MoneyFormatter.parseRupeesToPaise(row.getOrNull(limitCol).orEmpty()) ?: 0L else 0L

      val match =
        existing.firstOrNull {
          (!phone.isNullOrBlank() && it.phone == phone) || it.customerName.equals(name, ignoreCase = true)
        }
      if (match != null) {
        if (strategy == DuplicateHandlingStrategy.UPDATE_MATCHING) {
          val res =
            customerRepository.updateCustomer(
              Customer(
                id = match.id,
                customerName = name,
                phone = phone ?: match.phone,
                gstin = gstin ?: match.gstin,
                address = addr ?: match.address,
                city = city ?: match.city,
                state = state ?: match.state,
                creditLimitPaise = if (limit > 0L) limit else match.creditLimitPaise,
                openingBalancePaise = match.openingBalancePaise,
                currentBalancePaise = match.currentBalancePaise,
              )
            )
          if (res is AppResult.Success) updated++ else skipped++
        } else {
          skipped++
        }
      } else {
        val res =
          customerRepository.createCustomer(
            Customer(
              customerName = name,
              phone = phone,
              gstin = gstin,
              address = addr,
              city = city,
              state = state,
              creditLimitPaise = limit,
            )
          )
        if (res is AppResult.Success) imported++ else errors += "Row ${idx + 2}: ${(res as AppResult.Failure).error.userMessage}"
      }
    }
    return AppResult.Success(ModuleImportSummary(TransferModule.CUSTOMERS, imported, updated, skipped, errors))
  }

  private suspend fun importSuppliers(
    headers: List<String>,
    rows: List<List<String>>,
    strategy: DuplicateHandlingStrategy,
  ): AppResult<ModuleImportSummary> {
    fun col(vararg aliases: String): Int =
      headers.indexOfFirst { h -> aliases.any { h.contains(it) } }

    val nameCol = col("supplier name", "name").takeIf { it >= 0 } ?: 0
    val phoneCol = col("phone")
    val gstCol = col("gstin")
    val addrCol = col("address")
    val cityCol = col("city")
    val stateCol = col("state")
    val existing = database.partyDao().getAllSuppliers()

    var imported = 0
    var updated = 0
    var skipped = 0
    val errors = mutableListOf<String>()

    rows.forEachIndexed { idx, row ->
      val name = row.getOrNull(nameCol)?.trim().orEmpty()
      if (name.isEmpty()) {
        errors += "Row ${idx + 2}: missing supplier name"
        return@forEachIndexed
      }
      val phone = if (phoneCol >= 0) row.getOrNull(phoneCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val gstin = if (gstCol >= 0) row.getOrNull(gstCol)?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } else null
      val addr = if (addrCol >= 0) row.getOrNull(addrCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val city = if (cityCol >= 0) row.getOrNull(cityCol)?.trim()?.takeIf { it.isNotEmpty() } else null
      val state = if (stateCol >= 0) row.getOrNull(stateCol)?.trim()?.takeIf { it.isNotEmpty() } else null

      val match =
        existing.firstOrNull {
          (!phone.isNullOrBlank() && it.phone == phone) || it.supplierName.equals(name, ignoreCase = true)
        }
      if (match != null) {
        if (strategy == DuplicateHandlingStrategy.UPDATE_MATCHING) {
          val res =
            supplierRepository.updateSupplier(
              Supplier(
                id = match.id,
                supplierName = name,
                phone = phone ?: match.phone,
                gstin = gstin ?: match.gstin,
                address = addr ?: match.address,
                city = city ?: match.city,
                state = state ?: match.state,
                openingBalancePaise = match.openingBalancePaise,
                currentBalancePaise = match.currentBalancePaise,
              )
            )
          if (res is AppResult.Success) updated++ else skipped++
        } else {
          skipped++
        }
      } else {
        val res =
          supplierRepository.createSupplier(
            Supplier(
              supplierName = name,
              phone = phone,
              gstin = gstin,
              address = addr,
              city = city,
              state = state,
            )
          )
        if (res is AppResult.Success) imported++ else errors += "Row ${idx + 2}: ${(res as AppResult.Failure).error.userMessage}"
      }
    }
    return AppResult.Success(ModuleImportSummary(TransferModule.SUPPLIERS, imported, updated, skipped, errors))
  }

  private suspend fun buildModuleTable(module: TransferModule): Pair<List<String>, List<List<String>>> {
    return when (module) {
      TransferModule.PRODUCTS -> {
        val cats = database.productDao().getAllCategories().associateBy { it.id }
        val units = database.productDao().getAllUnits().associateBy { it.id }
        val prods = database.productDao().getAllProducts(false)
        listOf("Product Name", "SKU", "Barcode", "HSN", "Category", "Unit", "Purchase Price", "Selling Price", "MRP", "GST %", "Current Stock", "Min Stock") to
          prods.map { p ->
            listOf(
              p.productName,
              p.sku.orEmpty(),
              p.barcode.orEmpty(),
              p.hsnCode.orEmpty(),
              cats[p.categoryId]?.name.orEmpty(),
              units[p.unitId]?.shortName.orEmpty(),
              MoneyFormatter.formatPaise(p.purchasePricePaise, false).replace(",", ""),
              MoneyFormatter.formatPaise(p.sellingPricePaise, false).replace(",", ""),
              MoneyFormatter.formatPaise(p.mrpPaise, false).replace(",", ""),
              (p.gstRateBps / 100.0).toString(),
              MoneyFormatter.formatMilliQty(p.currentStockMilli),
              MoneyFormatter.formatMilliQty(p.minimumStockMilli),
            )
          }
      }
      TransferModule.CATEGORIES -> {
        val cats = database.productDao().getAllCategories()
        listOf("Name", "Description") to cats.map { listOf(it.name, it.description.orEmpty()) }
      }
      TransferModule.UNITS -> {
        val units = database.productDao().getAllUnits()
        listOf("Name", "Short Code", "Custom") to
          units.map { listOf(it.name, it.shortName, if (it.isCustom) "Yes" else "No") }
      }
      TransferModule.CUSTOMERS -> {
        val list = database.partyDao().getAllCustomers()
        listOf("Customer Name", "Phone", "GSTIN", "Address", "City", "State", "Credit Limit", "Current Balance") to
          list.map { c ->
            listOf(
              c.customerName,
              c.phone.orEmpty(),
              c.gstin.orEmpty(),
              c.address.orEmpty(),
              c.city.orEmpty(),
              c.state.orEmpty(),
              MoneyFormatter.formatPaise(c.creditLimitPaise, false).replace(",", ""),
              MoneyFormatter.formatPaise(c.currentBalancePaise, false).replace(",", ""),
            )
          }
      }
      TransferModule.SUPPLIERS -> {
        val list = database.partyDao().getAllSuppliers()
        listOf("Supplier Name", "Phone", "GSTIN", "Address", "City", "State", "Current Payable") to
          list.map { s ->
            listOf(
              s.supplierName,
              s.phone.orEmpty(),
              s.gstin.orEmpty(),
              s.address.orEmpty(),
              s.city.orEmpty(),
              s.state.orEmpty(),
              MoneyFormatter.formatPaise(s.currentBalancePaise, false).replace(",", ""),
            )
          }
      }
      TransferModule.SALES_INVOICES -> {
        val list = database.salesDao().getAllInvoices()
        listOf("Invoice #", "Date", "Type", "Customer", "Status", "Grand Total", "Paid", "Due") to
          list.map { inv ->
            listOf(
              inv.invoiceNumber,
              DateTimeHelper.formatDateIst(inv.invoiceDate),
              inv.invoiceType,
              inv.customerNameSnapshot ?: "Walk-in",
              inv.status,
              MoneyFormatter.formatPaise(inv.grandTotalPaise, false).replace(",", ""),
              MoneyFormatter.formatPaise(inv.paidAmountPaise, false).replace(",", ""),
              MoneyFormatter.formatPaise(inv.dueAmountPaise, false).replace(",", ""),
            )
          }
      }
      TransferModule.PURCHASE_INVOICES -> {
        val list = database.purchaseAndPaymentDao().getAllPurchases()
        listOf("Purchase #", "Date", "Supplier", "Status", "Total", "Paid", "Outstanding") to
          list.map { p ->
            listOf(
              p.purchaseNumber,
              DateTimeHelper.formatDateIst(p.purchaseDate),
              p.supplierNameSnapshot.orEmpty(),
              p.purchaseStatus,
              MoneyFormatter.formatPaise(p.totalAmountPaise, false).replace(",", ""),
              MoneyFormatter.formatPaise(p.paidAmountPaise, false).replace(",", ""),
              MoneyFormatter.formatPaise(p.outstandingAmountPaise, false).replace(",", ""),
            )
          }
      }
      TransferModule.STOCK_MOVEMENTS -> {
        val prods = database.productDao().getAllProducts(true).associateBy { it.id }
        val list = database.inventoryAndSystemDao().searchStockMovementsPaged(null, null, "", null, null, 2000, 0)
        listOf("Date", "Product", "Type", "Quantity", "Prev Stock", "New Stock", "Reference", "Notes") to
          list.map { m ->
            listOf(
              DateTimeHelper.formatDateTimeIst(m.movementDate),
              prods[m.productId]?.productName ?: "#${m.productId}",
              m.movementType,
              MoneyFormatter.formatMilliQty(m.quantityMilli),
              MoneyFormatter.formatMilliQty(m.previousStockMilli),
              MoneyFormatter.formatMilliQty(m.newStockMilli),
              m.referenceNumber.orEmpty(),
              m.notes.orEmpty(),
            )
          }
      }
      TransferModule.PAYMENTS -> {
        val list = database.purchaseAndPaymentDao().getAllPayments()
        listOf("Payment #", "Date", "Direction", "Method", "Amount", "Reference", "Reversed") to
          list.map { p ->
            listOf(
              p.paymentNumber,
              DateTimeHelper.formatDateIst(p.paymentDate),
              p.paymentDirection,
              p.paymentMethod,
              MoneyFormatter.formatPaise(p.amountPaise, false).replace(",", ""),
              p.transactionReference.orEmpty(),
              if (p.isReversed) "Yes" else "No",
            )
          }
      }
    }
  }

  private fun parseJsonToTable(inputStream: InputStream): List<List<String>> {
    val text = inputStream.bufferedReader(StandardCharsets.UTF_8).readText().trim()
    val arr = JSONArray(text)
    if (arr.length() == 0) return emptyList()
    val keys = mutableListOf<String>()
    val first = arr.getJSONObject(0)
    first.keys().forEach { keys += it }
    val out = mutableListOf<List<String>>(keys)
    for (i in 0 until arr.length()) {
      val obj = arr.getJSONObject(i)
      out += keys.map { k -> obj.optString(k, "") }
    }
    return out
  }

  private fun decryptAndValidateEnvelope(text: String, passphrase: String): JSONObject {
    val envelope = JSONObject(text)
    require(envelope.optString("magic") == BACKUP_MAGIC) { "Not a valid DKD Billing backup file" }
    val salt = hexToBytes(envelope.getString("saltHex"))
    val iv = hexToBytes(envelope.getString("ivHex"))
    val expectedSha = envelope.getString("sha256")
    val cipherBytes = Base64.decode(envelope.getString("cipherBase64"), Base64.DEFAULT)

    val key = deriveAesKey(passphrase, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
    val plainBytes = cipher.doFinal(cipherBytes)
    require(sha256Hex(plainBytes) == expectedSha) { "Checksum verification failed" }
    return JSONObject(String(plainBytes, StandardCharsets.UTF_8))
  }

  private fun exportTableRows(db: SupportSQLiteDatabase, table: String): JSONArray {
    val arr = JSONArray()
    db.query("SELECT * FROM $table").use { cursor ->
      val colCount = cursor.columnCount
      while (cursor.moveToNext()) {
        val obj = JSONObject()
        for (i in 0 until colCount) {
          val colName = cursor.getColumnName(i)
          when (cursor.getType(i)) {
            Cursor.FIELD_TYPE_NULL -> obj.put(colName, JSONObject.NULL)
            Cursor.FIELD_TYPE_INTEGER -> obj.put(colName, cursor.getLong(i))
            Cursor.FIELD_TYPE_FLOAT -> obj.put(colName, cursor.getDouble(i))
            Cursor.FIELD_TYPE_STRING -> obj.put(colName, cursor.getString(i))
            Cursor.FIELD_TYPE_BLOB -> obj.put(colName, Base64.encodeToString(cursor.getBlob(i), Base64.NO_WRAP))
          }
        }
        arr.put(obj)
      }
    }
    return arr
  }

  private fun jsonToContentValues(obj: JSONObject): ContentValues {
    val cv = ContentValues()
    obj.keys().forEach { key ->
      val v = obj.get(key)
      when {
        v === JSONObject.NULL -> cv.putNull(key)
        v is Int -> cv.put(key, v)
        v is Long -> cv.put(key, v)
        v is Double -> cv.put(key, v)
        v is Boolean -> cv.put(key, if (v) 1 else 0)
        else -> cv.put(key, v.toString())
      }
    }
    return cv
  }

  private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, 65_000, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val keyBytes = factory.generateSecret(spec).encoded
    spec.clearPassword()
    return SecretKeySpec(keyBytes, "AES")
  }

  private fun sha256Hex(bytes: ByteArray): String {
    return MessageDigest.getInstance("SHA-256").digest(bytes).toHex()
  }

  private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

  private fun hexToBytes(hex: String): ByteArray {
    return ByteArray(hex.length / 2) { index ->
      hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
  }

  companion object {
    private const val BACKUP_MAGIC = "DKDBK1"
  }
}
