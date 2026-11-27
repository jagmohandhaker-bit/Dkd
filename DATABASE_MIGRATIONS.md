# DKD Billing — Database Migrations

## Version History

| Version | Release Stage | Summary | Destructive? |
|---|---|---|---|
| **v1** | Prompt 01 | 15 foundation tables (`business_profiles`, `categories`, `units`, `products`, `customers`, `suppliers`, `sales_invoices`, `sales_invoice_items`, `purchases`, `purchase_items`, `payments`, `expenses`, `stock_movements`, `audit_logs`, `backup_history`) | No |
| **v2** | Prompt 02 | Full 46-table normalized billing, inventory, GST, multi-barcode, tiered pricing, batch, ledger, cashbook/daybook, and settings schema | **No (100% Data Preserving)** |

---

## Migration Strategy (`MIGRATION_1_2`)

Implemented in `com.example.data.database.MigrationService.MIGRATION_1_2`:

1. **Zero Data Loss:** Never executes `fallbackToDestructiveMigration()`. All v1 tables are preserved and migrated cleanly into v2 structures:
   - `business_profiles` → `businesses` (and synced into `business_tax_settings`)
   - `categories` → `product_categories`
   - `units` → `product_units`
   - `products` → rebuilt with new columns (`mrp_paise`, `opening_stock_milli`, `current_stock_milli`, `minimum_stock_milli`, `maximum_stock_milli`, `track_inventory`, `is_deleted`, `deleted_at`) while preserving `id`, `name`, `sku`, `barcode`, prices, `gst_rate_bps`, and stock quantities.
   - `customers` & `suppliers` → upgraded with address breakdown, `current_balance_paise`, `credit_limit_paise`, and soft-delete fields while preserving `opening_balance_paise`.
   - `sales_invoices` & `sales_invoice_items` → upgraded with tax split columns, `due_amount_paise`, `payment_status`, and snapshot columns.
   - `purchases` & `purchase_items` → migrated into `purchase_invoices` and `purchase_invoice_items`.
   - `payments`, `expenses`, `stock_movements`, `audit_logs`, `backup_history` → upgraded in place with new foreign keys, allocations, and indexes.
2. **Idempotent System Seeding (`MigrationService.seedSystemDefaults`)**:
   - Seeds `business_settings`, `business_tax_settings`, `invoice_settings`, default `stock_locations` (`MAIN`), `payment_methods`, `product_units`, and default `expense_categories` using `INSERT OR IGNORE`.
3. **Integrity Enforcement**:
   - After schema upgrade, `PRAGMA foreign_keys = ON;` is restored and `DatabaseService.verifyIntegrity()` validates both `PRAGMA integrity_check` and `PRAGMA foreign_key_check`.
