package com.example.core.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.storage.LocalPreferencesDataSource
import com.example.data.database.DkdDatabase
import com.example.data.services.AuditService
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class AdminControlGroup(val label: String) {
  BUSINESS("Business"),
  INVOICE("Invoice"),
  TAX("Tax & GST"),
  PRODUCT("Product"),
  INVENTORY("Inventory"),
  PAYMENTS("Payments & Udhaar"),
  REPORTS("Reports"),
  SECURITY("Security"),
  SYSTEM("System"),
}

enum class AdminControlType {
  TOGGLE,
  TEXT,
  NUMBER,
  CHOICE,
}

data class AdminControlSpec(
  val key: String,
  val group: AdminControlGroup,
  val title: String,
  val subtitle: String,
  val type: AdminControlType,
  val defaultValue: String,
  val choices: List<String> = emptyList(),
)

/**
 * Defines 64 persisted, functionally consumed Admin & Business Control Panel settings
 * plus PIN/Recovery/Biometric unlock management and database maintenance.
 */
object AdminConfigRegistry {
  val controls: List<AdminControlSpec> = listOf(
    // Business (1-7)
    AdminControlSpec("biz.show_owner_on_bill", AdminControlGroup.BUSINESS, "Show Owner Name on Bills", "Print owner name in bill header", AdminControlType.TOGGLE, "false"),
    AdminControlSpec("biz.show_email_on_bill", AdminControlGroup.BUSINESS, "Show Email on Bills", "Include business email on invoice PDFs", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("biz.show_phone_on_bill", AdminControlGroup.BUSINESS, "Show Phone on Bills", "Include business phone on invoice PDFs", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("biz.show_address_on_bill", AdminControlGroup.BUSINESS, "Show Address on Bills", "Display full store address on receipts", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("biz.tagline", AdminControlGroup.BUSINESS, "Store Tagline", "Printed below shop title on documents", AdminControlType.TEXT, AppConstants.APP_TAGLINE),
    AdminControlSpec("biz.upi_id", AdminControlGroup.BUSINESS, "Business UPI VPA", "Printed & embedded in invoice payment QR", AdminControlType.TEXT, ""),
    AdminControlSpec("biz.bank_details", AdminControlGroup.BUSINESS, "Bank Account Details", "Printed in A4 invoice footer", AdminControlType.TEXT, ""),

    // Invoice (8-18)
    AdminControlSpec("inv.default_type", AdminControlGroup.INVOICE, "Default Invoice Mode", "Initial billing type on New Bill", AdminControlType.CHOICE, "TAX_INVOICE", listOf("TAX_INVOICE", "BILL_OF_SUPPLY", "RETAIL_RECEIPT")),
    AdminControlSpec("inv.template", AdminControlGroup.INVOICE, "Default PDF Template", "Layout style for generated invoices", AdminControlType.CHOICE, "MODERN_ORANGE", listOf("MODERN_ORANGE", "CLASSIC_GST", "COMPACT_THERMAL")),
    AdminControlSpec("inv.paper_format", AdminControlGroup.INVOICE, "Default Paper Format", "Paper size for PDFs and printing", AdminControlType.CHOICE, "A4", listOf("A4", "THERMAL_80MM", "THERMAL_58MM")),
    AdminControlSpec("inv.custom_footer", AdminControlGroup.INVOICE, "Custom Invoice Footer", "Printed at bottom of every bill", AdminControlType.TEXT, "Thank you for shopping with us!"),
    AdminControlSpec("inv.show_qr_code", AdminControlGroup.INVOICE, "Embed Invoice QR Code", "Include scannable QR code on invoice PDFs", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("inv.show_signature", AdminControlGroup.INVOICE, "Show Signature Box", "Include authorized signatory block", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("inv.show_amount_words", AdminControlGroup.INVOICE, "Show Amount in Words", "Display Indian Rupee amount in words", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("inv.default_due_days", AdminControlGroup.INVOICE, "Default Credit Due Days", "Days from invoice date for credit due", AdminControlType.NUMBER, "7"),
    AdminControlSpec("inv.allow_custom_number", AdminControlGroup.INVOICE, "Allow Custom Invoice Number", "Let cashier override auto sequence", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("inv.allow_rate_edit", AdminControlGroup.INVOICE, "Allow Price Edit During Billing", "Let billing operator adjust item rate", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("inv.allow_discount", AdminControlGroup.INVOICE, "Allow Item & Bill Discounts", "Enable discount inputs on billing", AdminControlType.TOGGLE, "true"),

    // Tax & GST (19-26)
    AdminControlSpec("tax.default_rate_bps", AdminControlGroup.TAX, "Default Product GST Slab", "Default GST slab for new items", AdminControlType.CHOICE, "1800", listOf("0", "500", "1200", "1800", "2800")),
    AdminControlSpec("tax.show_gst_breakup", AdminControlGroup.TAX, "Show CGST/SGST/IGST Breakup", "Print tax rate summary table on bills", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("tax.show_hsn_summary", AdminControlGroup.TAX, "Show HSN Codes on Bills", "Include HSN column on GST invoices", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("tax.force_igst_interstate", AdminControlGroup.TAX, "Auto Detect IGST Inter-State", "Switch to IGST when party state differs", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("tax.enable_cess", AdminControlGroup.TAX, "Enable Additional Cess Field", "Expose Cess rate option during billing", AdminControlType.TOGGLE, "false"),
    AdminControlSpec("tax.composition_warning", AdminControlGroup.TAX, "Composition Legend on Supply", "Print Bill of Supply legend when enabled", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("tax.round_tax_paise", AdminControlGroup.TAX, "Round Tax Per Line", "Half-up integer paise rounding per item", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("tax.default_inclusive", AdminControlGroup.TAX, "Tax-Inclusive Rate Default", "Default rate mode for new products", AdminControlType.TOGGLE, "false"),

    // Product (27-33)
    AdminControlSpec("prod.default_unit", AdminControlGroup.PRODUCT, "Default Unit Short Code", "Default unit when adding products", AdminControlType.CHOICE, "PCS", listOf("PCS", "KG", "LTR", "BOX", "PKT", "DOZ")),
    AdminControlSpec("prod.enforce_unique_sku", AdminControlGroup.PRODUCT, "Enforce Unique SKU", "Reject duplicate SKUs on save", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("prod.auto_generate_sku", AdminControlGroup.PRODUCT, "Auto-Generate Missing SKU", "Assign SKU automatically if blank", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("prod.show_mrp", AdminControlGroup.PRODUCT, "Show MRP on Product Cards", "Display MRP alongside selling price", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("prod.enable_wholesale_tier", AdminControlGroup.PRODUCT, "Enable Wholesale Pricing", "Show wholesale & custom tier pricing", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("prod.enable_batch_expiry", AdminControlGroup.PRODUCT, "Enable Batch & Expiry UI", "Show batch number & expiry fields", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("prod.barcode_default_format", AdminControlGroup.PRODUCT, "Default Barcode Format", "Pre-selected format in Barcode Studio", AdminControlType.CHOICE, "EAN_13", listOf("EAN_13", "EAN_8", "UPC_A", "CODE_128", "QR_CODE")),

    // Inventory (34-40)
    AdminControlSpec("invt.allow_negative_stock", AdminControlGroup.INVENTORY, "Allow Negative Stock", "Permit billing when stock hits zero", AdminControlType.TOGGLE, "false"),
    AdminControlSpec("invt.low_stock_alerts", AdminControlGroup.INVENTORY, "Enable Low Stock Alerts", "Surface low stock alerts on Dashboard", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("invt.default_min_stock", AdminControlGroup.INVENTORY, "Default Reorder Threshold", "Default minimum stock qty for new items", AdminControlType.NUMBER, "5"),
    AdminControlSpec("invt.expiry_warning_days", AdminControlGroup.INVENTORY, "Expiry Alert Lead Days", "Warn batches expiring within N days", AdminControlType.NUMBER, "30"),
    AdminControlSpec("invt.require_adj_reason", AdminControlGroup.INVENTORY, "Require Adjustment Reason", "Enforce reason note on stock adjustments", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("invt.beep_on_scan", AdminControlGroup.INVENTORY, "Haptic Feedback on Scan", "Vibrate gently when barcode scans", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("invt.auto_add_scanned_item", AdminControlGroup.INVENTORY, "Auto-Add Scanned Item to Bill", "Increment cart qty immediately on scan", AdminControlType.TOGGLE, "true"),

    // Payments & Udhaar (41-48)
    AdminControlSpec("pay.default_method", AdminControlGroup.PAYMENTS, "Default Payment Method", "Pre-selected mode on Billing & Receipts", AdminControlType.CHOICE, "CASH", listOf("CASH", "UPI", "BANK_TRANSFER", "CARD", "CREDIT")),
    AdminControlSpec("pay.warn_credit_limit", AdminControlGroup.PAYMENTS, "Warn on Credit Limit Exceeded", "Alert when customer exceeds credit limit", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("pay.block_over_limit", AdminControlGroup.PAYMENTS, "Strict Credit Limit Block", "Prevent credit billing above customer limit", AdminControlType.TOGGLE, "false"),
    AdminControlSpec("pay.auto_schedule_udhaar", AdminControlGroup.PAYMENTS, "Auto Schedule Udhaar Reminders", "Create Day 1/3/7/15/30 reminders on credit sale", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("pay.whatsapp_prefer_business", AdminControlGroup.PAYMENTS, "Prefer WhatsApp Business", "Target WhatsApp Business before standard WhatsApp", AdminControlType.TOGGLE, "false"),
    AdminControlSpec("pay.send_receipt_prompt", AdminControlGroup.PAYMENTS, "Prompt Receipt Share After Pay", "Offer WhatsApp/PDF share after payment", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("pay.udhaar_high_threshold", AdminControlGroup.PAYMENTS, "High Udhaar Alert Threshold (INR)", "Mark dues above this INR as High Priority", AdminControlType.NUMBER, "5000"),
    AdminControlSpec("pay.daily_collection_target", AdminControlGroup.PAYMENTS, "Daily Udhaar Collection Target (INR)", "Progress goal on Udhaar Recovery Dashboard", AdminControlType.NUMBER, "0"),

    // Reports (49-53)
    AdminControlSpec("rep.default_date_preset", AdminControlGroup.REPORTS, "Default Report Period", "Initial date filter in Reports Hub", AdminControlType.CHOICE, "THIS_MONTH", listOf("TODAY", "THIS_WEEK", "THIS_MONTH", "FINANCIAL_YEAR")),
    AdminControlSpec("rep.default_export_format", AdminControlGroup.REPORTS, "Default Report Export Format", "Preferred format when exporting reports", AdminControlType.CHOICE, "PDF", listOf("PDF", "CSV", "XLSX")),
    AdminControlSpec("rep.include_cancelled_in_lists", AdminControlGroup.REPORTS, "Show Cancelled Bills in History", "Display cancelled invoices dimmed in list", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("rep.show_cost_margin", AdminControlGroup.REPORTS, "Show Margin Metrics", "Display cost & profit estimates on reports", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("rep.fy_start_month", AdminControlGroup.REPORTS, "Financial Year Start Month", "1=Jan, 4=Apr (India FY)", AdminControlType.CHOICE, "4", listOf("4", "1")),

    // Security (54-58)
    AdminControlSpec("sec.pin_lock_enabled", AdminControlGroup.SECURITY, "Enable App PIN Lock", "Require PIN to open DKD Billing", AdminControlType.TOGGLE, "false"),
    AdminControlSpec("sec.biometric_unlock", AdminControlGroup.SECURITY, "Allow Biometric Unlock", "Unlock PIN gate with fingerprint/face", AdminControlType.TOGGLE, "false"),
    AdminControlSpec("sec.lock_on_resume", AdminControlGroup.SECURITY, "Lock When Returning From Background", "Re-lock app after timeout in background", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("sec.auto_lock_minutes", AdminControlGroup.SECURITY, "Auto-Lock Timeout (Minutes)", "0 = immediate lock on resume", AdminControlType.NUMBER, "1"),
    AdminControlSpec("sec.mask_profit_on_home", AdminControlGroup.SECURITY, "Hide Profit Card on Home Screen", "Hide today's profit from casual viewers", AdminControlType.TOGGLE, "false"),

    // System (59-64)
    AdminControlSpec("sys.developer_credit_footer", AdminControlGroup.SYSTEM, "Show Developer Credit in About", "Displays 'Made by Jagmohan Dhaked'", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("sys.auto_backup_reminder", AdminControlGroup.SYSTEM, "Remind Weekly Local Backup", "Show backup prompt when overdue", AdminControlType.TOGGLE, "true"),
    AdminControlSpec("sys.printer_width_chars", AdminControlGroup.SYSTEM, "Thermal Line Width (Chars)", "32 chars for 58mm, 48 chars for 80mm", AdminControlType.CHOICE, "32", listOf("32", "48")),
    AdminControlSpec("sys.printer_copies", AdminControlGroup.SYSTEM, "Default Receipt Print Copies", "Number of thermal print copies", AdminControlType.NUMBER, "1"),
    AdminControlSpec("sys.page_size", AdminControlGroup.SYSTEM, "List Pagination Size", "Rows loaded per page for fast queries", AdminControlType.CHOICE, "50", listOf("25", "50", "100")),
    AdminControlSpec("sys.audit_retention_note", AdminControlGroup.SYSTEM, "Immutable Financial Audit Trail", "Record create/edit/cancel events locally", AdminControlType.TOGGLE, "true"),
  )

  fun defaultMap(): Map<String, String> = controls.associate { it.key to it.defaultValue }
}

class AppSecurityManager(
  private val localPreferences: LocalPreferencesDataSource,
  private val securityFoundation: SecurityFoundation,
  private val auditService: AuditService,
) {
  private val random = SecureRandom()

  suspend fun configureNewPin(pin: String): AppResult<String> {
    if (pin.length !in 4..6 || !pin.all { it.isDigit() }) {
      return AppResult.Failure(AppError.ValidationError("PIN must be 4 to 6 numeric digits"))
    }
    val salt = securityFoundation.generateSaltHex()
    val hash = securityFoundation.hashPin(pin, salt)

    val recoveryKey = generateRecoveryCode()
    val recSalt = securityFoundation.generateSaltHex()
    val recHash = hashArbitrarySecret(recoveryKey, recSalt)

    val res =
      localPreferences.savePinCredentials(
        hashBase64 = hash,
        saltBase64 = salt,
        enabled = true,
        recoveryHashBase64 = recHash,
        recoverySaltBase64 = recSalt,
      )
    if (res is AppResult.Failure) return res
    auditService.log(
      entityType = "security",
      entityId = null,
      operationType = "CONFIGURE_PIN",
      summary = "Configured app PIN lock",
    )
    return AppResult.Success(recoveryKey)
  }

  suspend fun changePin(currentPin: String, newPin: String): AppResult<Unit> {
    val prefs = localPreferences.getCurrentPreferences()
    if (prefs.isPinConfigured && !securityFoundation.verifyPin(currentPin, prefs.pinSalt, prefs.pinHash)) {
      return AppResult.Failure(AppError.ValidationError("Current PIN is incorrect"))
    }
    if (newPin.length !in 4..6 || !newPin.all { it.isDigit() }) {
      return AppResult.Failure(AppError.ValidationError("New PIN must be 4 to 6 numeric digits"))
    }
    val salt = securityFoundation.generateSaltHex()
    val hash = securityFoundation.hashPin(newPin, salt)
    val res = localPreferences.savePinCredentials(hash, salt, prefs.pinLockEnabled)
    if (res is AppResult.Success) {
      auditService.log(
        entityType = "security",
        entityId = null,
        operationType = "CHANGE_PIN",
        summary = "Changed app PIN",
      )
    }
    return res
  }

  suspend fun verifyPin(pin: String): Boolean {
    val prefs = localPreferences.getCurrentPreferences()
    if (!prefs.isPinConfigured) return true
    return securityFoundation.verifyPin(pin, prefs.pinSalt, prefs.pinHash)
  }

  suspend fun resetPinWithRecoveryKey(recoveryKey: String, newPin: String): AppResult<Unit> {
    val prefs = localPreferences.getCurrentPreferences()
    if (prefs.recoveryHash.isEmpty() || prefs.recoverySalt.isEmpty()) {
      return AppResult.Failure(AppError.ValidationError("No recovery key configured"))
    }
    val normalized = recoveryKey.trim().uppercase()
    val candidate = hexToBytes(hashArbitrarySecret(normalized, prefs.recoverySalt))
    val expected = hexToBytes(prefs.recoveryHash)
    if (!MessageDigest.isEqual(candidate, expected)) {
      return AppResult.Failure(AppError.ValidationError("Invalid recovery key"))
    }
    if (newPin.length !in 4..6 || !newPin.all { it.isDigit() }) {
      return AppResult.Failure(AppError.ValidationError("New PIN must be 4 to 6 digits"))
    }
    val newSalt = securityFoundation.generateSaltHex()
    val newHash = securityFoundation.hashPin(newPin, newSalt)
    val res = localPreferences.savePinCredentials(newHash, newSalt, enabled = true)
    if (res is AppResult.Success) {
      auditService.log(
        entityType = "security",
        entityId = null,
        operationType = "RESET_PIN_RECOVERY",
        summary = "Reset app PIN using recovery key",
      )
    }
    return res
  }

  suspend fun setPinEnabled(enabled: Boolean): AppResult<Unit> {
    val prefs = localPreferences.getCurrentPreferences()
    if (enabled && !prefs.isPinConfigured) {
      return AppResult.Failure(AppError.ValidationError("Please set up a PIN first"))
    }
    return localPreferences.setPinLockEnabled(enabled)
  }

  fun canUseBiometrics(context: Context): Boolean {
    val bm = BiometricManager.from(context)
    return bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
      BiometricManager.BIOMETRIC_SUCCESS
  }

  fun showBiometricPrompt(
    activity: FragmentActivity,
    onSuccess: () -> Unit,
    onError: (String) -> Unit,
  ) {
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt =
      BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
          override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
            super.onAuthenticationSucceeded(result)
            onSuccess()
          }

          override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
            super.onAuthenticationError(errorCode, errString)
            onError(errString.toString())
          }
        },
      )
    val info =
      BiometricPrompt.PromptInfo.Builder()
        .setTitle("Unlock DKD Billing")
        .setSubtitle("Verify your fingerprint or biometric credential")
        .setNegativeButtonText("Use PIN")
        .build()
    prompt.authenticate(info)
  }

  suspend fun vacuumDatabase(database: DkdDatabase): AppResult<Long> {
    return try {
      val db = database.openHelper.writableDatabase
      db.execSQL("PRAGMA wal_checkpoint(TRUNCATE);")
      db.execSQL("VACUUM;")
      val path = database.openHelper.writableDatabase.path
      val sizeBytes = if (!path.isNullOrBlank()) java.io.File(path).length() else 0L
      auditService.log(
        entityType = "system",
        entityId = null,
        operationType = "DATABASE_VACUUM",
        newValue = "$sizeBytes bytes",
        summary = "Optimized SQLite database storage",
      )
      AppResult.Success(sizeBytes)
    } catch (t: Throwable) {
      AppResult.Failure(AppError.DatabaseError("Database optimization failed", t))
    }
  }

  private fun generateRecoveryCode(): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    return buildString {
      repeat(12) { idx ->
        if (idx == 4 || idx == 8) append('-')
        append(chars[random.nextInt(chars.length)])
      }
    }
  }

  private fun hashArbitrarySecret(secret: String, saltHex: String): String {
    val salt = hexToBytes(saltHex)
    val spec = PBEKeySpec(secret.toCharArray(), salt, 60_000, 256)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val derived = factory.generateSecret(spec).encoded
    spec.clearPassword()
    return derived.joinToString("") { "%02x".format(it) }
  }

  private fun hexToBytes(hex: String): ByteArray {
    return ByteArray(hex.length / 2) { index ->
      hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
  }
}
