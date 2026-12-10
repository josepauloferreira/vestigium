package io.github.josepauloferreira.vestigium.infrastructure.persistence.movement;

import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import io.github.josepauloferreira.vestigium.infrastructure.persistence.shared.SqlValues;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class JpaStockQueries implements StockQueries {
  private static final String ITEM_BALANCES =
      "SELECT i.id, i.name, i.unit, i.category, COALESCE(SUM(l.delta), 0), i.minimum_stock"
          + " FROM items i LEFT JOIN movement_lines l ON l.item_id = i.id ";

  // Same-instant ties: the opening first, then by recording time.
  private static final String CHRONOLOGY =
      "m.occurred_at, CASE WHEN m.type = 'INITIAL_STOCK' THEN 0 ELSE 1 END, m.recorded_at, m.id";

  private final EntityManager entityManager;

  @Override
  public List<ItemBalance> items(String search) {
    String pattern = "%" + escapeLike(search == null ? "" : search.strip()) + "%";
    return entityManager
        .createNativeQuery(
            ITEM_BALANCES
                + "WHERE (unaccent(i.name) ILIKE unaccent(:pattern) ESCAPE '\\'"
                + " OR unaccent(COALESCE(i.category, '')) ILIKE unaccent(:pattern) ESCAPE '\\')"
                + " GROUP BY i.id ORDER BY lower(i.name), i.id")
        .setParameter("pattern", pattern)
        .getResultStream()
        .map(JpaStockQueries::itemBalance)
        .toList();
  }

  @Override
  public Optional<ItemBalance> item(ItemId id) {
    return entityManager
        .createNativeQuery(ITEM_BALANCES + "WHERE i.id = :id GROUP BY i.id")
        .setParameter("id", id.value())
        .getResultStream()
        .findFirst()
        .map(JpaStockQueries::itemBalance);
  }

  @Override
  public Optional<ItemBalance> itemByName(String name) {
    if (name == null || name.isBlank()) {
      return Optional.empty();
    }
    return entityManager
        .createNativeQuery(ITEM_BALANCES + "WHERE lower(i.name) = lower(:name) GROUP BY i.id")
        .setParameter("name", name.strip())
        .getResultStream()
        .findFirst()
        .map(JpaStockQueries::itemBalance);
  }

  @Override
  public List<HistoryEntry> history(ItemId id) {
    return entityManager
        .createNativeQuery(
            "SELECT m.id, m.type, m.occurred_at, m.recorded_at, f.name, m.adjustment_reason,"
                + " m.note, m.reverses_id,"
                + " EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id),"
                + " l.delta, l.unit_price,"
                + " SUM(l.delta) OVER (ORDER BY "
                + CHRONOLOGY
                + ")"
                + " FROM movement_lines l"
                + " JOIN movements m ON m.id = l.movement_id"
                + " LEFT JOIN foremen f ON f.id = m.foreman_id"
                + " WHERE l.item_id = :item ORDER BY "
                + CHRONOLOGY)
        .setParameter("item", id.value())
        .getResultStream()
        .map(
            row -> {
              Object[] c = (Object[]) row;
              return new HistoryEntry(
                  new MovementId(SqlValues.uuid(c[0])),
                  MovementType.valueOf((String) c[1]),
                  SqlValues.instant(c[2]),
                  SqlValues.instant(c[3]),
                  (String) c[4],
                  c[5] == null ? null : AdjustmentReason.valueOf((String) c[5]),
                  (String) c[6],
                  c[7] == null ? null : new MovementId(SqlValues.uuid(c[7])),
                  (Boolean) c[8],
                  (BigDecimal) c[9],
                  (BigDecimal) c[10],
                  (BigDecimal) c[11]);
            })
        .toList();
  }

  @Override
  public List<RecentLine> recent(int limit) {
    return entityManager
        .createNativeQuery(
            "SELECT m.id, m.type, m.occurred_at, i.id, i.name, i.unit, l.delta, f.name,"
                + " EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id)"
                + " FROM movement_lines l"
                + " JOIN movements m ON m.id = l.movement_id"
                + " JOIN items i ON i.id = l.item_id"
                + " LEFT JOIN foremen f ON f.id = m.foreman_id"
                + " ORDER BY m.recorded_at DESC, m.id, l.line_number LIMIT :limit")
        .setParameter("limit", limit)
        .getResultStream()
        .map(
            row -> {
              Object[] c = (Object[]) row;
              return new RecentLine(
                  new MovementId(SqlValues.uuid(c[0])),
                  MovementType.valueOf((String) c[1]),
                  SqlValues.instant(c[2]),
                  new ItemId(SqlValues.uuid(c[3])),
                  (String) c[4],
                  PhysicalUnit.valueOf((String) c[5]),
                  (BigDecimal) c[6],
                  (String) c[7],
                  (Boolean) c[8]);
            })
        .toList();
  }

  private static ItemBalance itemBalance(Object row) {
    Object[] c = (Object[]) row;
    return new ItemBalance(
        new ItemId(SqlValues.uuid(c[0])),
        (String) c[1],
        PhysicalUnit.valueOf((String) c[2]),
        (String) c[3],
        (BigDecimal) c[4],
        (BigDecimal) c[5]);
  }

  private static String escapeLike(String text) {
    return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }
}
