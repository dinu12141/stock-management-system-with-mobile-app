# Stockline Inventory Web — 15 Codex development prompts

Open the Web Admin + API workspace in VS Code. Paste the setup prompt once in the Codex chat. Then paste one numbered prompt at a time in the same chat. Start the next screen after reviewing the current screen and its acceptance checks.

[Stockline Inventory Web board](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

The Figma Starter limit prevented verification of individual selection links. Each prompt includes the shared board link and identifies the exact screen group. If Codex cannot resolve it, select that group in Figma, copy its selection link, and paste it into the prompt. You can also attach a PNG of that screen.

## Paste once — repo setup and shared decisions

```text
Act as my Stockline Web Admin and shared API development partner. Talk to me in simple Sinhala mixed with English. Write code and documentation in English.

Inspect this workspace and reuse its conventions. Our proposed stack is Next.js + TypeScript for Web Admin and NestJS + PostgreSQL for the shared API. If the repo is empty, propose a starter layout and agree it with me. The Android app is a separate repo and consumes this API.

Discuss the plan with me before editing. Confirm the shared route map, navigation shell, auth boundary, database entities, and phased API contracts. Use a single authenticated admin shell after sign-in. Treat route suggestions in the prompts as proposals and reuse any equivalent existing routes. Implement each screen only when I give its numbered prompt and approve its plan.

Use Figma MCP to inspect the exact screen when available and use Playwright to compare the rendered result. Treat an attached PNG as a reference if MCP is unavailable. Use responsive layout components and theme values. Keep one shared source of truth for stock, customers, invoices and reports. Use the OpenAPI contract for features used by Android. Label any temporary fixtures and leave an explicit follow-up to wire the corresponding API.

After each screen, report the local route, navigation connections, acceptance checks actually run, and anything still pending. Keep a small implementation checklist in the repo or in this chat so we can resume in order.
```

## Build order and connections

| # | Screen | Proposed route or state | Main connection |
|---|---|---|---|
| 01 | Admin sign in | `/login` | Sign in → Overview |
| 02 | Overview | `/overview` | Login → Overview → all main modules |
| 03 | Sales officers | `/sales-officers` | Sidebar → Sales officers → Create officer |
| 04 | Create sales officer | `/sales-officers/new` | Officer list → Create account → Officer account created |
| 05 | Officer account created | `/sales-officers/{id}/created` | Create account → Copy setup link → Back to officers |
| 06 | Catalog & stock | `/catalog` | Sidebar → Catalog → Import / Add stock / Stock transfers |
| 07 | Bulk product import | `/catalog/import` | Catalog → Upload → Review → Import → Catalog |
| 08 | Add stock | `/catalog/stock/add` | Catalog → Add stock → Post stock → Catalog |
| 09 | Stock transfers | `/stock/transfers` | Catalog or officer list → Transfer → Catalog and officer assigned stock |
| 10 | Customers | `/customers` | Sidebar → Customer directory → Customer detail → Sales when linked |
| 11 | Sales & collections | `/sales` | Sidebar or Overview → Invoice → Record collection / Open returns |
| 12 | Returns | `/returns` | Sales invoice → Return items → Post → Original invoice |
| 13 | Sales reports | `/reports` | Sidebar or Overview → Monthly → Daily / By salesperson |
| 14 | Daily sales report | `/reports/daily` | Reports → Daily → Monthly / By salesperson |
| 15 | Sales by salesperson | `/reports/salespeople` | Reports → By salesperson → Monthly or Daily |

## 01 — Admin sign in

[Open the Figma board and select Admin sign in](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Admin sign in”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Admin sign in”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /login
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Recreate the Stockline brand panel and sign-in form. Use Work email, Password, Sign in,
and Forgot password? as designed. Build accessible fields, a password visibility toggle,
and loading and invalid-login states. Wire existing admin authentication, or plan the
missing API contract with me. Redirect a successful authenticated admin to /overview.
Route access must use server-side authorization. Wire Forgot password only to an agreed
reset flow.

Verify: With a test admin, verify successful sign-in, rejected credentials, and redirect
to /overview. Verify a signed-out visit to /overview returns to /login.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 02 — Overview

[Open the Figma board and select Overview](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Overview”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Overview”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /overview
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the reusable admin shell and sidebar with Overview, Catalog & stock, Stock
transfers, Sales & collections, Customers, Sales officers, Returns, and Reports. Link
each item to the agreed route as it becomes available and show the current active
section for nested routes. Represent pending routes without generating broken links.
Build the KPI cards and sales panels. Link Open reports to /reports and the latest sales
area to /sales. Agree the metrics contract and connect posted sales, payments and stock
as those modules become available.

Verify: Sign in, land on Overview, and follow ready sidebar routes. Verify the active
navigation state, sign-out behavior, and layout. Label demo metrics if live data is
pending.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 03 — Sales officers

[Open the Figma board and select Sales officers](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Sales officers”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Sales officers”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /sales-officers
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the officer list, status summary, search by name or login ID, and route/status
filters. Reuse the admin shell and data table. Use the shared officer ID, route, and
stock-location records. Create officer opens /sales-officers/new. View stock transfers
opens /stock/transfers. Keep any selected officer filters in URL state if the repo
already follows that pattern.

Verify: Verify search and filters with sample officers. Create an officer through the
next screen, return to this list, and confirm the correct setup status and assigned van.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 04 — Create sales officer

[Open the Figma board and select Create sales officer](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Create sales officer”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Create sales officer”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /sales-officers/new
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the form for name, work email, login ID, assigned route, and stock location. Show
the Sales officer role and the permission summary from the design. Load active routes
and valid stock locations from the shared backend. Validate login ID uniqueness on the
server. Create the officer once with a pending setup status and a time-limited,
single-use password setup link. Cancel returns to /sales-officers. Successful creation
loads the confirmation for that officer.

Verify: Try invalid fields and a duplicate login ID. A valid submission creates one
account and opens the correct confirmation. Verify an unauthenticated or unauthorized
user cannot create an officer.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 05 — Officer account created

[Open the Figma board and select Officer account created](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Officer account created”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Officer account created”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /sales-officers/{id}/created
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Implement the confirmation as a route or a success state of the create form, based on
the agreed repo pattern. Show the new officer, login ID, route, stock location, and
setup-pending status. Copy setup link copies the returned link and shows success or a
clipboard error. Keep the setup token out of the admin confirmation URL, logs, and
persisted browser storage. The setup link itself carries the one-time credential. Back
to officers returns to the list. Define refresh behavior without exposing a previously
issued token.

Verify: Verify confirmation data matches the created officer. Copy the test link,
complete first-time password setup once, and verify the account becomes active. Reusing
the link must fail.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 06 — Catalog & stock

[Open the Figma board and select Catalog & stock](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Catalog & stock”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Catalog & stock”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /catalog
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the product list with search by name, SKU or barcode, category and location
filters, and pagination. Show pack/unit information and warehouse versus field balances
using the shared product and stock records. Use server-side paging for approximately
20,000 SKUs. Link Import CSV / Excel to /catalog/import, Add stock to
/catalog/stock/add, and Stock transfers to /stock/transfers.

Verify: Verify paginated search and filters, including a barcode with leading zeroes.
Confirm a posted addition or transfer is reflected when returning to the catalog.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 07 — Bulk product import

[Open the Figma board and select Bulk product import](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Bulk product import”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Bulk product import”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /catalog/import
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build Excel/CSV selection, validation summary, sample error rows, error download, and
confirmation of valid rows. Keep SKU and barcode as text and handle duplicates, missing
pack sizes, and row-level validation. Confirm with me how SKU matches update existing
catalog fields. Catalog import updates product data, while opening balances are posted
through Add stock. Return to /catalog after completion and refresh its data.

Verify: Use a test file with valid, invalid, and duplicate rows. Verify the preview
matches the applied rows, the error export is usable, and a retry does not create
duplicate products.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 08 — Add stock

[Open the Figma board and select Add stock](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Add stock”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Add stock”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /catalog/stock/add
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the location, reason, reference, product rows, quantity, pack unit and posting
summary from Figma. Resolve official pack size server-side and convert to base units.
Post the stock addition and its movement history together, with user, time, reason and
quantity. Prevent duplicate posts on retry. Back and success actions return to /catalog,
with its balances refreshed.

Verify: Add 2 cartons with 24 pieces each and confirm one stock movement adds 48 pieces
to the chosen location. Verify invalid quantity and retry behavior.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 09 — Stock transfers

[Open the Figma board and select Stock transfers](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Stock transfers”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Stock transfers”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /stock/transfers
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the source warehouse, eligible officer/van destination, quantity rows, available
stock and transfer summary. Atomically decrease the warehouse balance and increase the
selected officer/van balance. Use the same product and stock records as Catalog, guard
against insufficient stock and duplicate submission, and display the posted transfer in
history. Make the changed balance available to the separate Android app through its
assigned-stock API.

Verify: Transfer 48 pieces and verify warehouse decreases by 48 and the destination
increases by 48. Verify the assigned officer sees the stock, another officer cannot see
it, and a failed or retried transfer leaves correct balances.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 10 — Customers

[Open the Figma board and select Customers](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Customers”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Customers”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /customers
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the saved shops table and selected customer detail as designed. Search by shop,
customer name or phone, and filter by area and officer. Read the same customer records
created through mobile registration. Show shop name, customer name, phone, address/area,
and added-by information when available. Keep the selected record addressable and
preserve the current list filters. If the agreed design includes opening sales for this
customer, link to /sales?customerId={id}.

Verify: Create a test customer through the shared API, find it by shop and customer name
on the web, and confirm the selected details match. Verify no-results and clear-filter
behavior.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 11 — Sales & collections

[Open the Figma board and select Sales & collections](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Sales & collections”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Sales & collections”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /sales
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build invoice search, date/officer/payment/location filters, the selected invoice detail
and collection form. Show customer, officer, location, invoice total, payment method,
down payment and outstanding balance. Record a later payment against that invoice and
refresh the amount due. Open returns links to /returns?invoiceId={id}. Support an
invoice deep link such as /sales?invoiceId={id} and use authorized existing API records.

Verify: Open an 18,000 LKR credit invoice with a 6,000 LKR down payment. Record a
separate 4,000 LKR collection and verify the new balance is 8,000 LKR, the original sale
total stays 18,000 LKR, and the return form loads the correct invoice.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 12 — Returns

[Open the Figma board and select Returns](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Returns”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Returns”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /returns
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Open the selected invoice from the invoiceId parameter or allow finding one on the
return screen. Show sold and previously returned quantities. Post only remaining
returnable quantities. Restore sellable stock to the chosen eligible location and route
damaged stock to quarantine. Apply the agreed credit/refund rule and record the stock
movement and invoice adjustment together. Return to /sales?invoiceId={id} with updated
values after posting.

Verify: Post a partial sellable return, verify the invoice adjustment and stock
movement, and verify previously returned quantity cannot be returned beyond the original
sold quantity. Test damaged stock separately.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 13 — Sales reports

[Open the Figma board and select Sales reports](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Sales reports”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Sales reports”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /reports
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Build the monthly report, date/route filters, KPI cards, chart, breakdown, salespeople
table, and CSV export. Link Daily to /reports/daily and By salesperson to
/reports/salespeople. Retain filters when they are meaningful across tabs. Reuse one
backend reporting definition for gross sales, posted returns, net sales, collections and
outstanding balances. Confirm reporting period boundaries and use Asia/Colombo dates.

Verify: With a known set of invoices, returns, and collections, match monthly totals to
the source records and confirm the CSV matches the active filters. Navigate through all
report tabs.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 14 — Daily sales report

[Open the Figma board and select Daily sales report](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Daily sales report”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Daily sales report”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /reports/daily
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Reuse the reports shell and filters. Display the daily chart and per-day totals for
invoice count, gross sales, returns, net sales and collections. Group by the agreed
business date in Asia/Colombo and use the same reporting definitions as the monthly
report. Keep date filters shareable and export the active results. Link back to /reports
and /reports/salespeople.

Verify: Verify a date range including an empty day and a sale near the business-day
boundary. Daily totals for the same month and filters reconcile to the monthly report.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## 15 — Sales by salesperson

[Open the Figma board and select Sales by salesperson](https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0)

```text
Implement only the Stockline Web Admin screen “Sales by salesperson”.
Figma board: https://www.figma.com/design/KuzDYp8hQhnLLQMPqS7oyR/Stockline-%E2%80%94-Inventory-Web?node-id=3-2&t=crSuunkha7jFKF6G-0
Read the exact screen group named “Sales by salesperson”. If the board cannot be read or the result is ambiguous, ask me for that group's selection link or PNG before making visual changes.
Proposed route or state: /reports/salespeople
Inspect existing code and Figma. Tell me the proposed changes, dependencies, and what you will verify. Wait for plan approval before editing. Follow the shared Stockline setup instructions above.

Reuse the reports shell and data table. Search officers and filter by period and route.
Show officer, route, invoice count, net sales, collections and returns. Use the same
report definitions and stable officer IDs. Back to Sales reports returns to /reports
with compatible filters preserved.

Verify: Create known sales and returns for two test officers. Verify each officer's
totals and ensure the totals reconcile with reports for the same period and filters.

Run the screen locally. Report the actual URL, working navigation connections, checks run, and any pending API dependency. Wait for the next numbered screen.
```

## Final walkthrough after screen 15

Sign in as an admin, create an officer, post warehouse stock, then transfer some of that stock to the officer's van. Use the Android app or a test API client to sign in as the officer, register a shop, and post a sale. Verify the customer and invoice appear in Web Admin and the officer's stock decreases once. Retry the same sale request and confirm there is one invoice and one stock deduction. Record a credit collection, post a partial return, and check that the reports reconcile with the underlying records.

