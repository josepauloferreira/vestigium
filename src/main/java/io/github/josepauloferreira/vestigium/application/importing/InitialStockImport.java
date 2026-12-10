package io.github.josepauloferreira.vestigium.application.importing;

import io.github.josepauloferreira.vestigium.application.item.ItemService;
import io.github.josepauloferreira.vestigium.application.movement.MovementRepository;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockService;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Brings counted stock from a spreadsheet into the ledger: each row becomes an item (created when
 * new) and its INITIAL_STOCK. The import is all or nothing, and a preview shows every row's outcome
 * before anything is written.
 */
@Service
@RequiredArgsConstructor
public class InitialStockImport {
  public static final String NOTE = "Importado da planilha";

  private final StockQueries queries;
  private final MovementRepository movements;
  private final ItemService items;
  private final StockService stock;
  private final Clock clock;

  /** A spreadsheet row already read; {@code error} holds a problem found while reading it. */
  public record Row(
      int line,
      String name,
      PhysicalUnit unit,
      String category,
      BigDecimal quantity,
      BigDecimal unitPrice,
      String error)
      implements java.io.Serializable {}

  public enum Status {
    NEW_ITEM,
    EXISTING_ITEM,
    ERROR
  }

  public record PlannedRow(Row row, Status status, String message) {}

  public record Plan(List<PlannedRow> rows) {
    public long count(Status status) {
      return rows.stream().filter(row -> row.status() == status).count();
    }

    public boolean hasErrors() {
      return count(Status.ERROR) > 0;
    }
  }

  public record Result(int created, int existing) {}

  @Transactional(readOnly = true)
  public Plan plan(List<Row> rows, Instant occurredAt) {
    var seen = new HashMap<String, Integer>();
    for (Row row : rows) {
      if (row.name() != null && !row.name().isBlank()) {
        seen.merge(key(row.name()), 1, Integer::sum);
      }
    }
    var planned = new ArrayList<PlannedRow>();
    for (Row row : rows) {
      planned.add(planRow(row, occurredAt, seen));
    }
    return new Plan(planned);
  }

  @Transactional
  public Result apply(List<Row> rows, Instant occurredAt) {
    Plan plan = plan(rows, occurredAt);
    if (plan.hasErrors()) {
      throw new BusinessRuleException("Corrija as linhas com erro antes de importar");
    }
    if (plan.rows().isEmpty()) {
      throw new BusinessRuleException("A planilha não tem linhas para importar");
    }
    Instant now = clock.instant();
    int created = 0;
    for (PlannedRow planned : plan.rows()) {
      Row row = planned.row();
      ItemId itemId;
      if (planned.status() == Status.NEW_ITEM) {
        itemId = items.create(row.name(), row.unit(), row.category()).id();
        created++;
      } else {
        itemId = queries.itemByName(row.name()).orElseThrow().id();
      }
      stock.record(
          Movement.initialStock(
              new Movement.Line(itemId, row.quantity(), row.unitPrice()), occurredAt, now, NOTE));
    }
    return new Result(created, plan.rows().size() - created);
  }

  private PlannedRow planRow(Row row, Instant occurredAt, Map<String, Integer> names) {
    if (row.error() != null) {
      return error(row, row.error());
    }
    if (row.quantity() == null) {
      return error(row, "Quantidade em branco");
    }
    try {
      // Runs the same validation as a real write, without touching the database.
      var item = Item.create(row.name(), row.unit(), row.category());
      Movement.initialStock(
          new Movement.Line(item.id(), row.quantity(), row.unitPrice()),
          occurredAt,
          occurredAt,
          NOTE);
    } catch (IllegalArgumentException | NullPointerException e) {
      return error(row, e.getMessage());
    }
    if (names.getOrDefault(key(row.name()), 0) > 1) {
      return error(row, "Item repetido na planilha");
    }
    var existing = queries.itemByName(row.name());
    if (existing.isEmpty()) {
      return new PlannedRow(row, Status.NEW_ITEM, "Item novo");
    }
    var item = existing.get();
    if (item.unit() != row.unit()) {
      return error(row, "Item já cadastrado com outra unidade (" + item.unit() + ")");
    }
    if (movements.activeInitialStockAt(item.id()).isPresent()) {
      return error(row, "Item já tem estoque inicial");
    }
    if (movements
        .earliestOtherMovementAt(item.id())
        .filter(earliest -> earliest.isBefore(occurredAt))
        .isPresent()) {
      return error(row, "Item já tem movimentos antes da data da contagem");
    }
    return new PlannedRow(row, Status.EXISTING_ITEM, "Item já cadastrado: só o estoque inicial");
  }

  private static PlannedRow error(Row row, String message) {
    return new PlannedRow(row, Status.ERROR, message);
  }

  private static String key(String name) {
    return name.strip().toLowerCase(Locale.ROOT);
  }
}
