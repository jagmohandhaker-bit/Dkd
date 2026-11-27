# DKD Billing — Ledger & Payment Allocation System

Implemented in `LedgerService`, `LedgerRepositoryImpl`, `CustomerRepositoryImpl`, `SupplierRepositoryImpl`, `InvoiceRepositoryImpl`, `PurchaseRepositoryImpl`, and `PaymentRepositoryImpl`.

---

## 1. Accounting Sign Conventions

### Customer Ledger (`customer_ledger`) — Receivable Perspective
- **Positive balance (`current_balance_paise > 0`)**: Customer owes the business (Receivable).
- **`DEBIT` entries** (`OPENING_BALANCE`, `SALE`, debit `ADJUSTMENT`): Increase customer balance (`+amount_paise`).
- **`CREDIT` entries** (`RECEIPT`, `SALES_RETURN`, credit `ADJUSTMENT`): Decrease customer balance (`-amount_paise`).

### Supplier Ledger (`supplier_ledger`) — Payable Perspective
- **Positive balance (`current_balance_paise > 0`)**: Business owes the supplier (Payable).
- **`CREDIT` entries** (`OPENING_BALANCE`, `PURCHASE`, credit `ADJUSTMENT`): Increase supplier balance (`+amount_paise`).
- **`DEBIT` entries** (`PAYMENT`, `PURCHASE_RETURN`, debit `ADJUSTMENT`): Decrease supplier balance (`-amount_paise`).

---

## 2. Running Balances & Idempotency

- Every ledger insert runs inside an atomic SQLite transaction, reads the party's current authoritative `current_balance_paise`, computes `running_balance_paise`, inserts the immutable ledger row, and updates `customers.current_balance_paise` (or `suppliers.current_balance_paise`).
- Unique `idempotency_key` indexes on `customer_ledger`, `supplier_ledger`, `sales_invoices`, `purchase_invoices`, `payments`, and `stock_movements` guarantee that retrying a failed or duplicate request returns the already-recorded row without double-posting balances.

---

## 3. Payment Allocations (`payments` & `payment_allocations`)

- Payments support Cash, UPI, Bank Transfer, Card, Credit, and Other (`payment_methods`).
- A single payment can settle:
  - One invoice in full (`PAID`),
  - A partial amount on an invoice (`PARTIAL`), leaving the remaining balance in `due_amount_paise`, or
  - Multiple invoices simultaneously via multiple rows in `payment_allocations`.
- Over-allocating beyond an invoice's `due_amount_paise` or a purchase's `outstanding_amount_paise` throws a validation error and rolls back the transaction.
- All financial payments automatically emit matching `cashbook_entries`, `daybook_entries`, and `audit_logs`.
