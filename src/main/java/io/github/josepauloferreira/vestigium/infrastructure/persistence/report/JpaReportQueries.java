package io.github.josepauloferreira.vestigium.infrastructure.persistence.report;

import io.github.josepauloferreira.vestigium.application.report.ReportData;
import io.github.josepauloferreira.vestigium.application.report.ReportData.ItemInfo;
import io.github.josepauloferreira.vestigium.application.report.ReportData.LedgerLine;
import io.github.josepauloferreira.vestigium.application.report.ReportQueries;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import io.github.josepauloferreira.vestigium.infrastructure.persistence.shared.SqlValues;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class JpaReportQueries implements ReportQueries {
  // Same order as the item history: same-instant ties put the opening first.
  private static final String CHRONOLOGY =
      "m.occurred_at, CASE WHEN m.type = 'INITIAL_STOCK' THEN 0 ELSE 1 END, m.recorded_at, m.id,"
          + " l.line_number";

  private final EntityManager entityManager;

  @Override
  public ReportData load(Instant until) {
    return new ReportData(items(), lines(until), foremen());
  }

  private List<ItemInfo> items() {
    return rows("SELECT id, name, unit, category, minimum_stock FROM items ORDER BY lower(name)")
        .stream()
        .map(
            c ->
                new ItemInfo(
                    new ItemId(SqlValues.uuid(c[0])),
                    (String) c[1],
                    PhysicalUnit.valueOf((String) c[2]),
                    (String) c[3],
                    (BigDecimal) c[4]))
        .toList();
  }

  private Map<ForemanId, String> foremen() {
    Map<ForemanId, String> names = new HashMap<>();
    for (Object[] c : rows("SELECT id, name FROM foremen")) {
      names.put(new ForemanId(SqlValues.uuid(c[0])), (String) c[1]);
    }
    return names;
  }

  private List<LedgerLine> lines(Instant until) {
    List<?> result =
        entityManager
            .createNativeQuery(
                "SELECT m.id, m.type, m.occurred_at, l.item_id, l.delta, l.unit_price,"
                    + " m.foreman_id, m.adjustment_reason, m.note,"
                    + " EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id)"
                    + " FROM movement_lines l JOIN movements m ON m.id = l.movement_id"
                    + " WHERE m.occurred_at < :until ORDER BY "
                    + CHRONOLOGY)
            .setParameter("until", until)
            .getResultList();
    return result.stream()
        .map(
            row -> {
              Object[] c = (Object[]) row;
              return new LedgerLine(
                  new MovementId(SqlValues.uuid(c[0])),
                  MovementType.valueOf((String) c[1]),
                  SqlValues.instant(c[2]),
                  new ItemId(SqlValues.uuid(c[3])),
                  (BigDecimal) c[4],
                  (BigDecimal) c[5],
                  c[6] == null ? null : new ForemanId(SqlValues.uuid(c[6])),
                  c[7] == null ? null : AdjustmentReason.valueOf((String) c[7]),
                  (String) c[8],
                  (Boolean) c[9]);
            })
        .toList();
  }

  @SuppressWarnings("unchecked")
  private List<Object[]> rows(String sql) {
    return entityManager.createNativeQuery(sql).getResultList();
  }
}
