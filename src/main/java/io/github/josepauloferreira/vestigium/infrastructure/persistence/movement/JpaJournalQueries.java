package io.github.josepauloferreira.vestigium.infrastructure.persistence.movement;

import io.github.josepauloferreira.vestigium.application.movement.JournalQueries;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import io.github.josepauloferreira.vestigium.infrastructure.persistence.shared.SqlValues;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class JpaJournalQueries implements JournalQueries {
  /** Exits that still count: not reversed. */
  private static final String LIVE_EXIT =
      "m.type = 'EXIT' AND NOT EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id)";

  private static final String SUMMARY =
      "SELECT m.id, m.type, m.occurred_at, m.recorded_at, f.id, f.name, m.adjustment_reason,"
          + " m.note, EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id),"
          + " m.reverses_id,"
          + " (SELECT count(*) FROM movement_lines c WHERE c.movement_id = m.id),"
          + " fl.name, fl.delta, fl.unit"
          + " FROM movements m"
          + " LEFT JOIN foremen f ON f.id = m.foreman_id"
          + " LEFT JOIN LATERAL (SELECT i.name, l.delta, i.unit FROM movement_lines l"
          + "   JOIN items i ON i.id = l.item_id WHERE l.movement_id = m.id"
          + "   ORDER BY l.line_number LIMIT 1) fl ON true";

  private static final String NEWEST_FIRST =
      " ORDER BY m.occurred_at DESC, m.recorded_at DESC, m.id";

  private final EntityManager entityManager;

  @Override
  public Page<MovementSummary> movements(Filter filter, int page, int size) {
    var where = new ArrayList<String>();
    var params = new LinkedHashMap<String, Object>();
    if (filter.type() != null) {
      where.add("m.type = :type");
      params.put("type", filter.type().name());
    }
    if (filter.foreman() != null) {
      where.add("m.foreman_id = :foreman");
      params.put("foreman", filter.foreman().value());
    }
    if (filter.item() != null) {
      where.add("m.id IN (SELECT movement_id FROM movement_lines WHERE item_id = :item)");
      params.put("item", filter.item().value());
    }
    if (filter.from() != null) {
      where.add("m.occurred_at >= :from");
      params.put("from", filter.from());
    }
    if (filter.to() != null) {
      where.add("m.occurred_at < :to");
      params.put("to", filter.to());
    }
    String sql =
        SUMMARY
            + (where.isEmpty() ? "" : " WHERE " + String.join(" AND ", where))
            + NEWEST_FIRST
            + " LIMIT :limit OFFSET :offset";
    Query query = entityManager.createNativeQuery(sql);
    params.forEach(query::setParameter);
    query.setParameter("limit", size + 1).setParameter("offset", Math.max(page, 0) * size);
    List<MovementSummary> rows = summaries(query.getResultList());
    boolean hasNext = rows.size() > size;
    return new Page<>(hasNext ? rows.subList(0, size) : rows, page, hasNext);
  }

  @Override
  public Optional<MovementDetail> movement(MovementId id) {
    List<MovementSummary> found =
        summaries(
            entityManager
                .createNativeQuery(SUMMARY + " WHERE m.id = :id")
                .setParameter("id", id.value())
                .getResultList());
    if (found.isEmpty()) {
      return Optional.empty();
    }
    List<DetailLine> lines =
        rows(
                entityManager
                    .createNativeQuery(
                        "SELECT i.id, i.name, i.unit, l.delta, l.unit_price FROM movement_lines l"
                            + " JOIN items i ON i.id = l.item_id WHERE l.movement_id = :id"
                            + " ORDER BY l.line_number")
                    .setParameter("id", id.value())
                    .getResultList())
            .stream()
            .map(
                c ->
                    new DetailLine(
                        new ItemId(SqlValues.uuid(c[0])),
                        (String) c[1],
                        PhysicalUnit.valueOf((String) c[2]),
                        (BigDecimal) c[3],
                        (BigDecimal) c[4]))
            .toList();
    List<?> reversal =
        entityManager
            .createNativeQuery("SELECT id FROM movements WHERE reverses_id = :id")
            .setParameter("id", id.value())
            .getResultList();
    MovementId reversedBy =
        reversal.isEmpty() ? null : new MovementId(SqlValues.uuid(reversal.getFirst()));
    return Optional.of(new MovementDetail(found.getFirst(), lines, reversedBy));
  }

  @Override
  public Overview overview(Instant startOfToday, Instant startOfWeek, Instant since) {
    Object[] counts =
        (Object[])
            entityManager
                .createNativeQuery(
                    "SELECT (SELECT count(*) FROM items),"
                        + " (SELECT count(*) FROM items i WHERE COALESCE((SELECT SUM(l.delta)"
                        + "   FROM movement_lines l WHERE l.item_id = i.id), 0) = 0),"
                        + " (SELECT count(*) FROM items i WHERE i.minimum_stock > 0"
                        + "   AND COALESCE((SELECT SUM(l.delta) FROM movement_lines l"
                        + "   WHERE l.item_id = i.id), 0) <= i.minimum_stock),"
                        + " (SELECT count(*) FROM movements WHERE recorded_at >= :today"
                        + "   AND type <> 'INITIAL_STOCK'),"
                        + " (SELECT count(*) FROM movements WHERE recorded_at >= :week"
                        + "   AND type <> 'INITIAL_STOCK')")
                .setParameter("today", startOfToday)
                .setParameter("week", startOfWeek)
                .getSingleResult();
    List<MovementSummary> latest =
        summaries(
            entityManager
                .createNativeQuery(
                    SUMMARY
                        + " WHERE m.type <> 'INITIAL_STOCK'"
                        + " ORDER BY m.recorded_at DESC, m.id LIMIT 8")
                .getResultList());
    return new Overview(
        number(counts[0]),
        number(counts[1]),
        number(counts[2]),
        number(counts[3]),
        number(counts[4]),
        consumption(null, since, 6),
        latest);
  }

  @Override
  public ItemActivity itemActivity(ItemId id, Instant since) {
    Object[] c =
        (Object[])
            entityManager
                .createNativeQuery(
                    "SELECT COALESCE(SUM(CASE WHEN m.type = 'EXIT' AND m.occurred_at >= :since"
                        + "   AND NOT EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id)"
                        + "   THEN -l.delta END), 0),"
                        + " COALESCE(SUM(CASE WHEN m.type = 'ENTRY' AND m.occurred_at >= :since"
                        + "   AND NOT EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id)"
                        + "   THEN l.delta END), 0),"
                        + " count(*) FILTER (WHERE m.type = 'EXIT' AND m.occurred_at >= :since"
                        + "   AND NOT EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id)),"
                        + " max(m.occurred_at)"
                        + " FROM movement_lines l JOIN movements m ON m.id = l.movement_id"
                        + " WHERE l.item_id = :item")
                .setParameter("since", since)
                .setParameter("item", id.value())
                .getSingleResult();
    return new ItemActivity(
        (BigDecimal) c[0], (BigDecimal) c[1], number(c[2]), SqlValues.instant(c[3]));
  }

  @Override
  public List<ForemanSummary> foremen(Instant since) {
    return rows(
            entityManager
                .createNativeQuery(
                    "SELECT f.id, f.name,"
                        + " (SELECT count(*) FROM movements m WHERE m.foreman_id = f.id"
                        + "   AND m.occurred_at >= :since AND "
                        + LIVE_EXIT
                        + "),"
                        + " (SELECT max(m.occurred_at) FROM movements m WHERE m.foreman_id = f.id"
                        + "   AND "
                        + LIVE_EXIT
                        + ")"
                        + " FROM foremen f ORDER BY lower(f.name), f.id")
                .setParameter("since", since)
                .getResultList())
        .stream()
        .map(
            c ->
                new ForemanSummary(
                    new ForemanId(SqlValues.uuid(c[0])),
                    (String) c[1],
                    number(c[2]),
                    SqlValues.instant(c[3])))
        .toList();
  }

  @Override
  public List<Consumption> withdrawnBy(ForemanId id, Instant since) {
    return consumption(id, since, 50);
  }

  /** Live exits since {@code since} per item, largest quantity first. */
  private List<Consumption> consumption(ForemanId foreman, Instant since, int limit) {
    Query query =
        entityManager.createNativeQuery(
            "SELECT i.id, i.name, i.unit, SUM(-l.delta), count(DISTINCT m.id)"
                + " FROM movement_lines l"
                + " JOIN movements m ON m.id = l.movement_id"
                + " JOIN items i ON i.id = l.item_id"
                + " WHERE m.occurred_at >= :since AND "
                + LIVE_EXIT
                + (foreman == null ? "" : " AND m.foreman_id = :foreman")
                + " GROUP BY i.id, i.name, i.unit ORDER BY SUM(-l.delta) DESC, lower(i.name)"
                + " LIMIT :limit");
    query.setParameter("since", since).setParameter("limit", limit);
    if (foreman != null) {
      query.setParameter("foreman", foreman.value());
    }
    return rows(query.getResultList()).stream()
        .map(
            c ->
                new Consumption(
                    new ItemId(SqlValues.uuid(c[0])),
                    (String) c[1],
                    PhysicalUnit.valueOf((String) c[2]),
                    (BigDecimal) c[3],
                    number(c[4])))
        .toList();
  }

  private static List<MovementSummary> summaries(List<?> result) {
    return rows(result).stream()
        .map(
            c -> {
              UUID foreman = SqlValues.uuid(c[4]);
              UUID reverses = SqlValues.uuid(c[9]);
              return new MovementSummary(
                  new MovementId(SqlValues.uuid(c[0])),
                  MovementType.valueOf((String) c[1]),
                  SqlValues.instant(c[2]),
                  SqlValues.instant(c[3]),
                  foreman == null ? null : new ForemanId(foreman),
                  (String) c[5],
                  c[6] == null ? null : AdjustmentReason.valueOf((String) c[6]),
                  (String) c[7],
                  (Boolean) c[8],
                  reverses == null ? null : new MovementId(reverses),
                  (int) number(c[10]),
                  (String) c[11],
                  (BigDecimal) c[12],
                  c[13] == null ? null : PhysicalUnit.valueOf((String) c[13]));
            })
        .toList();
  }

  private static List<Object[]> rows(List<?> result) {
    return result.stream().map(row -> (Object[]) row).toList();
  }

  private static long number(Object value) {
    return value == null ? 0 : ((Number) value).longValue();
  }
}
