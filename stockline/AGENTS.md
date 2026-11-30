# Stockline agent instructions

## Approved plan

The user approved the implementation plan on 2026-11-30. Follow the agreed scope and delivery phases. User-facing planning discussion uses simple Sinhala with English technical terms. Code and technical documentation use English.

## Working agreement

- Read [DESIGN.md](DESIGN.md), [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md), [DECISIONS.md](DECISIONS.md) and [SKILLS.md](SKILLS.md) before changing agreed behavior.
- Record business decisions when the user confirms them. Keep proposals and unresolved decisions labeled. Discuss one planning question at a time and give a recommendation.
- Put shared authorization, inventory and reporting rules behind the NestJS API. Keep Android build and APK release independent of the web and API repository.
- Work in small end-to-end slices after implementation approval. Update the API contract and affected clients together when an endpoint changes. Verify migrations and compatibility with existing data and pending mobile sales.
- Preserve stable sale IDs and receipt numbers, atomic stock and payment updates, and the distinction between confirming a sale and printing its receipt. Check retry paths when changing either.
- Use Figma MCP for the selected design screen. Request the screen link with a node ID when needed and a PNG if access is blocked. Confirm business behavior with the user.
- Close each phase with changes, run instructions, verification evidence, mocks and pending hardware checks. Label concrete evidence from the actual Android phone and printer.
