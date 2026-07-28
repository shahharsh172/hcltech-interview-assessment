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
| Only one active row may use a `businessUnitCode`; archived history is retained | Use cases + active-only DB unique key |
| Location must resolve via `LocationResolver` | Create / Replace use cases |
| `capacity` must not exceed the location's `maxCapacity` | Create / Replace use cases |
| `stock` must not exceed `capacity` | Create / Replace use cases |
| Active warehouse count must not exceed the location limit | Create / Replace + location allocation lock |
| Sum of active warehouse capacities must not exceed location capacity | Create / Replace + location allocation lock |
| Archived warehouses cannot be replaced | `ReplaceWarehouseUseCase` |
| Archiving stamps `archivedAt` and is idempotent-safe | `ArchiveWarehouseUseCase` |
| Replace archives the current row and creates a new active history row | `ReplaceWarehouseUseCase` |
| Search never returns archived warehouses | `WarehouseRepository.search` |

### Store
A retail store synchronised with an external legacy system. The legacy system is a
side effect outside the database transaction. Create, update, and delete therefore write
an outbox entry atomically with the Store change. Delivery begins after commit, and failed
calls remain durable for periodic retry with backoff.

## 2. Architecture

Hexagonal / ports-and-adapters, per bounded context:

```
warehouses/
  domain/
    models/     Warehouse, Location, LocationCapacityUsage,
                WarehouseSearchQuery, WarehousePage
    ports/      CreateWarehouseOperation, ReplaceWarehouseOperation,
                ArchiveWarehouseOperation, SearchWarehouseOperation,
                WarehouseStore, LocationResolver
    usecases/   Create/Replace/Archive/SearchWarehouseUseCase
  adapters/
    restapi/    WarehouseResourceImpl  (drives the domain, inbound adapter)
    database/   DbWarehouse, DbLocationLock, WarehouseRepository
```

Key conventions:

- The domain depends only on its own ports and models — no JPA, no JAX-RS, no Quarkus
  persistence types leak inwards.
- `WarehouseStore` is the single outbound persistence port; `WarehouseRepository`
  (Panache) is its only implementation and maps `DbWarehouse` <-> `Warehouse`.
- The REST layer is contract-first: `src/main/resources/openapi/warehouse-openapi.yaml`
  is compiled by `quarkus-openapi-generator-server` into `com.warehouse.api` interfaces
  and beans, which `WarehouseResourceImpl` implements.
- Transaction boundaries are declared on application use cases so REST requests and
  background/concurrent callers receive the same atomic behavior. Domain models and ports
  remain persistence-framework independent.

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

### Task 2b — Durable legacy synchronization
Problem: direct or volatile asynchronous delivery can notify the legacy system for rolled
back work, or permanently lose a committed change when the process crashes or the gateway
is unavailable.

Fix:
- Store create, update, and delete persist `StoreOutboxEntry` in the local transaction.
- An `AFTER_SUCCESS` signal triggers low-latency delivery only after commit.
- `StoreOutboxProcessor` records completion or persists attempts, error details, and the
  next retry time. Delivery is at-least-once and uses pessimistic locking to avoid two
  application instances processing the same event concurrently.
- `StoreOutboxRecovery` periodically polls due entries, providing recovery after process
  restart or gateway failure.

### Location aggregate invariants
`CreateWarehouseUseCase` and `ReplaceWarehouseUseCase` lock a durable row in
`warehouse_location_lock`, then calculate active count and total capacity in the same
transaction. Archived rows are excluded. This serializes allocation decisions per
location without globally serializing unrelated locations.

### Historical replacement and active uniqueness
Replacement archives the managed current entity (releasing `activeBusinessUnitCode`) and
inserts a new row with the same public business-unit code. `@Version` detects stale writers,
while the nullable unique active key prevents two concurrent active versions at the DB
boundary. History remains queryable by repository methods.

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

Legacy-system reachability is not part of readiness. The service can safely accept Store
changes while that dependency is unavailable because committed synchronization work is
retained in `store_outbox` for retry.

## 5. Test suite

`./mvnw clean verify` runs 101 tests: 90 in Surefire and 11 `*IT` tests in Failsafe.
The suite covers domain validation, HTTP contracts, transaction rollback, replacement
history, outbox failure persistence, optimistic locking, and concurrent allocation.

### Coverage
- `quarkus-jacoco` (test scope) collects the data — required because Quarkus transforms
  bytecode, which a plain JaCoCo agent mis-attributes.
- `jacoco-maven-plugin:check` runs in the `verify` phase against
  `target/jacoco-quarkus.exec` and fails the build below
  `${jacoco.minimum.coverage}` (0.80) instruction coverage. Classes generated from the
  OpenAPI contract (`com/warehouse/api/**`) are excluded.
- Current instruction coverage of hand-written code: 90.69%.
- HTML report: `target/jacoco-report/index.html`.

### REST contract details
The generated create method returns a bean, which defaults to HTTP 200 in Quarkus. A
narrow response filter applies the OpenAPI-declared `201 Created` status only to successful
`POST /warehouse` responses. Endpoint tests assert both the status and generated ID.

### Integration lifecycle and concurrency
Failsafe is bound to `integration-test` and `verify`, so `*IT` classes run in the normal
JVM build. Worker threads call CDI-managed use cases, giving each operation a real
transaction. Fixture writes commit before workers are released, and assertions read from
fresh committed transactions. Concurrent tests cover duplicate codes, optimistic
replacement conflicts, non-blocking reads, and per-location allocation limits.

## 6. Runtime profiles

- `%dev` and `%test` use `drop-and-create` plus `import.sql` fixtures.
- `%prod` uses Hibernate schema validation, disables SQL logging, and disables imports.
- Production provisioning must migrate `warehouse` history/version fields, create and
  seed `warehouse_location_lock`, and create/index `store_outbox` before application start.

## 7. CI/CD boundary

`.github/workflows/ci.yml` runs the complete Java 17 `clean verify` lifecycle on pushes to
`main`, pull requests, and manual dispatch. It retains Surefire, Failsafe, and JaCoCo
reports and publishes the packaged `target/quarkus-app` directory after successful runs.

The workflow stops at a deployable artifact. A deployment job requires an explicitly
chosen environment, artifact registry, credential federation mechanism, and approval or
rollback policy; none are present in this assignment, so fabricating a deployment would
be less production-safe than documenting the boundary.
