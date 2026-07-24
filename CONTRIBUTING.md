# Contributing

## Development workflow

1. Use JDK 21 and the checked-in Maven Wrapper.
2. Create a focused branch.
3. Add or update tests with the implementation.
4. Run `make unit-verify`; run `make verify` when Docker is available.
5. Keep migrations append-only after they have been shared.
6. Use imperative, scoped commit messages.

## Code expectations

- Keep business invariants in the domain or application layer, not controllers.
- Keep API contracts backward compatible within `/api/v1`.
- Preserve idempotency for every write endpoint.
- Add an ADR when changing a cross-cutting architectural decision.
- Never commit `.env`, credentials, generated output, or real customer data.

## Pull request checklist

- [ ] behavior and tradeoffs are described;
- [ ] tests cover success and failure paths;
- [ ] `./mvnw clean verify` passes;
- [ ] documentation and OpenAPI annotations remain accurate;
- [ ] no secrets or generated artifacts are included;
- [ ] migrations are forward-only and safe for existing data.
