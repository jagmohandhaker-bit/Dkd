package com.example.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.core.constants.AppConstants
import com.example.core.logging.AppLogger

/**
 * Version-controlled SQLite schema migration service.
 * Never drops user data destructively; preserves all Prompt 01 records during v1 -> v2 upgrade.
 */
object MigrationService {
  private const val TAG = "MigrationService"

  val MIGRATION_1_2: Migration =
    object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        AppLogger.d(TAG, "Starting non-destructive SQLite migration v1 -> v2")
        val now = System.currentTimeMillis()

        db.execSQL("PRAGMA foreign_keys = OFF;")

        // 1. Business tables
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `businesses` (
            `id` INTEGER NOT NULL,
            `business_name` TEXT NOT NULL,
            `owner_name` TEXT NOT NULL,
            `phone` TEXT NOT NULL,
            `address` TEXT NOT NULL,
            `is_gst_registered` INTEGER NOT NULL,
            `gstin` TEXT,
            `email` TEXT,
            `currency_code` TEXT NOT NULL,
            `currency_symbol` TEXT NOT NULL,
            `country` TEXT NOT NULL,
            `timezone` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          INSERT OR IGNORE INTO `businesses` (
            `id`, `business_name`, `owner_name`, `phone`, `address`,
            `is_gst_registered`, `gstin`, `email`, `currency_code`,
            `currency_symbol`, `country`, `timezone`, `created_at`, `updated_at`
          )
          SELECT `id`, `business_name`, `owner_name`, `phone`, `address`,
            `is_gst_registered`, `gstin`, `email`, `currency_code`,
            `currency_symbol`, `country`, `timezone`, `created_at`, `updated_at`
          FROM `business_profiles`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `business_profiles`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `business_settings` (
            `id` INTEGER NOT NULL,
            `allow_negative_stock` INTEGER NOT NULL,
            `default_gst_inclusive` INTEGER NOT NULL,
            `low_stock_alert_enabled` INTEGER NOT NULL,
            `enable_round_off` INTEGER NOT NULL,
            `currency_code` TEXT NOT NULL,
            `timezone` TEXT NOT NULL,
            `updated_at` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `business_tax_settings` (
            `id` INTEGER NOT NULL,
            `is_gst_registered` INTEGER NOT NULL,
            `gstin` TEXT,
            `state_code` TEXT,
            `state_name` TEXT,
            `composition_scheme` INTEGER NOT NULL,
            `cess_enabled` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `invoice_settings` (
            `id` INTEGER NOT NULL,
            `invoice_prefix` TEXT NOT NULL,
            `next_invoice_number` INTEGER NOT NULL,
            `quotation_prefix` TEXT NOT NULL,
            `next_quotation_number` INTEGER NOT NULL,
            `purchase_prefix` TEXT NOT NULL,
            `next_purchase_number` INTEGER NOT NULL,
            `default_terms` TEXT NOT NULL,
            `default_notes` TEXT NOT NULL,
            `show_hsn_column` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            PRIMARY KEY(`id`)
          )
          """.trimIndent()
        )

        // 2. Product categories & units
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `product_categories` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL(
          "CREATE UNIQUE INDEX IF NOT EXISTS `index_product_categories_name` ON `product_categories` (`name`)"
        )
        db.execSQL(
          """
          INSERT OR IGNORE INTO `product_categories` (`id`, `name`, `description`, `created_at`, `updated_at`)
          SELECT `id`, `name`, `description`, `created_at`, `updated_at` FROM `categories`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `categories`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `product_units` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `short_name` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL(
          "CREATE UNIQUE INDEX IF NOT EXISTS `index_product_units_short_name` ON `product_units` (`short_name`)"
        )
        db.execSQL(
          """
          INSERT OR IGNORE INTO `product_units` (`id`, `name`, `short_name`, `created_at`)
          SELECT `id`, `name`, `short_name`, `created_at` FROM `units`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `units`")

        // 3. Upgrade products
        db.execSQL("ALTER TABLE `products` RENAME TO `_v1_products`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `products` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `product_name` TEXT NOT NULL,
            `sku` TEXT,
            `barcode` TEXT,
            `category_id` INTEGER,
            `description` TEXT,
            `brand` TEXT,
            `hsn_code` TEXT,
            `unit_id` INTEGER,
            `purchase_price_paise` INTEGER NOT NULL,
            `selling_price_paise` INTEGER NOT NULL,
            `mrp_paise` INTEGER NOT NULL,
            `gst_rate_bps` INTEGER NOT NULL,
            `opening_stock_milli` INTEGER NOT NULL,
            `current_stock_milli` INTEGER NOT NULL,
            `minimum_stock_milli` INTEGER NOT NULL,
            `maximum_stock_milli` INTEGER NOT NULL,
            `track_inventory` INTEGER NOT NULL,
            `is_active` INTEGER NOT NULL,
            `is_deleted` INTEGER NOT NULL,
            `deleted_at` INTEGER,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            FOREIGN KEY(`category_id`) REFERENCES `product_categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
            FOREIGN KEY(`unit_id`) REFERENCES `product_units`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_products_sku` ON `products` (`sku`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_products_barcode` ON `products` (`barcode`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_category_id` ON `products` (`category_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_unit_id` ON `products` (`unit_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_product_name` ON `products` (`product_name`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_products_is_deleted_is_active` ON `products` (`is_deleted`, `is_active`)")
        db.execSQL(
          """
          INSERT INTO `products` (
            `id`, `product_name`, `sku`, `barcode`, `category_id`, `description`, `brand`,
            `hsn_code`, `unit_id`, `purchase_price_paise`, `selling_price_paise`, `mrp_paise`,
            `gst_rate_bps`, `opening_stock_milli`, `current_stock_milli`, `minimum_stock_milli`,
            `maximum_stock_milli`, `track_inventory`, `is_active`, `is_deleted`, `deleted_at`,
            `created_at`, `updated_at`
          )
          SELECT `id`, `name`, `sku`, `barcode`, `category_id`, NULL, NULL,
            `hsn_code`, `unit_id`, `purchase_price_paise`, `sale_price_paise`, `sale_price_paise`,
            `gst_rate_bps`, `stock_qty_milli`, `stock_qty_milli`, `low_stock_threshold_milli`,
            0, 1, `is_active`, 0, NULL, `created_at`, `updated_at`
          FROM `_v1_products`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_products`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `product_unit_conversions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `product_id` INTEGER NOT NULL,
            `from_unit_id` INTEGER NOT NULL,
            `to_unit_id` INTEGER NOT NULL,
            `conversion_factor_milli` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`from_unit_id`) REFERENCES `product_units`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`to_unit_id`) REFERENCES `product_units`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_unit_conversions_product_id` ON `product_unit_conversions` (`product_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_unit_conversions_from_unit_id` ON `product_unit_conversions` (`from_unit_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_unit_conversions_to_unit_id` ON `product_unit_conversions` (`to_unit_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `product_barcodes` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `product_id` INTEGER NOT NULL,
            `barcode` TEXT NOT NULL,
            `label` TEXT,
            `is_primary` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_barcodes_product_id` ON `product_barcodes` (`product_id`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_product_barcodes_barcode` ON `product_barcodes` (`barcode`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `product_prices` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `product_id` INTEGER NOT NULL,
            `price_tier` TEXT NOT NULL,
            `unit_id` INTEGER,
            `price_paise` INTEGER NOT NULL,
            `min_qty_milli` INTEGER NOT NULL,
            `is_active` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`unit_id`) REFERENCES `product_units`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_prices_product_id` ON `product_prices` (`product_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_prices_unit_id` ON `product_prices` (`unit_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `product_batches` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `product_id` INTEGER NOT NULL,
            `batch_number` TEXT NOT NULL,
            `mfg_date` INTEGER,
            `expiry_date` INTEGER,
            `purchase_price_paise` INTEGER NOT NULL,
            `selling_price_paise` INTEGER NOT NULL,
            `mrp_paise` INTEGER NOT NULL,
            `available_qty_milli` INTEGER NOT NULL,
            `is_active` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_product_batches_product_id_batch_number` ON `product_batches` (`product_id`, `batch_number`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_product_batches_expiry_date` ON `product_batches` (`expiry_date`)")

        // 4. Inventory tables
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `stock_locations` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `code` TEXT NOT NULL,
            `is_default` INTEGER NOT NULL,
            `is_active` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_stock_locations_code` ON `stock_locations` (`code`)")

        db.execSQL("ALTER TABLE `stock_movements` RENAME TO `_v1_stock_movements`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `stock_movements` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `product_id` INTEGER NOT NULL,
            `batch_id` INTEGER,
            `location_id` INTEGER,
            `movement_type` TEXT NOT NULL,
            `quantity_milli` INTEGER NOT NULL,
            `previous_stock_milli` INTEGER NOT NULL,
            `new_stock_milli` INTEGER NOT NULL,
            `reference_type` TEXT,
            `reference_id` INTEGER,
            `reference_number` TEXT,
            `idempotency_key` TEXT,
            `movement_date` INTEGER NOT NULL,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`batch_id`) REFERENCES `product_batches`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
            FOREIGN KEY(`location_id`) REFERENCES `stock_locations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_product_id` ON `stock_movements` (`product_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_batch_id` ON `stock_movements` (`batch_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_location_id` ON `stock_movements` (`location_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_movements_movement_date` ON `stock_movements` (`movement_date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_stock_movements_idempotency_key` ON `stock_movements` (`idempotency_key`)")
        db.execSQL(
          """
          INSERT INTO `stock_movements` (
            `id`, `product_id`, `batch_id`, `location_id`, `movement_type`, `quantity_milli`,
            `previous_stock_milli`, `new_stock_milli`, `reference_type`, `reference_id`,
            `reference_number`, `idempotency_key`, `movement_date`, `notes`, `created_at`
          )
          SELECT `id`, `product_id`, NULL, NULL, `movement_type`, `quantity_delta_milli`,
            0, `quantity_delta_milli`, `reference_type`, `reference_id`,
            NULL, NULL, `created_at`, `notes`, `created_at`
          FROM `_v1_stock_movements`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_stock_movements`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `stock_adjustments` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `adjustment_number` TEXT NOT NULL,
            `product_id` INTEGER NOT NULL,
            `location_id` INTEGER,
            `adjustment_type` TEXT NOT NULL,
            `quantity_delta_milli` INTEGER NOT NULL,
            `reason` TEXT,
            `adjustment_date` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`location_id`) REFERENCES `stock_locations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_stock_adjustments_adjustment_number` ON `stock_adjustments` (`adjustment_number`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_adjustments_product_id` ON `stock_adjustments` (`product_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_adjustments_location_id` ON `stock_adjustments` (`location_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_adjustments_adjustment_date` ON `stock_adjustments` (`adjustment_date`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `stock_opening_balances` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `product_id` INTEGER NOT NULL,
            `location_id` INTEGER,
            `opening_qty_milli` INTEGER NOT NULL,
            `unit_cost_paise` INTEGER NOT NULL,
            `as_of_date` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`location_id`) REFERENCES `stock_locations`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_opening_balances_product_id` ON `stock_opening_balances` (`product_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_stock_opening_balances_location_id` ON `stock_opening_balances` (`location_id`)")

        // 5. Customers & Suppliers
        db.execSQL("ALTER TABLE `customers` RENAME TO `_v1_customers`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `customers` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `customer_name` TEXT NOT NULL,
            `phone` TEXT,
            `alternate_phone` TEXT,
            `email` TEXT,
            `address` TEXT,
            `city` TEXT,
            `state` TEXT,
            `pincode` TEXT,
            `gstin` TEXT,
            `opening_balance_paise` INTEGER NOT NULL,
            `current_balance_paise` INTEGER NOT NULL,
            `credit_limit_paise` INTEGER NOT NULL,
            `notes` TEXT,
            `is_active` INTEGER NOT NULL,
            `is_deleted` INTEGER NOT NULL,
            `deleted_at` INTEGER,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_customers_customer_name` ON `customers` (`customer_name`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_customers_phone` ON `customers` (`phone`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_customers_is_deleted_is_active` ON `customers` (`is_deleted`, `is_active`)")
        db.execSQL(
          """
          INSERT INTO `customers` (
            `id`, `customer_name`, `phone`, `alternate_phone`, `email`, `address`,
            `city`, `state`, `pincode`, `gstin`, `opening_balance_paise`, `current_balance_paise`,
            `credit_limit_paise`, `notes`, `is_active`, `is_deleted`, `deleted_at`, `created_at`, `updated_at`
          )
          SELECT `id`, `name`, `phone`, NULL, `email`, `billing_address`,
            NULL, NULL, NULL, `gstin`, `opening_balance_paise`, `opening_balance_paise`,
            0, NULL, 1, 0, NULL, `created_at`, `updated_at`
          FROM `_v1_customers`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_customers`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `customer_addresses` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `customer_id` INTEGER NOT NULL,
            `address_type` TEXT NOT NULL,
            `address_line` TEXT NOT NULL,
            `city` TEXT,
            `state` TEXT,
            `pincode` TEXT,
            `is_default` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_addresses_customer_id` ON `customer_addresses` (`customer_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `customer_ledger` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `customer_id` INTEGER NOT NULL,
            `entry_type` TEXT NOT NULL,
            `direction` TEXT NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `running_balance_paise` INTEGER NOT NULL,
            `reference_type` TEXT,
            `reference_id` INTEGER,
            `reference_number` TEXT,
            `idempotency_key` TEXT,
            `entry_date` INTEGER NOT NULL,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_customer_ledger_customer_id_entry_date` ON `customer_ledger` (`customer_id`, `entry_date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_customer_ledger_idempotency_key` ON `customer_ledger` (`idempotency_key`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `customer_opening_balances` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `customer_id` INTEGER NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `balance_type` TEXT NOT NULL,
            `as_of_date` INTEGER NOT NULL,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_customer_opening_balances_customer_id` ON `customer_opening_balances` (`customer_id`)")

        db.execSQL("ALTER TABLE `suppliers` RENAME TO `_v1_suppliers`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `suppliers` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `supplier_name` TEXT NOT NULL,
            `phone` TEXT,
            `alternate_phone` TEXT,
            `email` TEXT,
            `address` TEXT,
            `city` TEXT,
            `state` TEXT,
            `pincode` TEXT,
            `gstin` TEXT,
            `opening_balance_paise` INTEGER NOT NULL,
            `current_balance_paise` INTEGER NOT NULL,
            `notes` TEXT,
            `is_active` INTEGER NOT NULL,
            `is_deleted` INTEGER NOT NULL,
            `deleted_at` INTEGER,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suppliers_supplier_name` ON `suppliers` (`supplier_name`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suppliers_phone` ON `suppliers` (`phone`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_suppliers_is_deleted_is_active` ON `suppliers` (`is_deleted`, `is_active`)")
        db.execSQL(
          """
          INSERT INTO `suppliers` (
            `id`, `supplier_name`, `phone`, `alternate_phone`, `email`, `address`,
            `city`, `state`, `pincode`, `gstin`, `opening_balance_paise`, `current_balance_paise`,
            `notes`, `is_active`, `is_deleted`, `deleted_at`, `created_at`, `updated_at`
          )
          SELECT `id`, `name`, `phone`, NULL, `email`, `address`,
            NULL, NULL, NULL, `gstin`, `opening_balance_paise`, `opening_balance_paise`,
            NULL, 1, 0, NULL, `created_at`, `updated_at`
          FROM `_v1_suppliers`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_suppliers`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `supplier_addresses` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `supplier_id` INTEGER NOT NULL,
            `address_type` TEXT NOT NULL,
            `address_line` TEXT NOT NULL,
            `city` TEXT,
            `state` TEXT,
            `pincode` TEXT,
            `is_default` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`supplier_id`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplier_addresses_supplier_id` ON `supplier_addresses` (`supplier_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `supplier_ledger` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `supplier_id` INTEGER NOT NULL,
            `entry_type` TEXT NOT NULL,
            `direction` TEXT NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `running_balance_paise` INTEGER NOT NULL,
            `reference_type` TEXT,
            `reference_id` INTEGER,
            `reference_number` TEXT,
            `idempotency_key` TEXT,
            `entry_date` INTEGER NOT NULL,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`supplier_id`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_supplier_ledger_supplier_id_entry_date` ON `supplier_ledger` (`supplier_id`, `entry_date`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_supplier_ledger_idempotency_key` ON `supplier_ledger` (`idempotency_key`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `supplier_opening_balances` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `supplier_id` INTEGER NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `balance_type` TEXT NOT NULL,
            `as_of_date` INTEGER NOT NULL,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`supplier_id`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_supplier_opening_balances_supplier_id` ON `supplier_opening_balances` (`supplier_id`)")

        // 6. Sales tables
        db.execSQL("ALTER TABLE `sales_invoices` RENAME TO `_v1_sales_invoices`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `sales_invoices` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `invoice_number` TEXT NOT NULL,
            `invoice_type` TEXT NOT NULL,
            `invoice_date` INTEGER NOT NULL,
            `customer_id` INTEGER,
            `customer_name_snapshot` TEXT,
            `customer_phone_snapshot` TEXT,
            `customer_gstin_snapshot` TEXT,
            `customer_address_snapshot` TEXT,
            `subtotal_paise` INTEGER NOT NULL,
            `item_discount_paise` INTEGER NOT NULL,
            `invoice_discount_paise` INTEGER NOT NULL,
            `taxable_amount_paise` INTEGER NOT NULL,
            `cgst_amount_paise` INTEGER NOT NULL,
            `sgst_amount_paise` INTEGER NOT NULL,
            `igst_amount_paise` INTEGER NOT NULL,
            `cess_amount_paise` INTEGER NOT NULL,
            `round_off_paise` INTEGER NOT NULL,
            `grand_total_paise` INTEGER NOT NULL,
            `paid_amount_paise` INTEGER NOT NULL,
            `due_amount_paise` INTEGER NOT NULL,
            `payment_status` TEXT NOT NULL,
            `payment_method` TEXT NOT NULL,
            `notes` TEXT,
            `terms` TEXT,
            `status` TEXT NOT NULL,
            `is_cancelled` INTEGER NOT NULL,
            `cancelled_at` INTEGER,
            `cancellation_reason` TEXT,
            `idempotency_key` TEXT,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sales_invoices_invoice_number` ON `sales_invoices` (`invoice_number`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sales_invoices_idempotency_key` ON `sales_invoices` (`idempotency_key`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_customer_id` ON `sales_invoices` (`customer_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_invoice_date` ON `sales_invoices` (`invoice_date`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoices_payment_status` ON `sales_invoices` (`payment_status`)")
        db.execSQL(
          """
          INSERT INTO `sales_invoices` (
            `id`, `invoice_number`, `invoice_type`, `invoice_date`, `customer_id`,
            `customer_name_snapshot`, `customer_phone_snapshot`, `customer_gstin_snapshot`, `customer_address_snapshot`,
            `subtotal_paise`, `item_discount_paise`, `invoice_discount_paise`, `taxable_amount_paise`,
            `cgst_amount_paise`, `sgst_amount_paise`, `igst_amount_paise`, `cess_amount_paise`, `round_off_paise`,
            `grand_total_paise`, `paid_amount_paise`, `due_amount_paise`, `payment_status`, `payment_method`,
            `notes`, `terms`, `status`, `is_cancelled`, `cancelled_at`, `cancellation_reason`, `idempotency_key`,
            `created_at`, `updated_at`
          )
          SELECT `id`, `invoice_number`, 'TAX_INVOICE', `invoice_date`, `customer_id`,
            NULL, NULL, NULL, NULL,
            `subtotal_paise`, 0, `discount_paise`, (`subtotal_paise` - `discount_paise`),
            0, 0, 0, 0, 0,
            `total_paise`, `paid_paise`, (`total_paise` - `paid_paise`), 'UNPAID', 'CASH',
            `notes`, NULL, `status`, 0, NULL, NULL, NULL,
            `created_at`, `updated_at`
          FROM `_v1_sales_invoices`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_sales_invoices`")

        db.execSQL("ALTER TABLE `sales_invoice_items` RENAME TO `_v1_sales_invoice_items`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `sales_invoice_items` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `invoice_id` INTEGER NOT NULL,
            `product_id` INTEGER,
            `product_name_snapshot` TEXT NOT NULL,
            `sku_snapshot` TEXT,
            `hsn_snapshot` TEXT,
            `unit_snapshot` TEXT,
            `quantity_milli` INTEGER NOT NULL,
            `unit_price_paise` INTEGER NOT NULL,
            `discount_paise` INTEGER NOT NULL,
            `taxable_amount_paise` INTEGER NOT NULL,
            `gst_rate_bps` INTEGER NOT NULL,
            `cgst_amount_paise` INTEGER NOT NULL,
            `sgst_amount_paise` INTEGER NOT NULL,
            `igst_amount_paise` INTEGER NOT NULL,
            `cess_amount_paise` INTEGER NOT NULL,
            `total_amount_paise` INTEGER NOT NULL,
            FOREIGN KEY(`invoice_id`) REFERENCES `sales_invoices`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoice_items_invoice_id` ON `sales_invoice_items` (`invoice_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoice_items_product_id` ON `sales_invoice_items` (`product_id`)")
        db.execSQL(
          """
          INSERT INTO `sales_invoice_items` (
            `id`, `invoice_id`, `product_id`, `product_name_snapshot`, `sku_snapshot`, `hsn_snapshot`,
            `unit_snapshot`, `quantity_milli`, `unit_price_paise`, `discount_paise`, `taxable_amount_paise`,
            `gst_rate_bps`, `cgst_amount_paise`, `sgst_amount_paise`, `igst_amount_paise`, `cess_amount_paise`,
            `total_amount_paise`
          )
          SELECT `id`, `invoice_id`, `product_id`, `item_name`, NULL, NULL,
            NULL, `quantity_milli`, `unit_price_paise`, 0, (`line_total_paise` - `tax_paise`),
            `gst_rate_bps`, 0, 0, 0, 0, `line_total_paise`
          FROM `_v1_sales_invoice_items`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_sales_invoice_items`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `sales_invoice_taxes` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `invoice_id` INTEGER NOT NULL,
            `gst_rate_bps` INTEGER NOT NULL,
            `taxable_amount_paise` INTEGER NOT NULL,
            `cgst_amount_paise` INTEGER NOT NULL,
            `sgst_amount_paise` INTEGER NOT NULL,
            `igst_amount_paise` INTEGER NOT NULL,
            `cess_amount_paise` INTEGER NOT NULL,
            `total_tax_paise` INTEGER NOT NULL,
            FOREIGN KEY(`invoice_id`) REFERENCES `sales_invoices`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_invoice_taxes_invoice_id` ON `sales_invoice_taxes` (`invoice_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `sales_returns` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `return_number` TEXT NOT NULL,
            `original_invoice_id` INTEGER,
            `customer_id` INTEGER,
            `return_date` INTEGER NOT NULL,
            `subtotal_paise` INTEGER NOT NULL,
            `tax_paise` INTEGER NOT NULL,
            `total_paise` INTEGER NOT NULL,
            `refund_amount_paise` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `reason` TEXT,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`original_invoice_id`) REFERENCES `sales_invoices`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_sales_returns_return_number` ON `sales_returns` (`return_number`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_returns_original_invoice_id` ON `sales_returns` (`original_invoice_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_returns_customer_id` ON `sales_returns` (`customer_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_returns_return_date` ON `sales_returns` (`return_date`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `sales_return_items` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `sales_return_id` INTEGER NOT NULL,
            `invoice_item_id` INTEGER,
            `product_id` INTEGER,
            `product_name_snapshot` TEXT NOT NULL,
            `quantity_milli` INTEGER NOT NULL,
            `unit_price_paise` INTEGER NOT NULL,
            `tax_paise` INTEGER NOT NULL,
            `total_amount_paise` INTEGER NOT NULL,
            FOREIGN KEY(`sales_return_id`) REFERENCES `sales_returns`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`invoice_item_id`) REFERENCES `sales_invoice_items`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_return_items_sales_return_id` ON `sales_return_items` (`sales_return_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_return_items_invoice_item_id` ON `sales_return_items` (`invoice_item_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sales_return_items_product_id` ON `sales_return_items` (`product_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `quotations` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `quotation_number` TEXT NOT NULL,
            `customer_id` INTEGER,
            `quotation_date` INTEGER NOT NULL,
            `valid_until` INTEGER,
            `subtotal_paise` INTEGER NOT NULL,
            `discount_paise` INTEGER NOT NULL,
            `tax_paise` INTEGER NOT NULL,
            `grand_total_paise` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_quotations_quotation_number` ON `quotations` (`quotation_number`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_quotations_customer_id` ON `quotations` (`customer_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_quotations_quotation_date` ON `quotations` (`quotation_date`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `quotation_items` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `quotation_id` INTEGER NOT NULL,
            `product_id` INTEGER,
            `product_name_snapshot` TEXT NOT NULL,
            `hsn_snapshot` TEXT,
            `unit_snapshot` TEXT,
            `quantity_milli` INTEGER NOT NULL,
            `unit_price_paise` INTEGER NOT NULL,
            `discount_paise` INTEGER NOT NULL,
            `gst_rate_bps` INTEGER NOT NULL,
            `tax_paise` INTEGER NOT NULL,
            `total_amount_paise` INTEGER NOT NULL,
            FOREIGN KEY(`quotation_id`) REFERENCES `quotations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_quotation_items_quotation_id` ON `quotation_items` (`quotation_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_quotation_items_product_id` ON `quotation_items` (`product_id`)")

        // 7. Purchases
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `purchase_invoices` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `purchase_number` TEXT NOT NULL,
            `supplier_id` INTEGER,
            `supplier_name_snapshot` TEXT,
            `supplier_gstin_snapshot` TEXT,
            `purchase_date` INTEGER NOT NULL,
            `subtotal_paise` INTEGER NOT NULL,
            `discount_paise` INTEGER NOT NULL,
            `tax_paise` INTEGER NOT NULL,
            `cgst_amount_paise` INTEGER NOT NULL,
            `sgst_amount_paise` INTEGER NOT NULL,
            `igst_amount_paise` INTEGER NOT NULL,
            `total_amount_paise` INTEGER NOT NULL,
            `paid_amount_paise` INTEGER NOT NULL,
            `outstanding_amount_paise` INTEGER NOT NULL,
            `purchase_status` TEXT NOT NULL,
            `idempotency_key` TEXT,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            FOREIGN KEY(`supplier_id`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_purchase_invoices_purchase_number` ON `purchase_invoices` (`purchase_number`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_purchase_invoices_idempotency_key` ON `purchase_invoices` (`idempotency_key`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_invoices_supplier_id` ON `purchase_invoices` (`supplier_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_invoices_purchase_date` ON `purchase_invoices` (`purchase_date`)")
        db.execSQL(
          """
          INSERT OR IGNORE INTO `purchase_invoices` (
            `id`, `purchase_number`, `supplier_id`, `supplier_name_snapshot`, `supplier_gstin_snapshot`,
            `purchase_date`, `subtotal_paise`, `discount_paise`, `tax_paise`,
            `cgst_amount_paise`, `sgst_amount_paise`, `igst_amount_paise`,
            `total_amount_paise`, `paid_amount_paise`, `outstanding_amount_paise`,
            `purchase_status`, `idempotency_key`, `notes`, `created_at`, `updated_at`
          )
          SELECT `id`, `purchase_number`, `supplier_id`, NULL, NULL,
            `purchase_date`, `subtotal_paise`, 0, `tax_paise`,
            0, 0, 0, `total_paise`, `paid_paise`, (`total_paise` - `paid_paise`),
            `status`, NULL, NULL, `created_at`, `updated_at`
          FROM `purchases`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `purchases`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `purchase_invoice_items` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `purchase_id` INTEGER NOT NULL,
            `product_id` INTEGER,
            `product_name_snapshot` TEXT NOT NULL,
            `hsn_snapshot` TEXT,
            `unit_snapshot` TEXT,
            `quantity_milli` INTEGER NOT NULL,
            `purchase_rate_paise` INTEGER NOT NULL,
            `discount_paise` INTEGER NOT NULL,
            `taxable_amount_paise` INTEGER NOT NULL,
            `gst_rate_bps` INTEGER NOT NULL,
            `gst_amount_paise` INTEGER NOT NULL,
            `total_amount_paise` INTEGER NOT NULL,
            FOREIGN KEY(`purchase_id`) REFERENCES `purchase_invoices`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_invoice_items_purchase_id` ON `purchase_invoice_items` (`purchase_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_invoice_items_product_id` ON `purchase_invoice_items` (`product_id`)")
        db.execSQL(
          """
          INSERT OR IGNORE INTO `purchase_invoice_items` (
            `id`, `purchase_id`, `product_id`, `product_name_snapshot`, `hsn_snapshot`, `unit_snapshot`,
            `quantity_milli`, `purchase_rate_paise`, `discount_paise`, `taxable_amount_paise`,
            `gst_rate_bps`, `gst_amount_paise`, `total_amount_paise`
          )
          SELECT `id`, `purchase_id`, `product_id`, `item_name`, NULL, NULL,
            `quantity_milli`, `unit_cost_paise`, 0, (`line_total_paise` - `tax_paise`),
            `gst_rate_bps`, `tax_paise`, `line_total_paise`
          FROM `purchase_items`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `purchase_items`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `purchase_returns` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `return_number` TEXT NOT NULL,
            `original_purchase_id` INTEGER,
            `supplier_id` INTEGER,
            `return_date` INTEGER NOT NULL,
            `subtotal_paise` INTEGER NOT NULL,
            `tax_paise` INTEGER NOT NULL,
            `total_paise` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `reason` TEXT,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`original_purchase_id`) REFERENCES `purchase_invoices`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`supplier_id`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_purchase_returns_return_number` ON `purchase_returns` (`return_number`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_returns_original_purchase_id` ON `purchase_returns` (`original_purchase_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_returns_supplier_id` ON `purchase_returns` (`supplier_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_returns_return_date` ON `purchase_returns` (`return_date`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `purchase_return_items` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `purchase_return_id` INTEGER NOT NULL,
            `purchase_item_id` INTEGER,
            `product_id` INTEGER,
            `product_name_snapshot` TEXT NOT NULL,
            `quantity_milli` INTEGER NOT NULL,
            `unit_cost_paise` INTEGER NOT NULL,
            `tax_paise` INTEGER NOT NULL,
            `total_amount_paise` INTEGER NOT NULL,
            FOREIGN KEY(`purchase_return_id`) REFERENCES `purchase_returns`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`purchase_item_id`) REFERENCES `purchase_invoice_items`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL,
            FOREIGN KEY(`product_id`) REFERENCES `products`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_return_items_purchase_return_id` ON `purchase_return_items` (`purchase_return_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_return_items_purchase_item_id` ON `purchase_return_items` (`purchase_item_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_purchase_return_items_product_id` ON `purchase_return_items` (`product_id`)")

        // 8. Payments & Expenses
        db.execSQL("ALTER TABLE `payments` RENAME TO `_v1_payments`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `payments` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `payment_number` TEXT NOT NULL,
            `transaction_reference` TEXT,
            `payment_date` INTEGER NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `payment_direction` TEXT NOT NULL,
            `payment_method` TEXT NOT NULL,
            `customer_id` INTEGER,
            `supplier_id` INTEGER,
            `invoice_id` INTEGER,
            `purchase_id` INTEGER,
            `idempotency_key` TEXT,
            `notes` TEXT,
            `is_reversed` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`supplier_id`) REFERENCES `suppliers`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`invoice_id`) REFERENCES `sales_invoices`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT,
            FOREIGN KEY(`purchase_id`) REFERENCES `purchase_invoices`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_payment_number` ON `payments` (`payment_number`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_idempotency_key` ON `payments` (`idempotency_key`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_customer_id` ON `payments` (`customer_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_supplier_id` ON `payments` (`supplier_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_invoice_id` ON `payments` (`invoice_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_purchase_id` ON `payments` (`purchase_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payments_payment_date` ON `payments` (`payment_date`)")
        db.execSQL(
          """
          INSERT INTO `payments` (
            `id`, `payment_number`, `transaction_reference`, `payment_date`, `amount_paise`,
            `payment_direction`, `payment_method`, `customer_id`, `supplier_id`, `invoice_id`, `purchase_id`,
            `idempotency_key`, `notes`, `is_reversed`, `created_at`
          )
          SELECT `id`, ('PAY-V1-' || `id`), NULL, `payment_date`, `amount_paise`,
            CASE WHEN `party_type` = 'SUPPLIER' THEN 'OUTBOUND' ELSE 'INBOUND' END,
            `payment_mode`,
            CASE WHEN `party_type` = 'CUSTOMER' THEN `party_id` ELSE NULL END,
            CASE WHEN `party_type` = 'SUPPLIER' THEN `party_id` ELSE NULL END,
            NULL, NULL, NULL, `notes`, 0, `created_at`
          FROM `_v1_payments`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_payments`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `payment_allocations` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `payment_id` INTEGER NOT NULL,
            `target_type` TEXT NOT NULL,
            `target_id` INTEGER NOT NULL,
            `allocated_amount_paise` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`payment_id`) REFERENCES `payments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_allocations_payment_id` ON `payment_allocations` (`payment_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_allocations_target_type_target_id` ON `payment_allocations` (`target_type`, `target_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `payment_methods` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `code` TEXT NOT NULL,
            `display_name` TEXT NOT NULL,
            `is_active` INTEGER NOT NULL,
            `sort_order` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payment_methods_code` ON `payment_methods` (`code`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `payment_transactions` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `payment_id` INTEGER NOT NULL,
            `method_code` TEXT NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `reference_number` TEXT,
            `status` TEXT NOT NULL,
            `recorded_at` INTEGER NOT NULL,
            FOREIGN KEY(`payment_id`) REFERENCES `payments`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_transactions_payment_id` ON `payment_transactions` (`payment_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `expense_categories` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `name` TEXT NOT NULL,
            `description` TEXT,
            `is_active` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_expense_categories_name` ON `expense_categories` (`name`)")

        db.execSQL("ALTER TABLE `expenses` RENAME TO `_v1_expenses`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `expenses` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `title` TEXT NOT NULL,
            `category_id` INTEGER,
            `category_name` TEXT NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `payment_method` TEXT NOT NULL,
            `expense_date` INTEGER NOT NULL,
            `notes` TEXT,
            `is_deleted` INTEGER NOT NULL,
            `created_at` INTEGER NOT NULL,
            FOREIGN KEY(`category_id`) REFERENCES `expense_categories`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_category_id` ON `expenses` (`category_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_expense_date` ON `expenses` (`expense_date`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_is_deleted` ON `expenses` (`is_deleted`)")
        db.execSQL(
          """
          INSERT INTO `expenses` (
            `id`, `title`, `category_id`, `category_name`, `amount_paise`,
            `payment_method`, `expense_date`, `notes`, `is_deleted`, `created_at`
          )
          SELECT `id`, `title`, NULL, `category`, `amount_paise`,
            'CASH', `expense_date`, `notes`, 0, `created_at`
          FROM `_v1_expenses`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_expenses`")

        // 9. Accounting & System
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `cashbook_entries` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `entry_date` INTEGER NOT NULL,
            `entry_type` TEXT NOT NULL,
            `direction` TEXT NOT NULL,
            `amount_paise` INTEGER NOT NULL,
            `payment_method` TEXT NOT NULL,
            `reference_type` TEXT,
            `reference_id` INTEGER,
            `reference_number` TEXT,
            `notes` TEXT,
            `created_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cashbook_entries_entry_date` ON `cashbook_entries` (`entry_date`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_cashbook_entries_reference_type_reference_id` ON `cashbook_entries` (`reference_type`, `reference_id`)")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `daybook_entries` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `entry_date` INTEGER NOT NULL,
            `voucher_type` TEXT NOT NULL,
            `voucher_number` TEXT NOT NULL,
            `party_name` TEXT,
            `debit_paise` INTEGER NOT NULL,
            `credit_paise` INTEGER NOT NULL,
            `reference_type` TEXT,
            `reference_id` INTEGER,
            `created_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_daybook_entries_entry_date` ON `daybook_entries` (`entry_date`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_daybook_entries_reference_type_reference_id` ON `daybook_entries` (`reference_type`, `reference_id`)")

        db.execSQL("ALTER TABLE `audit_logs` RENAME TO `_v1_audit_logs`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `audit_logs` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `entity_type` TEXT NOT NULL,
            `entity_id` INTEGER,
            `operation_type` TEXT NOT NULL,
            `previous_value` TEXT,
            `new_value` TEXT,
            `summary` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_entity_type_entity_id` ON `audit_logs` (`entity_type`, `entity_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_created_at` ON `audit_logs` (`created_at`)")
        db.execSQL(
          """
          INSERT INTO `audit_logs` (
            `id`, `entity_type`, `entity_id`, `operation_type`, `previous_value`, `new_value`, `summary`, `created_at`
          )
          SELECT `id`, `entity_type`, `entity_id`, `action`, NULL, NULL, `summary`, `created_at`
          FROM `_v1_audit_logs`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_audit_logs`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `app_settings` (
            `setting_key` TEXT NOT NULL,
            `setting_value` TEXT NOT NULL,
            `updated_at` INTEGER NOT NULL,
            PRIMARY KEY(`setting_key`)
          )
          """.trimIndent()
        )

        db.execSQL("ALTER TABLE `backup_history` RENAME TO `_v1_backup_history`")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `backup_history` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `file_name` TEXT NOT NULL,
            `file_path` TEXT NOT NULL,
            `size_bytes` INTEGER NOT NULL,
            `is_encrypted` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `created_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_backup_history_created_at` ON `backup_history` (`created_at`)")
        db.execSQL(
          """
          INSERT INTO `backup_history` (
            `id`, `file_name`, `file_path`, `size_bytes`, `is_encrypted`, `status`, `created_at`
          )
          SELECT `id`, `file_name`, `file_path`, `size_bytes`, 0, 'COMPLETED', `created_at`
          FROM `_v1_backup_history`
          """.trimIndent()
        )
        db.execSQL("DROP TABLE IF EXISTS `_v1_backup_history`")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `deleted_records` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `entity_type` TEXT NOT NULL,
            `entity_id` INTEGER NOT NULL,
            `snapshot_json` TEXT NOT NULL,
            `reason` TEXT,
            `deleted_at` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_deleted_records_entity_type_entity_id` ON `deleted_records` (`entity_type`, `entity_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_deleted_records_deleted_at` ON `deleted_records` (`deleted_at`)")

        seedSystemDefaults(db, now, includeV3Columns = false)
        db.execSQL("PRAGMA foreign_keys = ON;")
        AppLogger.d(TAG, "SQLite migration v1 -> v2 completed cleanly")
      }
    }

  val MIGRATION_2_3: Migration =
    object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        AppLogger.d(TAG, "Starting non-destructive SQLite migration v2 -> v3")
        val now = System.currentTimeMillis()
        db.execSQL("PRAGMA foreign_keys = OFF;")

        db.execSQL("ALTER TABLE `businesses` ADD COLUMN `logo_uri` TEXT")
        db.execSQL("ALTER TABLE `products` ADD COLUMN `image_uri` TEXT")
        db.execSQL("ALTER TABLE `products` ADD COLUMN `is_tax_inclusive` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `products` ADD COLUMN `track_expiry` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `products` ADD COLUMN `low_stock_reviewed_at` INTEGER")
        db.execSQL("ALTER TABLE `product_units` ADD COLUMN `is_custom` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `sales_invoices` ADD COLUMN `due_date` INTEGER")
        db.execSQL("ALTER TABLE `customers` ADD COLUMN `reminders_paused` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `customers` ADD COLUMN `excluded_from_reminders` INTEGER NOT NULL DEFAULT 0")

        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `payment_reminders` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `customer_id` INTEGER NOT NULL,
            `invoice_id` INTEGER,
            `scheduled_at` INTEGER NOT NULL,
            `channel` TEXT NOT NULL,
            `reminder_type` TEXT NOT NULL,
            `status` TEXT NOT NULL,
            `message` TEXT,
            `is_paused` INTEGER NOT NULL,
            `next_reminder_at` INTEGER,
            `idempotency_key` TEXT,
            `completed_at` INTEGER,
            `created_at` INTEGER NOT NULL,
            `updated_at` INTEGER NOT NULL,
            FOREIGN KEY(`customer_id`) REFERENCES `customers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(`invoice_id`) REFERENCES `sales_invoices`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
          )
          """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_reminders_customer_id` ON `payment_reminders` (`customer_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_reminders_invoice_id` ON `payment_reminders` (`invoice_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_reminders_scheduled_at` ON `payment_reminders` (`scheduled_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_reminders_status` ON `payment_reminders` (`status`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_payment_reminders_idempotency_key` ON `payment_reminders` (`idempotency_key`)")

        seedStandardUnits(db, now)
        db.execSQL("PRAGMA foreign_keys = ON;")
        AppLogger.d(TAG, "SQLite migration v2 -> v3 completed cleanly")
      }
    }

  val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3)

  fun seedSystemDefaults(
    db: SupportSQLiteDatabase,
    timestamp: Long = System.currentTimeMillis(),
    includeV3Columns: Boolean = true,
  ) {
    db.execSQL(
      """
      INSERT OR IGNORE INTO `business_settings`
      (`id`, `allow_negative_stock`, `default_gst_inclusive`, `low_stock_alert_enabled`, `enable_round_off`, `currency_code`, `timezone`, `updated_at`)
      VALUES (${AppConstants.SINGLE_BUSINESS_ID}, 0, 0, 1, 1, '${AppConstants.DEFAULT_CURRENCY_CODE}', '${AppConstants.DEFAULT_TIMEZONE}', $timestamp)
      """.trimIndent()
    )
    db.execSQL(
      """
      INSERT OR IGNORE INTO `business_tax_settings`
      (`id`, `is_gst_registered`, `gstin`, `state_code`, `state_name`, `composition_scheme`, `cess_enabled`, `updated_at`)
      VALUES (${AppConstants.SINGLE_BUSINESS_ID}, 0, NULL, NULL, NULL, 0, 0, $timestamp)
      """.trimIndent()
    )
    db.execSQL(
      """
      INSERT OR IGNORE INTO `invoice_settings`
      (`id`, `invoice_prefix`, `next_invoice_number`, `quotation_prefix`, `next_quotation_number`, `purchase_prefix`, `next_purchase_number`, `default_terms`, `default_notes`, `show_hsn_column`, `updated_at`)
      VALUES (${AppConstants.SINGLE_BUSINESS_ID}, 'DKD-', 1, 'QTN-', 1, 'PUR-', 1, 'Goods once sold will not be taken back without original invoice.', 'Thank you for your business!', 1, $timestamp)
      """.trimIndent()
    )
    db.execSQL(
      """
      INSERT OR IGNORE INTO `stock_locations` (`id`, `name`, `code`, `is_default`, `is_active`, `created_at`)
      VALUES (1, 'Main Store', 'MAIN', 1, 1, $timestamp)
      """.trimIndent()
    )

    val methods =
      listOf(
        Triple("CASH", "Cash", 1),
        Triple("UPI", "UPI", 2),
        Triple("BANK_TRANSFER", "Bank Transfer", 3),
        Triple("CARD", "Card", 4),
        Triple("CREDIT", "Credit", 5),
        Triple("OTHER", "Other", 6),
      )
    methods.forEach { (code, name, order) ->
      db.execSQL(
        "INSERT OR IGNORE INTO `payment_methods` (`code`, `display_name`, `is_active`, `sort_order`) VALUES ('$code', '$name', 1, $order)"
      )
    }

    listOf("Rent", "Electricity & Utilities", "Staff Salary", "Transport & Freight", "Office Supplies", "Miscellaneous")
      .forEach { category ->
        db.execSQL(
          "INSERT OR IGNORE INTO `expense_categories` (`name`, `description`, `is_active`, `created_at`) VALUES ('$category', NULL, 1, $timestamp)"
        )
      }

    if (includeV3Columns) {
      seedStandardUnits(db, timestamp)
    }
  }

  fun seedStandardUnits(db: SupportSQLiteDatabase, timestamp: Long = System.currentTimeMillis()) {
    val units =
      listOf(
        "Pieces" to "PCS",
        "Kilogram" to "KG",
        "Gram" to "GM",
        "Litre" to "LTR",
        "Millilitre" to "ML",
        "Metre" to "MTR",
        "Centimetre" to "CM",
        "Box" to "BOX",
        "Packet" to "PKT",
        "Dozen" to "DOZ",
        "Bundle" to "BDL",
      )
    units.forEach { (name, shortName) ->
      db.execSQL(
        """
        INSERT OR IGNORE INTO `product_units` (`name`, `short_name`, `is_custom`, `created_at`)
        VALUES ('$name', '$shortName', 0, $timestamp)
        """.trimIndent()
      )
      db.execSQL(
        "UPDATE `product_units` SET `is_custom` = 0 WHERE `short_name` = '$shortName'"
      )
    }
  }
}
