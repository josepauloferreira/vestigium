package io.github.josepauloferreira.vestigium.infrastructure.persistence.count;

import io.github.josepauloferreira.vestigium.application.count.CountQueries;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.infrastructure.persistence.shared.SqlValues;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class JpaCountQueries implements CountQueries {
  private static final String LAST_COUNTED =
      "(SELECT max(c.counted_at) FROM stock_count_lines cl"
          + " JOIN stock_counts c ON c.id = cl.count_id WHERE cl.item_id = i.id)";

  private static final String SUMMARY =
      "SELECT c.id, c.counted_at, c.counted_by, count(cl.item_id),"
          + " count(*) FILTER (WHERE cl.counted = cl.expected), c.adjustment_id"
          + " FROM stock_counts c JOIN stock_count_lines cl ON cl.count_id = c.id ";

  private final EntityManager entityManager;

  @Override
  public List<CountItem> suggestions(int limit, Instant busySince) {
    return items(
        entityManager
            .createNativeQuery(
                "SELECT i.id, i.name, i.unit, i.category, "
                    + LAST_COUNTED
                    + " AS last_counted FROM items i ORDER BY last_counted NULLS FIRST,"
                    + " (SELECT count(*) FROM movement_lines l JOIN movements m"
                    + "   ON m.id = l.movement_id WHERE l.item_id = i.id AND m.type = 'EXIT'"
                    + "   AND m.occurred_at >= :since) DESC,"
                    + " lower(i.name) LIMIT :limit")
            .setParameter("since", busySince)
            .setParameter("limit", limit)
            .getResultList());
  }

  @Override
  public List<CountItem> category(String category) {
    boolean all = category == null || category.isBlank();
    var query =
        entityManager.createNativeQuery(
            "SELECT i.id, i.name, i.unit, i.category, "
                + LAST_COUNTED
                + " FROM items i"
                + (all ? "" : " WHERE i.category = :category")
                + " ORDER BY lower(i.name)");
    if (!all) {
      query.setParameter("category", category);
    }
    return items(query.getResultList());
  }

  @Override
  public List<CountSummary> recent(int limit) {
    List<?> rows =
        entityManager
            .createNativeQuery(SUMMARY + "GROUP BY c.id ORDER BY c.counted_at DESC LIMIT :limit")
            .setParameter("limit", limit)
            .getResultList();
    return rows.stream().map(JpaCountQueries::summary).toList();
  }

  @Override
  public Optional<CountDetail> count(UUID id) {
    List<?> head =
        entityManager
            .createNativeQuery(SUMMARY + "WHERE c.id = :id GROUP BY c.id")
            .setParameter("id", id)
            .getResultList();
    if (head.isEmpty()) {
      return Optional.empty();
    }
    String note =
        (String)
            entityManager
                .createNativeQuery("SELECT note FROM stock_counts WHERE id = :id")
                .setParameter("id", id)
                .getSingleResult();
    List<?> lines =
        entityManager
            .createNativeQuery(
                "SELECT i.id, i.name, i.unit, cl.expected, cl.counted FROM stock_count_lines cl"
                    + " JOIN items i ON i.id = cl.item_id WHERE cl.count_id = :id"
                    + " ORDER BY (cl.counted = cl.expected), lower(i.name)")
            .setParameter("id", id)
            .getResultList();
    return Optional.of(
        new CountDetail(
            summary(head.getFirst()),
            note,
            lines.stream()
                .map(
                    row -> {
                      Object[] c = (Object[]) row;
                      return new CountLine(
                          new ItemId(SqlValues.uuid(c[0])),
                          (String) c[1],
                          PhysicalUnit.valueOf((String) c[2]),
                          (BigDecimal) c[3],
                          (BigDecimal) c[4]);
                    })
                .toList()));
  }

  @Override
  public Optional<LastCount> lastCount(ItemId item) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                "SELECT c.id, c.counted_at, cl.expected, cl.counted FROM stock_count_lines cl"
                    + " JOIN stock_counts c ON c.id = cl.count_id WHERE cl.item_id = :item"
                    + " ORDER BY c.counted_at DESC LIMIT 1")
            .setParameter("item", item.value())
            .getResultList();
    return rows.stream()
        .findFirst()
        .map(
            row -> {
              Object[] c = (Object[]) row;
              return new LastCount(
                  SqlValues.uuid(c[0]),
                  SqlValues.instant(c[1]),
                  (BigDecimal) c[2],
                  (BigDecimal) c[3]);
            });
  }

  @Override
  public Accuracy accuracy(Instant from, Instant to) {
    Object[] c =
        (Object[])
            entityManager
                .createNativeQuery(
                    "SELECT count(*), count(*) FILTER (WHERE cl.counted = cl.expected)"
                        + " FROM stock_count_lines cl JOIN stock_counts c ON c.id = cl.count_id"
                        + " WHERE c.counted_at >= :from AND c.counted_at < :to")
                .setParameter("from", from)
                .setParameter("to", to)
                .getSingleResult();
    return new Accuracy(((Number) c[0]).longValue(), ((Number) c[1]).longValue());
  }

  private static List<CountItem> items(List<?> rows) {
    return rows.stream()
        .map(
            row -> {
              Object[] c = (Object[]) row;
              return new CountItem(
                  new ItemId(SqlValues.uuid(c[0])),
                  (String) c[1],
                  PhysicalUnit.valueOf((String) c[2]),
                  (String) c[3],
                  SqlValues.instant(c[4]));
            })
        .toList();
  }

  private static CountSummary summary(Object row) {
    Object[] c = (Object[]) row;
    return new CountSummary(
        SqlValues.uuid(c[0]),
        SqlValues.instant(c[1]),
        (String) c[2],
        ((Number) c[3]).longValue(),
        ((Number) c[4]).longValue(),
        c[5] == null ? null : new MovementId(SqlValues.uuid(c[5])));
  }
}
