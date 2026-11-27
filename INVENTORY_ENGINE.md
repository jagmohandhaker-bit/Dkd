# DKD Billing — Inventory Engine

Implemented in `StockService`, `InventoryRepositoryImpl`, `ProductRepositoryImpl`, `InvoiceRepositoryImpl`, and `PurchaseRepositoryImpl`.

---

## 1. Core Principles

1. **Single Source of Mutating Truth:** `products.current_stock_milli` is never edited directly by generic product updates. Every quantity change flows through `StockService.recordMovementInTransaction(...)` inside an active Room transaction.
2. **Auditability:** Every mutation records an immutable row in `stock_movements` capturing `previous_stock_milli`, signed `quantity_milli` delta, `new_stock_milli`, `movement_type`, `reference_type`, `reference_id`, `reference_number`, and `location_id`.
3. **Milli-Unit Precision:** Quantities are stored in milli-units (`1000L = 1.000` unit) to support fractional weights/volumes cleanly without floating-point drift.

---

## 2. Supported Movement Types

| Movement Type | Direction | Trigger |
|---|---|---|
| `OPENING_STOCK` | `+` | Product creation with opening stock or `InventoryRepository.recordOpeningStock` |
| `PURCHASE` | `+` | `PurchaseRepository.createPurchase` |
| `SALE` | `-` | `InvoiceRepository.createInvoice` |
| `SALES_RETURN` | `+` | `InvoiceRepository.createSalesReturn` |
| `PURCHASE_RETURN` | `-` | `PurchaseRepository.createPurchaseReturn` |
| `STOCK_IN` | `+` | Manual stock addition or invoice cancellation reversal |
| `STOCK_OUT` | `-` | Manual stock removal |
| `ADJUSTMENT` | `+/-` | Physical stock audit corrections via `InventoryRepository.adjustStock` |
| `DAMAGED_STOCK` | `-` | Damaged / expired write-offs |

---

## 3. Negative Stock Protection & Atomic Rollback

- `business_settings.allow_negative_stock` defaults to `false`.
- Whenever a tracked product (`track_inventory = true`) has `newStockMilli < 0` and `allow_negative_stock = false`, `StockService` throws `IllegalStateException`.
- Because `StockService` runs inside the caller's Room `withTransaction` block, any insufficient-stock error **atomically rolls back** the entire parent operation (sales invoice header, invoice items, tax summary, ledger entries, and prior stock deductions on multi-line bills).

---

## 4. Multi-Barcode, Batches & Deletion Restrictions

- Products support an optional primary barcode on `products.barcode` plus unlimited unique secondary barcodes in `product_barcodes`. Products without barcodes are fully supported (`barcode = NULL`).
- Optional `product_batches` store batch number, manufacturing/expiry dates, batch prices, and batch `available_qty_milli`.
- **Safe Deletion:** `ProductRepository.deleteProduct` rejects deletion if a product is referenced by `sales_invoice_items`, `purchase_invoice_items`, or `stock_movements`. Unreferenced products are soft-deleted and archived in `deleted_records`.
