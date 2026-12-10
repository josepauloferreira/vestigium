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
- `infrastructure/web` — controllers, form parsing (`DecimalInput`), pt-BR formatting (`Formats`) and security.
- `src/main/resources/db/migration` — Flyway owns the schema. `V6` replaced the per-type tables with `movements` + `movement_lines` (signed `delta`, so a balance is `SUM(delta)`).

## Run

Requirements: Java 25 (the Maven Wrapper enforces it) and Docker.

```bash
cp .env.example .env          # then set the two passwords (at least 8 characters each)
docker compose up -d postgres
./mvnw spring-boot:run        # open http://127.0.0.1:8080
```

## Install on Windows (work PC)

`deploy/windows/montar-kit.sh` builds `target/kit/vestigium-kit-<version>.zip`, which is also attached to each GitHub release.
On the Windows PC, extract it and double-click `Instalar.bat`. No administrator rights are needed. The installer:

- downloads a Java 25 runtime and PostgreSQL 18 and checks both against pinned SHA-256 hashes;
- creates a local database on port 5433 that accepts connections from this PC only;
- asks for the two login passwords and stores them in `.env`, readable only by that Windows user;
- adds a Startup shortcut, so the app starts when the user logs in. The first start of each day takes a `pg_dump` backup (the 60 newest are kept).

`LEIA-ME.txt` in the kit explains daily use, backups, restore and updates in Portuguese. The scripts target Windows PowerShell 5.1.

## Screens

Pages are server-rendered (Thymeleaf + Pico CSS), in Brazilian Portuguese:

- **Estoque**: items with their current balance and minimum, searchable ignoring case and accents. "Para repor" lists items at or below a positive minimum.
- **Estoque mínimo**: one table to type the minimum of many items at once (operator). Once an item has 90 days of history and some use, a suggested minimum appears: average daily use over the last 90 days × the chosen days of cover (15, 30 or 45), rounded up. "Usar sugestões nos campos vazios" copies them into the empty fields; nothing is saved until "Salvar mínimos". The item page shows the 30-day suggestion next to the minimum.
- **Item**: balance, minimum and full history, newest first, with the balance after each line. Reversed movements are struck through; the operator can reverse a movement and change the minimum from here. Catalog changes (today: the minimum) are listed with who changed what, when, and the values before and after.
- **Lançar**: one form for exit, entry, return, adjustment and initial stock, with several item lines. Numbers use a comma for decimals (`1,5`); a dot is rejected rather than guessed. When an exit is short, the page shows the missing quantity and a link that opens a prefilled adjustment.
- **Relatórios** (both logins): a period dashboard (this month, last month, 30/90 days, this year or any range) with headline figures compared to the previous period; consumption per item (withdrawals, share, net out, turnover, value, ABC class, days of cover); withdrawals per foreman and per category; the ABC curve of spending; losses and adjustments; idle stock. "Baixar Excel" downloads the same data as an .xlsx with one sheet per table. Only live movements count: a reversed exit is not consumption. Values use the weighted average of the entry and opening prices; items without a price are counted and named, never valued at zero.
- **Contagem** (rotating physical count): a blind count sheet (the system balance is hidden, so it cannot bias the count) with 5, 10 or 20 suggested items, never-counted first, then the longest since their last count, then the most withdrawn; or a whole category. It prints as a paper sheet. Saving compares each counted quantity with the balance, records the differences as one `ADJUSTMENT` (reason PHYSICAL_COUNT), and keeps every counted line, matched or not. The result page, the item page ("Última contagem") and Relatórios ("Contagens que bateram") show the outcome.
- **Encarregados**: list and register foremen.
- **Importar planilha**: upload an `.xlsx` of counted stock. Each row becomes an item (when new) with its `INITIAL_STOCK` at the count date.
  - Columns are found by header: item (`Item`/`Descrição`/`Nome`), unit (`Unidade`/`Medida`), quantity, and optionally category and unit price.
  - Common unit spellings are accepted (`UNIDADES`, `LITROS`, `QUILOS`, `METROS`…; `CONJUNTO`, `PACOTE` and `POTE` count as units).
  - A preview shows every row's outcome, and the import is all or nothing.

Two logins, configured in `.env`:
- `OPERATOR` records movements and manages the catalog.
- `VIEWER` only reads.

The app refuses to start without both passwords. Writes need the CSRF token that the forms include. By default the server listens only on `127.0.0.1`; set `SERVER_ADDRESS=0.0.0.0` to open it to the local network.

## Test

```bash
./mvnw verify                 # unit + PostgreSQL (Testcontainers) tests, then the Spotless format check
./mvnw spotless:apply         # fix formatting
```

Tests run against a real PostgreSQL started by Testcontainers, so Docker must be running.

## Status

Movements, rules, screens, login, spreadsheet import, the Windows kit and minimum stock are implemented. Phase 5 (audit and metrics) is complete: minimum stock, reports with Excel export, rotating counts and suggested minimums.
