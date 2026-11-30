# Stockline agent workflows

This catalog defines repeatable workflows for the Stockline agentic SDLC. It is a project reference. If a workflow later needs to be loaded as an agent skill, package it with a scoped `SKILL.md` during approved implementation.

## Refine a business rule

1. Find the current rule in [DECISIONS.md](DECISIONS.md) and the affected design and acceptance checks.
2. Present one question with options and a recommendation in simple Sinhala with English technical terms.
3. Record the confirmed outcome in English and update the affected design and acceptance checks.

## Deliver a cross-repository change

1. Check the implementation approval and the current phase.
2. Define the expected user flow, the API contract change, and the smallest verifiable slice.
3. Verify server authorization and any migration or compatibility impact. Verify consumer behavior in each repo the change touches.
4. Record what changed, how to run it, what passed, which dependencies were mocked and what remains pending.

## Verify offline billing and receipt printing

1. Provision a sample officer, device, customer cache, stock allocation and receipt-number allotment.
2. On the target Android phone, disable internet access with Bluetooth available. Confirm a sale and capture the physical receipt result.
3. Exercise app restart, duplicate confirmation, printer failure and reprint. Check the stable receipt number, sale identity and local stock.
4. Restore connectivity and verify that the server links the correct customer and posts one invoice, the expected payment and one set of stock movements. Repeat with a lost server response.
5. Record device, printer, environment and observed output. Mark simulated printer output and hardware checks separately in the phase report.
