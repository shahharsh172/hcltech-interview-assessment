# Questions

Here are 2 questions related to the codebase. There's no right or wrong answer - we want to understand your reasoning.

## Question 1: API Specification Approaches

When it comes to API spec and endpoints handlers, we have an Open API yaml file for the `Warehouse` API from which we generate code, but for the other endpoints - `Product` and `Store` - we just coded everything directly. 

What are your thoughts on the pros and cons of each approach? Which would you choose and why?

**Answer:**
```txt
Spec-first (OpenAPI + code generation) - as used for Warehouse

Pros:
- The contract is the single source of truth. Consumers, mock servers, client SDKs and
  documentation are all generated from the same artifact, so they cannot silently drift
  from the implementation.
- The spec can be reviewed, versioned and diffed independently of the implementation.
  Breaking changes become visible in a pull request instead of being discovered by a
  consumer at runtime.
- Generated JAX-RS interfaces force the implementation to satisfy the contract: if the
  spec changes and the resource is not updated, the build fails at compile time. That is
  exactly what WarehouseResourceImpl gets from implementing the generated
  com.warehouse.api.WarehouseResource.
- Parallel work is easier. Frontend/consumer teams can start against a generated stub
  before the server exists.
- Consistency for free: naming, error shapes and pagination conventions can be enforced
  by spec linting rules rather than by code review discipline.

Cons:
- Extra build machinery and a generator dependency. Generator versions have their own
  bugs and upgrade cycles, and the generated code is not always idiomatic.
- Indirection cost: to change one endpoint you edit YAML, regenerate, then implement.
  For small internal endpoints that feels heavy.
- Expressiveness limits. Some things (conditional validation, polymorphic payloads,
  streaming) are awkward to express in OpenAPI and end up half in the spec, half in code.
- Generated models are anaemic DTOs. You still need mapping to and from domain models,
  which is visible in this codebase.

Code-first (hand-written resources) - as used for Product and Store

Pros:
- Lowest friction. One file to change, no regeneration, easy to read and debug.
- Full control over the API surface, framework features and validation logic.
- With quarkus-smallrye-openapi you still get a served /q/openapi document, so you are
  not left without documentation.

Cons:
- The spec is a by-product, derived after the fact. It is only as accurate as the
  annotations, and it is easy to ship a behaviour change with no visible contract change.
- No compile-time guarantee that the documented contract matches reality.
- Conventions drift across endpoints, because nothing enforces them. This codebase
  already shows it: Store/Product return entities directly and throw ad-hoc
  WebApplicationExceptions, while Warehouse goes through generated beans.
- Consumer artifacts (clients, mocks) have to be regenerated from a moving target.

What I would choose here

Spec-first for anything that is a published contract - i.e. consumed by another team,
another service or an external partner. The cost of the build plumbing is paid once; the
cost of an undocumented breaking change is paid every time it happens. For this codebase
that means keeping Warehouse spec-first and, over time, moving Store and Product to the
same model so the whole API is described by one reviewable contract with consistent error
and pagination shapes.

Code-first is a reasonable choice for internal-only or operational endpoints (health,
admin, debug) and for early-stage exploratory work where the shape is still changing
daily. The important part is to pick one approach per bounded context rather than mixing
both, and to gate the choice on "who depends on this contract", not on developer
convenience.

One caveat on the current setup: the generated interface only covers the transport layer.
Domain rules (capacity limits, archived-state checks) still live in the use cases, which
is correct - the spec should describe the contract, not the business logic.
```

---

## Question 2: Testing Strategy

Given the need to balance thorough testing with time and resource constraints, how would you prioritize tests for this project?

Which types of tests (unit, integration, parameterized, etc.) would you focus on, and how would you ensure test coverage remains effective over time?

**Answer:**
```txt
Priorities, highest value first

1. Fast unit tests on the use cases, with fakes for the ports.
   The domain layer (CreateWarehouseUseCase, ArchiveWarehouseUseCase,
   ReplaceWarehouseUseCase) is where the business rules live and it has no framework
   dependencies. These tests run in milliseconds, so they can be exhaustive: every
   validation branch, every rejection message. This is the bulk of the suite and the
   cheapest place to catch regressions.

2. Concurrency and transaction-boundary tests.
   For this system these are not "nice to have", they are the highest-risk area, and the
   two real bugs in the codebase were both here:
   - a lost update, because WarehouseRepository.update() bypassed the JPA @Version check;
   - external synchronization crossing the transaction boundary: a volatile async event
     can either observe rolled-back work or lose committed work after a crash. The current
     implementation uses a transactional outbox, an AFTER_SUCCESS wake-up signal, and a
     persisted retry/recovery processor.
   Neither is reachable by a pure unit test. They need a real persistence context and a
   real transaction boundary, so they justify the cost of a @QuarkusTest. I would keep a
   small, deliberately chosen set of these: interleaved read-modify-write on the same row,
   concurrent location allocation, "rollback must not reach the external system", and
   "failed delivery remains pending for retry".

3. Parameterized tests for validation matrices.
   Capacity vs location maximum, stock vs capacity, invalid/blank location, duplicate
   business unit code - these are the same assertion over a table of inputs.
   WarehouseValidationTest is the right pattern: adding an edge case is one row, not one
   method, so coverage keeps growing at near-zero cost and the intent stays readable.

4. Integration tests at the HTTP boundary, kept thin.
   One test per endpoint covering the happy path plus the main error status codes
   (400/404), asserting status and response shape rather than re-testing business rules
   that are already covered at level 1. Their job is to prove the wiring: routing,
   serialization, exception mapping, transaction demarcation on the resource method.

5. Real-PostgreSQL tests for the narrow set of things H2 cannot tell you: dialect-specific
   SQL, production unique-constraint semantics, isolation behaviour and migrations. The
   current JVM suite uses H2 for deterministic speed; a containerized PostgreSQL lane is
   the next CI layer rather than something to disguise with an IT class name.

Deliberate trade-offs

- I would not unit-test trivial mappers, getters or the generated OpenAPI beans. They add
  coverage percentage and no information.
- I would not write a @QuarkusTest where a plain JUnit test with a fake port gives the
  same signal. Boot time is the main driver of suite duration.
- I would avoid asserting on exact log output or exception message strings beyond a
  stable substring, since those change for cosmetic reasons.

Keeping coverage effective over time

- Coverage as a floor, not a target. JaCoCo with a minimum threshold that fails the build
   is useful to stop erosion; chasing a higher number invites tests written for the metric.
   The current build enforces a bundle-level 80% instruction floor and excludes generated
   OpenAPI sources; per-package thresholds could be introduced if one area begins hiding
   behind stronger coverage elsewhere.
- Every production bug gets a failing test first, then the fix. That is how the suite
  learns the failure modes that actually occur in this system, rather than the ones that
  are easy to imagine.
- Run the full suite (including the IT classes) on every pull request in CI, not just the
  fast unit tests locally. Anything excluded from CI will rot.
- Zero tolerance for flaky tests: a flaky concurrency test is worse than no test, because
  the team learns to ignore red builds. Fix it or delete it, do not retry it.
- Mutation testing (e.g. PIT) on the domain package as a periodic check rather than a gate.
  It answers the question coverage cannot: do the assertions actually detect a wrong
  result, or do they merely execute the line?
```
