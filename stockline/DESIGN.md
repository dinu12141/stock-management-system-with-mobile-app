# Stockline design

Status: implementation plan approved on 2026-11-30. See [implementation plan](IMPLEMENTATION_PLAN.md) for delivery and [decision log](DECISIONS.md) for confirmed requirements and open rules.

## Scope and architecture

Stockline has a cloud-hosted Next.js and TypeScript Web Admin for desktop browsers, a shared NestJS API backed by PostgreSQL, and a native Kotlin and Jetpack Compose Android Field Sales app with Room. The Android APK is the installable app deliverable. The API is the sole writer of the shared database and enforces authorization. The Android app uses Room for cached customers and assigned stock, drafts, confirmed local receipts, and a durable synchronization queue.

| Web Admin MVP | Android MVP |
| --- | --- |
| Admin sign-in and officer account creation | Sign in with an admin-created account and prepare the device online |
| Catalog import from Excel or CSV for roughly 20,000 items and direct warehouse stock intake | View and sell only stock assigned to the signed-in officer through an officer or van allocation |
| Transfer stock from warehouse to an officer or van and inspect stock movements | New Sale → Find or Register Customer → Select Quantities → Payment → Confirm & Print |
| View customers, invoices, payments, outstanding amounts, collections and linked returns | Register and find customers by shop name, customer name or phone, using cached records offline |
| Daily, monthly and officer-wise reports | Confirm and print cash or credit sales, including an optional down payment, with or without signal after setup |

Catalog edits, prices, allocations and stock adjustments are admin-controlled. Collection and return ownership and their offline scope are pending business decisions. The offline sale and Bluetooth receipt are mandatory MVP behavior.

## Stock and offline authority

1. An officer signs in and provisions the device online before field use. The device downloads its authorized allocation, assigned catalog and prices, customer cache, and receipt-number allotment. Show the last successful sync and remaining sellable stock.
2. The server reserves quantities for a single device against an officer or van allocation. Use one active billing device per officer for the MVP proposal, with exclusive reservations per device even where vans are involved. A transfer reserves or moves inventory in one server transaction. The server distinguishes total assigned stock from quantities committed to a device and unavailable for reassignment.
3. The device can sell only within its remaining reservation using the issued price snapshot. Pending sales reduce local availability immediately. The server consumes the same reservation on posting. Refresh reconciles server receipts and reservation balances with unresolved local sales so a missed acknowledgement cannot deduct the quantity twice.
4. The server keeps issued quantities reserved until the device has synchronized and released them through an acknowledged closeout, or an admin completes a documented recovery after a device is lost. A disabled or expired device stops creating new sales once it learns of the change or reaches its approved offline authorization limit. Previously printed receipts still have a controlled reconciliation path. Offline duration, van sharing and recovery rules require approval.
5. Use a stable client-generated sale ID plus a server-issued device receipt-number range or namespace as the proposed numbering model. Assign the number once, persist it with the sale, and preserve the printed reference after sync. Require available authorized stock and a receipt number before confirmation.

## Confirm, print and synchronize

| Situation | Expected behavior |
| --- | --- |
| Confirm starts | Under a Room transaction, freeze the customer reference, item and price snapshots, payment details, officer, location data available under the agreed policy, stable sale ID and receipt number. Reserve the local quantity once and persist the exact command before any API request. Repeated confirmation of the same draft reuses that command. |
| API acknowledges a successful commit | The PostgreSQL transaction has recorded the invoice, lines, initial payment when applicable, stock movements and reservation consumption together. Update the device record and send the stored receipt to the printer. |
| API is unreachable or the response is lost | Finalize the stored sale locally in Room and mark it pending sync before printing. The already reserved stock, receipt number, sale ID and payload stay the same even if the server had committed before the response failed. A definitive business rejection received before local confirmation is shown to the officer for correction. |
| Connectivity returns | A durable queue waits for usable connectivity and credentials, resolves customer dependencies, and retries the same command. PostgreSQL enforces a unique sale ID and receipt number. An exact replay returns the existing result. Reuse of a sale ID with changed business data is flagged. |
| Sync raises a business conflict | Keep the original receipt and local sale, retain supporting data, and show an actionable reconciliation status. Admin records the resolution with an audit trail. Stock corrections, refunds or credit adjustments are explicit transactions. |
| Bluetooth fails or the app restarts during printing | Keep the confirmed sale and stored receipt. The officer can retry or reprint from receipt history without posting a sale again. Record print attempts and show uncertainty when the printer cannot confirm output. |

