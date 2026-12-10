# Vestigium

Stock control for a small warehouse that used to overwrite quantities in a spreadsheet.

> What happened to this item for it to have this balance now?

Every stock change is recorded as a movement. The balance is never edited: it is the sum of the movements.

## Movements

| Type | Meaning | Effect |
| --- | --- | --- |
| `INITIAL_STOCK` | Counted stock when tracking of an item starts. At most one active per item; zero is allowed. | + |
| `ENTRY` | Material received. Lines may carry a unit price. | + |
| `EXIT` | Material withdrawn by a foreman. | − |
| `RETURN` | Withdrawn material brought back by a foreman. | + |
| `ADJUSTMENT` | Difference found between recorded and physical stock, with a reason. Each line goes up or down. | ± |
| `REVERSAL` | Cancels a whole earlier movement by recording its opposite. Needs a note. | ∓ |

A movement holds one or more item lines, one line per item. Quantities keep up to 3 decimals and prices up to 4; more precision is rejected, never rounded.

### Rules

- **No negative balance.** A movement (or reversal) that would leave any item below zero is rejected as a whole. If the shelf holds more than the system says, record an `ADJUSTMENT` first.
- **Nothing is edited or deleted.** A mistake is fixed with a `REVERSAL` plus a new, correct movement; the history keeps both. A movement can be reversed once; a reversal cannot be reversed.
- **Initial stock comes first.** No movement of an item may occur before its active initial stock. A reversed initial stock can be replaced.
- Item names are unique, ignoring case. Foremen may share a name.
- Writes lock the affected item rows, so concurrent movements on the same item run one at a time.

Known limit: the negative-balance rule checks the current total. A backdated exit can make an earlier point of the running balance negative.

## Code map

Layers first, then modules (`item`, `foreman`, `movement`):

- `domain` — `Item`, `Foreman`, `Movement` and its lines. Validation lives in constructors and factories.
- `application` — `StockService` (stock rules, transactions), `ItemService`, `ForemanService`, the `StockQueries` read model and the repository ports.
- `infrastructure/persistence` — JPA entities and native SQL for balances, history and search.
- `src/main/resources/db/migration` — Flyway owns the schema. `V6` replaced the per-type tables with `movements` + `movement_lines` (signed `delta`, so a balance is `SUM(delta)`).

## Run

Requirements: Java 25 (the Maven Wrapper enforces it) and Docker.

```bash
cp .env.example .env          # local database settings
docker compose up -d postgres
./mvnw spring-boot:run        # http://127.0.0.1:8080/actuator/health
```

## Test

```bash
./mvnw verify                 # unit + PostgreSQL (Testcontainers) tests, then the Spotless format check
./mvnw spotless:apply         # fix formatting
```

Tests run against a real PostgreSQL started by Testcontainers, so Docker must be running.

## Status

Movements, rules and queries are implemented and tested. The operator screens, login, spreadsheet import, backups and reports are the next steps.
