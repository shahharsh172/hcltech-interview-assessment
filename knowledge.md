# Knowledge Base

Working notes for the fulfilment monolith assignment: domain rules, architecture, and the
changes applied per task.

## 1. Domain

### Warehouse
A physical fulfilment unit identified by a unique `businessUnitCode`, bound to a `location`
(e.g. `AMSTERDAM-001`), with a `capacity` and a current `stock`.

Business rules enforced in the domain layer:

| Rule | Enforced in |
| --- | --- |
| `businessUnitCode` must be unique | `CreateWarehouseUseCase` + DB unique constraint |
| Location must resolve via `LocationResolver` | Create / Replace use cases |
| `capacity` must not exceed the location's `maxCapacity` | Create / Replace use cases |
| `stock` must not exceed `capacity` | Create / Replace use cases |
| Archived warehouses cannot be replaced | `ReplaceWarehouseUseCase` |
| Archiving stamps `archivedAt` and is idempotent-safe | `ArchiveWarehouseUseCase` |
| Replace preserves `businessUnitCode`, `createdAt`, `archivedAt` | `ReplaceWarehouseUseCase` |
| Search never returns archived warehouses | `WarehouseRepository.search` |

### Store
A retail store synchronised with an external legacy system. The legacy system is a
side effect outside the database transaction, so it must only be told about changes that
were actually committed.

## 2. Architecture

Hexagonal / ports-and-adapters, per bounded context:

```
warehouses/
  domain/
    models/     Warehouse, Location, WarehouseSearchQuery, WarehousePage
    ports/      CreateWarehouseOperation, ReplaceWarehouseOperation,
                ArchiveWarehouseOperation, SearchWarehouseOperation,
                WarehouseStore, LocationResolver
    usecases/   Create/Replace/Archive/SearchWarehouseUseCase
  adapters/
    restapi/    WarehouseResourceImpl  (drives the domain, inbound adapter)
    database/   DbWarehouse, WarehouseRepository  (implements WarehouseStore)
```

Key conventions:

- The domain depends only on its own ports and models — no JPA, no JAX-RS, no Quarkus
  persistence types leak inwards.
- `WarehouseStore` is the single outbound persistence port; `WarehouseRepository`
  (Panache) is its only implementation and maps `DbWarehouse` <-> `Warehouse`.
- The REST layer is contract-first: `src/main/resources/openapi/warehouse-openapi.yaml`
  is compiled by `quarkus-openapi-generator-server` into `com.warehouse.api` interfaces
  and beans, which `WarehouseResourceImpl` implements.
- Transaction boundaries live in the adapters (`@Transactional` on REST methods), not in
  the domain, so use cases stay unit-testable with plain mocks.

## 3. Applied changes

### Task 2a — Lost updates on warehouse replacement
Problem: `WarehouseRepository.update` issued an HQL bulk `UPDATE`, which bypasses the
JPA entity lifecycle. Concurrent replacements silently overwrote each other (last writer
wins) and no optimistic-locking check was ever performed.

Fix:
- Added `@Version Long version` to `DbWarehouse`.
- `update` now loads the managed entity, mutates its fields and calls
  `getEntityManager().flush()` so the version check happens inside the caller's
  transaction and conflicts surface as `OptimisticLockException` at the right place
  instead of at an arbitrary later commit point.

### Task 2b — Legacy system notified for uncommitted work
Problem: `StoreResource` called `LegacyStoreManagerGateway` inline (and asynchronously),
so the legacy system was updated even when the local transaction later rolled back —
leaving the two systems permanently inconsistent.

Fix:
- `StoreResource` now fires `StoreCreatedEvent` / `StoreUpdatedEvent` CDI events instead
  of calling the gateway.
- `StoreEventObserver` observes them with
  `@Observes(during = TransactionPhase.AFTER_SUCCESS)`, so the gateway is invoked only
  after a successful commit.
- Gateway failures are logged, not rethrown: the local transaction is already committed
  and rolling it back is no longer possible.

### Task 3 — Discussion questions
Answered in `QUESTIONS.md` (contract-first vs code-first API specification, and the
testing strategy for this codebase).

### Bonus — Warehouse search & filter API
`GET /warehouse/search` with optional `location`, `minCapacity`, `maxCapacity`
(combined with AND), plus `sortBy` (`createdAt` | `capacity`), `sortOrder`, `page` and
`pageSize` (capped at 100). Archived warehouses are always excluded.

- Contract added to `warehouse-openapi.yaml`; `WarehouseSearchResult` bean is generated.
- `SearchWarehouseOperation` port + `SearchWarehouseUseCase` validate the query
  (`minCapacity <= maxCapacity`, non-negative page, known sort field) and return a
  `WarehousePage`.
- `WarehouseRepository.search` builds the HQL predicate dynamically and pages with
  Panache `Sort` / `Page`.
- 16 integration tests in `WarehouseSearchEndpointTest`.

## 4. Operational endpoints

`quarkus-smallrye-health` exposes `/q/health`, `/q/health/live` and `/q/health/ready`;
readiness includes the Agroal datasource check. Covered by `HealthCheckTest`.

## 5. Test suite

`./mvnw verify` runs 80 tests, all green, and enforces the coverage threshold.
Domain logic is covered by plain JUnit + Mockito unit tests; adapters are covered by
`@QuarkusTest` integration tests against Dev Services.

### Coverage
- `quarkus-jacoco` (test scope) collects the data — required because Quarkus transforms
  bytecode, which a plain JaCoCo agent mis-attributes.
- `jacoco-maven-plugin:check` runs in the `verify` phase against
  `target/jacoco-quarkus.exec` and fails the build below
  `${jacoco.minimum.coverage}` (0.80) instruction coverage. Classes generated from the
  OpenAPI contract (`com/warehouse/api/**`) are excluded.
- Current instruction coverage of hand-written code: ~93%.
- HTML report: `target/jacoco-report/index.html`.

### Note on the create-warehouse status code
The contract documents `201` for `POST /warehouse`, but the generated interface returns
the bean directly, so the adapter answers `200`. Left as-is to avoid changing behaviour
outside the assignment scope; `WarehouseEndpointTest` asserts the current `200`.

### Known issue: `WarehouseConcurrencyIT`
This pre-existing class is named `*IT`, so it is not picked up by Surefire's default
includes and does not run during `./mvnw test`. When forced with
`-Dtest=WarehouseConcurrencyIT` all three tests fail, because the tests themselves have
no transactional context in their worker threads:

- the use case is built with `new`, so no CDI interceptor supplies a transaction, and
  `Panache.persist` / queries executed on pool threads have no active transaction;
- `testConcurrentReadsAreNonBlocking` is annotated `@Transactional` and writes the row in
  the test thread, then reads it from other threads *before* that transaction commits, so
  the row is not visible to them by definition.

Making these pass would require either changing the tests or moving transaction
management into the repository with `REQUIRES_NEW`, which would break
`WarehouseTestcontainersIT.testTransactionRollbackDoesNotPersist`. Left untouched
pending a decision.
