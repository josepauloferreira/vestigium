package io.github.josepauloferreira.vestigium.infrastructure.persistence.count;

import io.github.josepauloferreira.vestigium.application.count.CountRepository;
import io.github.josepauloferreira.vestigium.domain.count.StockCount;
import jakarta.persistence.EntityManager;
import java.sql.Timestamp;
import java.sql.Types;
import lombok.RequiredArgsConstructor;
import org.hibernate.Session;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
@RequiredArgsConstructor
public class JpaCountRepository implements CountRepository {
  private final EntityManager entityManager;

  @Override
  public void insert(StockCount count) {
    // Plain JDBC: the nullable note and adjustment need typed NULLs.
    entityManager.flush();
    entityManager
        .unwrap(Session.class)
        .doWork(
            connection -> {
              try (var head =
                  connection.prepareStatement(
                      "INSERT INTO stock_counts (id, counted_at, counted_by, note, adjustment_id)"
                          + " VALUES (?, ?, ?, ?, ?)")) {
                head.setObject(1, count.id());
                head.setTimestamp(2, Timestamp.from(count.countedAt()));
                head.setString(3, count.countedBy());
                if (count.note() == null) {
                  head.setNull(4, Types.VARCHAR);
                } else {
                  head.setString(4, count.note());
                }
                if (count.adjustmentId() == null) {
                  head.setNull(5, Types.OTHER);
                } else {
                  head.setObject(5, count.adjustmentId().value());
                }
                head.executeUpdate();
              }
              try (var lines =
                  connection.prepareStatement(
                      "INSERT INTO stock_count_lines (count_id, item_id, expected, counted)"
                          + " VALUES (?, ?, ?, ?)")) {
                for (var line : count.lines()) {
                  lines.setObject(1, count.id());
                  lines.setObject(2, line.itemId().value());
                  lines.setBigDecimal(3, line.expected());
                  lines.setBigDecimal(4, line.counted());
                  lines.addBatch();
                }
                lines.executeBatch();
              }
            });
  }
}
