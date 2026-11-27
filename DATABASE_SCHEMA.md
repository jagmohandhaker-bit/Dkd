# DKD Billing — Database Schema (v2)

**Database Engine:** SQLite via Android Room (`DkdDatabase`, `version = 2`)  
**Total Normalized Tables:** 46  
**Foreign Keys:** Enforced via `PRAGMA foreign_keys = ON;` on every database connection  
**Monetary Precision:** Integer paise (`Long`, ₹1.00 = `100L`)  
**Quantity Precision:** Milli-units (`Long`, 1.000 = `1000L`)  
**Tax Rate Precision:** Basis points (`Int`, 18.00% = `1800`)

---

## 1. Business Domain (4 Tables)
1. `businesses` — Single-business profile (`id = 1`, business/owner name, phone, address, GST registration, GSTIN, currency/country/timezone).
2. `business_settings` — Operational flags (`allow_negative_stock`, `default_gst_inclusive`, `low_stock_alert_enabled`, `enable_round_off`).
3. `business_tax_settings` — Tax configuration (`is_gst_registered`, `gstin`, `state_code`, `state_name`, `composition_scheme`, `cess_enabled`).
4. `invoice_settings` — Auto-numbering prefixes/counters (`invoice_prefix`, `next_invoice_number`, `quotation_prefix`, `purchase_prefix`, terms, notes).

## 2. Products Domain (7 Tables)
5. `product_categories` — Unique product categories (`name` unique).
6. `product_units` — Measurement units (`short_name` unique, seeded defaults: `PCS`, `KG`, `LTR`, `BOX`, `MTR`).
7. `products` — Core item master (`product_name`, unique nullable `sku`, unique nullable `barcode`, `category_id`, `unit_id`, `hsn_code`, prices in paise, `gst_rate_bps`, `opening_stock_milli`, `current_stock_milli`, `minimum_stock_milli`, `maximum_stock_milli`, `track_inventory`, soft-delete flags).
8. `product_unit_conversions` — Multi-unit conversion factors per product (`from_unit_id`, `to_unit_id`, `conversion_factor_milli`).
9. `product_barcodes` — Multiple unique barcodes per product (`barcode` unique).
10. `product_prices` — Tiered pricing (`RETAIL`, `WHOLESALE`, `CUSTOM`, `min_qty_milli`).
11. `product_batches` — Batch/expiry tracking (`(product_id, batch_number)` unique, `mfg_date`, `expiry_date`, `available_qty_milli`).

## 3. Inventory Domain (4 Tables)
12. `stock_locations` — Warehouse/store locations (seeded default: `MAIN`).
13. `stock_movements` — Immutable stock ledger (`product_id`, `batch_id`, `location_id`, `movement_type`, `quantity_milli`, `previous_stock_milli`, `new_stock_milli`, unique `idempotency_key`).
14. `stock_adjustments` — Explicit adjustment vouchers (`adjustment_number` unique).
15. `stock_opening_balances` — Initial stock balance audit records (`opening_qty_milli`, `unit_cost_paise`, `as_of_date`).

## 4. Customers Domain (4 Tables)
16. `customers` — Customer master (`customer_name`, `phone`, `gstin`, `opening_balance_paise`, `current_balance_paise`, `credit_limit_paise`, soft-delete flags).
17. `customer_addresses` — Billing/shipping addresses (`customer_id` FK).
18. `customer_ledger` — Running balance ledger (`entry_type`, `direction`, `amount_paise`, `running_balance_paise`, unique `idempotency_key`).
19. `customer_opening_balances` — One-to-one opening balance record (`customer_id` unique FK).

## 5. Suppliers Domain (4 Tables)
20. `suppliers` — Supplier master (`supplier_name`, `phone`, `gstin`, `opening_balance_paise`, `current_balance_paise`, soft-delete flags).
21. `supplier_addresses` — Supplier billing/dispatch addresses (`supplier_id` FK).
22. `supplier_ledger` — Running payable ledger (`entry_type`, `direction`, `amount_paise`, `running_balance_paise`, unique `idempotency_key`).
23. `supplier_opening_balances` — One-to-one opening balance record (`supplier_id` unique FK).

## 6. Sales Domain (7 Tables)
24. `sales_invoices` — Immutable sales headers with customer snapshots, exact tax totals, `round_off_paise`, `grand_total_paise`, `paid_amount_paise`, `due_amount_paise`, `payment_status`, cancellation metadata, unique `invoice_number`, unique `idempotency_key`.
25. `sales_invoice_items` — Line items with product/HSN/SKU snapshots, tax breakdown, and `RESTRICT` FK to `products`.
26. `sales_invoice_taxes` — GST slab-wise summary rows per invoice.
27. `sales_returns` — Credit notes / sales return headers.
28. `sales_return_items` — Returned item quantities and tax/total values.
29. `quotations` — Estimates / quotations.
30. `quotation_items` — Quotation line items.

## 7. Purchases Domain (4 Tables)
31. `purchase_invoices` — Purchase bills with supplier snapshots, GST totals, `paid_amount_paise`, `outstanding_amount_paise`, unique `purchase_number`, unique `idempotency_key`.
32. `purchase_invoice_items` — Purchased items with `RESTRICT` FK to `products`.
33. `purchase_returns` — Debit notes / purchase return headers.
34. `purchase_return_items` — Returned purchase items.

## 8. Payments Domain (4 Tables)
35. `payments` — Inbound/outbound payment headers (`payment_number` unique, `idempotency_key` unique).
36. `payment_allocations` — Many-to-many allocations linking a payment to one or more `SALES_INVOICE` or `PURCHASE_INVOICE` rows.
37. `payment_methods` — Seeded methods (`CASH`, `UPI`, `BANK_TRANSFER`, `CARD`, `CREDIT`, `OTHER`).
38. `payment_transactions` — Method-level tender breakdown rows.

## 9. Expenses Domain (2 Tables)
39. `expense_categories` — Seeded categories (`Rent`, `Electricity & Utilities`, `Transport & Freight`, `Salaries`, `Office Supplies`).
40. `expenses` — Recorded operating expenses with soft-delete flag.

## 10. Accounting Domain (3 Tables)
41. `cashbook_entries` — Cash/bank inflow and outflow entries (`direction` `IN` / `OUT`).
42. `daybook_entries` — Chronological voucher register across sales, purchases, payments, receipts, and expenses.
43. `audit_logs` — Sanitized audit trail (`entity_type`, `entity_id`, `operation_type`, `previous_value`, `new_value`, `summary`).

## 11. System Domain (3 Tables)
44. `app_settings` — Database-level key-value configuration store.
45. `backup_history` — Local backup archive metadata log.
46. `deleted_records` — Soft-deleted JSON snapshots for recovery/auditing.