Use the server as the authority for shared stock and reports. Show pending, synced and needs-review status on the phone. Reports include server-posted transactions and use the approved business date. Pending offline sales appear on Web Admin after the API receives them.

## Data model

| Entities | Purpose |
| --- | --- |
| User, OfficerProfile, DeviceRegistration, Van | Admin and officer roles, device identity, officer ownership and assignment |
| Product, ImportBatch, ImportRowError | Unique catalog identifier, item details, validation and import audit |
| StockLocation, StockTransfer, StockMovement, StockBalance, DeviceStockReservation | Warehouse, officer or van stock, auditable ledger, transactional balances and device allowance |
| Customer, CustomerAlias | Shop name, customer name, phone and area/address, plus links from offline customer IDs to the canonical customer |
| Invoice, InvoiceLine, ReceiptNumberAllocation | Stable sale identity, printed receipt number, quantities, unit prices, customer, officer, van or stock source, location and sale time |
| Payment, PaymentAllocation | Initial cash or down payment, later collection and amount applied to an invoice |
| Return, ReturnLine | Original invoice lines, returned quantities, sellable or damaged disposition, and approved refund or credit |
| SyncConflict, AuditEvent | Review state and administrative decisions |

Store money with fixed precision and preserve historical receipt data. Record a sale's occurrence time and server posting time. Returns validate cumulative quantities against the original invoice lines. Sellable and damaged returns post to their respective stock locations or states. The Android database also keeps the local draft, finalized receipt, pending commands and print attempt state.

## API boundaries and permissions

Version the shared API and publish an OpenAPI contract from the backend. Both repos use the same contract and verify compatibility before release. These are proposed endpoint groups.

| API group | Admin | Officer |
| --- | --- | --- |
| `/v1/auth`, `/v1/officers`, `/v1/devices` | Sign in, create or disable officers, manage device enrollment | Sign in and enroll an authorized device |
| `/v1/products`, `/v1/imports`, `/v1/stock`, `/v1/transfers` | Manage products, run imports, receive and transfer stock, view ledger | Read only the assigned stock and billable product snapshot through mobile access |
| `/v1/mobile/bootstrap`, `/v1/mobile/changes` | Inspect device and sync status where available | Download own reservation, allowed customer data, receipt numbers and updates |
| `/v1/customers` | Search and manage customers, resolve duplicates | Search assigned or otherwise authorized customers and register customers |
| `/v1/sales` | Inspect invoices and resolve exceptions | Post and read own authorized sales, including queued offline confirmations |
| `/v1/collections`, `/v1/returns` | Inspect and manage operation according to approved rules | Create or read within approved officer scope |
| `/v1/reports` | View daily, monthly and officer-wise reports | Access limited to operational views granted to the officer |

Resolve officer and device identity from authenticated credentials and active enrollment. Validate resource ownership, issued quantities, pricing, receipt number, replay identity, payment totals and return limits on the server. Minimize locally cached customer data, and keep credentials and signing keys out of source control.

## UI references

Figma MCP provided Web Admin screen metadata and the Create Sales Officer screenshot. The local account slice adapts that layout and the named sign-in and officer-list frames. Visual comparison for the latter two screens is pending because the screenshot quota was reached. Request selected screen links while preparing additional screens or a PNG if screen access is blocked. Confirm business rules separately from the visual reference.

- [Web Admin Figma](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR?node-id=0-1)
- [Android app Figma](https://www.figma.com/design/WbGbwbtbC8pTQo7Q5XINwm?node-id=0-1)
