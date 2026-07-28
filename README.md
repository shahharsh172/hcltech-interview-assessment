# Java Hackathon Assignment - 6 Hour Edition

[![CI](https://github.com/shahharsh172/hcltech-interview-assessment/actions/workflows/ci.yml/badge.svg)](https://github.com/shahharsh172/hcltech-interview-assessment/actions/workflows/ci.yml)

This is a **hackathon-style code assignment** designed to be completed in approximately **6 hours**. It covers API design, persistence, testing patterns, and transaction management in a real-world Quarkus application.

## Quick Start

```bash
# 1. Start the application in dev mode
./mvnw quarkus:dev

# 2. Access Swagger UI
open http://localhost:8080/q/swagger-ui

# 3. Run the complete JVM test and coverage lifecycle
./mvnw clean verify

# 4. Compile and package
./mvnw package
```

## Before You Begin

Read [BRIEFING.md](BRIEFING.md) for domain context, then [CODE_ASSIGNMENT.md](CODE_ASSIGNMENT.md) for your tasks.

---

## Architecture

This codebase follows **Hexagonal Architecture** (Ports & Adapters) with:

- Domain use cases isolated from REST and database concerns
- A transactional outbox for reliable post-commit legacy integration
- OpenAPI-generated REST layer for the Warehouse API
- Hand-coded REST endpoints for Stores and Products

---

## Technologies

- **Java 17+**
- **Quarkus 3.13.3**
- **PostgreSQL** (via Docker or Quarkus Dev Services)
- **JUnit 5** + **Testcontainers** + **Mockito**
- **OpenAPI** (code generation for Warehouse API)
- **Hibernate ORM/Panache** with optimistic and pessimistic locking
- **JaCoCo** with an enforced 80% instruction-coverage floor

---

## Running the Code

```bash
# Compile and run unit, integration, concurrency, and coverage checks
./mvnw clean verify

# Run specific test class
./mvnw test -Dtest=ArchiveWarehouseUseCaseTest

# Start development mode
./mvnw quarkus:dev

# Access Swagger UI
open http://localhost:8080/q/swagger-ui
```

### (Optional) Run in JVM mode

First compile:

```bash
./mvnw package
```

Start a PostgreSQL instance:

```bash
docker run -it --rm=true --name quarkus_test \
  -e POSTGRES_USER=quarkus_test \
  -e POSTGRES_PASSWORD=quarkus_test \
  -e POSTGRES_DB=quarkus_test \
  -p 15432:5432 postgres:13.3
```

Then run:

```bash
java -jar ./target/quarkus-app/quarkus-run.jar
```

Navigate to <http://localhost:8080/index.html>

## Implemented Production-Readiness Behavior

- Warehouse create and replacement enforce both the maximum number of active warehouses
  and aggregate capacity at each location. Per-location database locks make the
  check-and-write sequence safe across threads and application instances.
- Warehouse replacement is historical: the current row is archived and a new active row
  is created with the same business-unit code. Archived rows do not consume location
  allocation and are excluded from search.
- `POST /warehouse` follows the OpenAPI contract and returns `201 Created` with the
  generated warehouse ID.
- Store create, update, and delete write a durable outbox entry in the same transaction as
  the local change. Delivery runs after commit; failed legacy calls are persisted and
  retried with backoff by the recovery poller.
- Store PATCH uses field-presence semantics, so quantity `0` and single-field updates work
  without overwriting omitted fields.

## Database Profiles

- **dev/test:** destructive `drop-and-create` schema generation and `import.sql` fixtures.
- **production:** schema validation only, SQL logging disabled, and no demo data import.

Production deployment must provision the warehouse history/version columns, the seeded
`warehouse_location_lock` table, and the `store_outbox` table before startup. The
application deliberately does not mutate a production schema automatically.

## Verification Baseline

The current `./mvnw clean verify` run executes 90 Surefire tests and 11 Failsafe tests
(101 total). The JaCoCo instruction coverage is 90.69%, above the enforced 80% floor.

## Health Checks

SmallRye Health exposes:

- `/q/health` — aggregate application health
- `/q/health/live` — process liveness
- `/q/health/ready` — readiness, including the datasource connection check

`HealthCheckTest` verifies all three endpoints and confirms that database readiness is
reported. Legacy-system availability is intentionally not a readiness dependency: failed
delivery is retained in the transactional outbox and retried without taking this service
out of rotation.

## CI/CD

`.github/workflows/ci.yml` runs for pushes to `main`, pull requests, and manual dispatches.
It uses Java 17 and executes `./mvnw --batch-mode clean verify`, so Surefire tests,
Failsafe ITs, packaging, and the JaCoCo gate must all pass. Test/coverage reports are
uploaded even after failure, and successful runs publish the deployable `quarkus-app`
directory as a versioned workflow artifact.

This provides continuous integration and a deployment-ready artifact. Automated delivery
to an environment is intentionally not configured because the repository defines no cloud
account, cluster, registry, approval policy, or deployment target. Those details should be
added as a separate protected deployment job rather than embedded as guessed credentials
or infrastructure assumptions.

---

**Good luck and have fun!** This is about demonstrating your understanding of production-grade patterns, not just writing code under pressure.
