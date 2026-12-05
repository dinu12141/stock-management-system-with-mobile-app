# Stockline decision log

## Confirmed

| Decision | Outcome |
| --- | --- |
| Repository topology | Two repos. `stockline` holds Web Admin and the shared API. `stockline-android` holds the standalone Android app and APK workflow. |
| Client distribution | The desktop admin interface is cloud-hosted and opened in a browser. The Android Field Sales app is the installable app and is delivered as an APK. The plan includes building the Web Admin and API that support the Android app. |
| Offline billing | An officer must be able to confirm a sale and print a receipt with no signal. The plan uses a durable local sale followed by backend synchronization. Online confirmations wait for the successful server commit before printing. |
| Project workflow | Use an agentic SDLC. Keep technical documentation and code in English. Build in small integrated phases and report verification, mocks and hardware dependencies. |
| Implementation approval | The user explicitly approved the implementation plan on 2026-11-30. Local repo setup and phased development are authorized. The cloud provider and staging deployment destination are open. |
| Online billing defaults | The user delegated implementation choices. Use one admin-set LKR price per SKU, validated by the API and snapshotted on the invoice. Admins post later collections and returns. Returns go to the original van, with sellable and damaged stock tracked separately. Refunds apply only for the amount exceeding the outstanding balance. Reports use Asia/Colombo posting dates. |
| Catalog imports | A matching SKU updates the name and any supplied barcode or category. Imported updates preserve pack size, selling price and stock. Add stock records inventory separately. |

## Open rules

Resolve one business question at a time. Defaults below are proposals.

| Topic | Decision needed | Proposed starting point |
| --- | --- | --- |
| Printer and phone | Printer make/model, target Android phone, paper width, and required languages or characters | Confirm the printer model first and prove output on the actual hardware. |
| Officer account setup | Confirm whether work email is required and whether officers initialize passwords through a one-time link | The local slice uses an admin-set initial password. Agree on provisioning before staging. |
| Cloud deployment | Hosting provider, account, domain, database service, and production ownership | Choose these before staging deployment. Keep the initial development and sample data portable. |
| Device and van stock | Whether officers share vans or need multiple devices, who closes out reservations, and what happens if a phone is lost | One active billing device per officer, exclusive device reservations, audited recovery and stock count before stock is released. |
| Offline authority | Maximum offline duration, reauthorization and permitted behavior after an officer is disabled or a device is replaced | Time-limited authority with online renewal and a review path for already printed receipts. |
| Receipt numbering | Required invoice number format and fields, use of device-allocated numbers, and whether a reprint needs a copy label | One stable printed reference from a device-allocated number set, with a copy label for intentional reprints if approved. |
| Customer rules | Required fields, phone formatting, duplicate policy, and which customer records officers can cache | Require shop name and phone initially. Search across shop name, person name and normalized phone. Warn on potential duplicates and let an admin merge confirmed duplicates. |
| Sale location | Whether an area/address is enough or GPS is required, and what happens if unavailable | Store customer area/address and captured GPS when available if approved. Allow a recordable missing-location reason. |
| Pricing and import | SKU key, required columns, duplicate and update rules, quantities/units, discounts, tax and treatment of offline price changes | Validate a sample file first, preserve the price on each confirmed invoice and use a server-issued price snapshot offline. |
| Collections | Who can collect, whether collections must work offline, invoice allocation and allowed adjustments | Link collections to invoices and record the officer responsible. |
| Returns | Who can accept returns, whether returns must work offline, stock destination, and cash refund or credit handling | Require the original invoice and line, and track sellable and damaged quantities independently. |
| Reporting | Business timezone and cutoff, report totals, return treatment, and late-sync behavior | Use Asia/Colombo as the proposed reporting timezone, with sale and posting timestamps kept separately. |
| Figma selection | Which screen to implement first | Request a screen-level `node-id` link during the relevant phase or a PNG if screen access is blocked. |
