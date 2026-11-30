# Stockline implementation plan

Status: implementation approved on 2026-11-30.

## Deployment and deliverables

The admin opens the cloud-hosted Next.js Web Admin from a desktop browser. The Android officer installs a signed APK. Both clients use the same NestJS API for their environment. Keep the PostgreSQL database private to the backend. Deploy the Web Admin and API over HTTPS, with separate staging and production databases. Choose the cloud provider, hosting account and domain before deploying staging.

The release handoff includes the Web Admin URL, the signed APK and its version, setup instructions for an officer and printer, and the recorded acceptance results.

## Repository layout

| Repository | Layout and ownership |
| --- | --- |
| `stockline` | `web/` for Next.js Web Admin, `api/` for NestJS, PostgreSQL migrations, seed data and the OpenAPI contract. Run web and API checks independently within the repo. |
| `stockline-android` | Standalone Gradle project with its own wrapper, Android app module, CI checks and signed APK release workflow. Consume the shared API contract without requiring a checkout of the other repo to build an APK. |

Open the parent folder's `Stockline.code-workspace` file in VS Code to work with both independent Git repos. The canonical design, delivery plan and decision log are in `stockline`. Android agent guidance links to the shared design and contract.

## Android development and release environments

| Environment | Setup |
| --- | --- |
| Local Android debug | Run PostgreSQL and the NestJS API locally with sample data. The emulator routes to the host API through `10.0.2.2`. A physical debug phone can use a reachable host LAN address or USB port forwarding. Keep any local HTTP allowance limited to debug builds. |
| Staging | Use a separate PostgreSQL database and HTTPS API with seed accounts. Install a staging APK on the actual phone, verify Bluetooth setup, then disable mobile data and Wi-Fi while keeping Bluetooth active for offline checks. |
| Production | Use the production HTTPS API and a signed release APK built by Android CI. Keep signing credentials in the release secret store and keep environment data separate. Confirm APK distribution and update ownership before rollout. |

After provisioning against staging, test with the actual printer even when the phone cannot reach the API. Track transport, paper width, character rendering and reconnect behavior based on the hardware result.

## Delivery phases

| Phase | Work | Exit check |
| --- | --- | --- |
| 0. Planning | Confirm distribution, repository layout and milestones. Record remaining business rules and agree on each before implementing the rule it affects. Select Figma screens as needed. | Explicit approval of the implementation plan. |
| 1. Printer proof and baseline | Start with a sample receipt on the actual Android phone and Bluetooth printer as soon as the hardware is available. Establish repo builds, sample data and development setup after approval. A mock adapter can exercise receipt formatting while hardware is pending. | Physical receipt prints over Bluetooth with no network. Record phone, printer, transport, paper width, character rendering, reconnect and reprint evidence. Label work with a fake printer as mocked and keep physical verification pending until it passes. |
| 2. First integrated milestone | Use one sample product to demonstrate admin creates officer → transfers stock → officer signs in → sees assigned stock → registers customer → posts sale → prints receipt → admin sees invoice and updated stock. | Backend, Web Admin and Android demonstrate the connected flow against the same API. Confirm the persisted invoice, payment and stock movement. |
| 3. Offline billing and sync | Add device reservations and receipt-number allotment as needed for offline operation, the durable queue, reconciliation, reboot and network-loss handling. | Complete the required no-signal sale and print, then sync to Web Admin exactly once. Complete the retry and reservation acceptance checks below. |
| 4. Operational MVP | Complete Excel/CSV import, customer duplicate handling, credit and collections, returns, and daily, monthly and officer-wise reports. | Pass import validation and reconcile payment, stock and report totals with known fixtures. |
| 5. Staging pilot and APK release | Run staging with the target phone and printer. Verify actor permissions, release build, updates and data retention. Prepare a signed APK release. | Successful physical hardware and staging acceptance, evidence recorded, and release approval. |

At each phase close, record changes, run instructions, actual verification results, mocked behavior and pending physical tests. An emulator or fake printer can verify application behavior and formatting. A physical phone and printer supply the release evidence for Bluetooth printing.

## Acceptance checks

- An admin creates an officer account and transfers one exact quantity from warehouse to the chosen stock source. The officer sees that stock and cannot query another officer's stock or manipulate catalog or transfers.
- An online confirmation persists the invoice, lines, payment when applicable and stock changes atomically before printing. A backend failure rolls back the entire posting.
- A provisioned phone confirms and prints a sale without mobile data or Wi-Fi. Restarting the app preserves the sale, printed reference, stock balance and pending sync. The first successful sync posts the same receipt, customer, payment and stock movement once.
- Test double tap, concurrent retries, API commit with lost response, app restart mid-submit, Bluetooth disconnect, and reprint. A printed receipt always points to one sale. Local and backend stock each apply that sale once to their own authoritative balance.
- Test a second device, exhausted stock or receipt allowance, transfer of reserved units, and a failed sync that requires admin action. Preserve the original receipt and resolve using an audited operation.
- A new customer appears in Web Admin after sync and is searchable by shop, customer name and phone. Replayed customer creation uses a stable identifier, and matching follows the approved duplicate rule.
- Cash, credit, partial down payment and later collections reconcile against the outstanding amount. A return cannot exceed the original invoice quantity. Sellable and damaged quantities go to the correct stock bucket.
- Validate and import a representative 20,000-row Excel/CSV file with row-level errors and duplicate handling. Re-run the same import and verify the agreed product updates and inventory effects.
- Daily, monthly and officer-wise totals reconcile with posted invoices, collections and returns under the approved business-date rule. Verify a late-sync sale appears on the correct reporting date.
- Build and install the standalone signed APK against staging before production sign-off. Verify a supported upgrade preserves pending offline sales and device allowances.
