# Stockline Android agent instructions

Follow the shared design, implementation plan, and decision log in the `stockline` repo. For adjacent checkouts, start with [DESIGN.md](../stockline/DESIGN.md) and [IMPLEMENTATION_PLAN.md](../stockline/IMPLEMENTATION_PLAN.md).

- Keep the Gradle build independent of the web and API repo. Use the same published API contract.
- Preserve confirmed sales and outstanding sync work across app restarts and updates.
- Keep Bluetooth dispatch and reprint independent of sale posting. Use the stored receipt as the print source.
- Document direct hardware observations separately from unit checks and simulated output.
