package io.github.josepauloferreira.vestigium.infrastructure.persistence.migration;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import java.math.BigDecimal;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Upgrades a schema holding pre-V6 data and checks that nothing is lost or rounded. */
@SpringBootTest
@Import(PostgresTestConfiguration.class)
class UnifyMovementsMigrationTest {
  @Autowired private DataSource dataSource;

  @Test
  void carriesReceiptsAndInitialStockIntoTheLedger() {
    String schema = "upgrade_" + UUID.randomUUID().toString().replace("-", "");
    flyway(schema, "5").migrate();
    var db = JdbcClient.create(dataSource);
    UUID boots = UUID.randomUUID();
    UUID bootsAgain = UUID.randomUUID();
    UUID entry = UUID.randomUUID();
    db.sql(
            "INSERT INTO "
                + schema
                + ".items VALUES (?, ' Bota 40 ', 'PAIR'), (?, 'bota 40', 'PAIR')")
        .params(boots, bootsAgain)
        .update();
    db.sql("INSERT INTO " + schema + ".initial_stock VALUES (?, 7.5, 1, '2026-10-01T00:00:00Z')")
        .param(boots)
        .update();
    db.sql("INSERT INTO " + schema + ".stock_entries VALUES (?, '2026-10-02T00:00:00Z')")
        .param(entry)
        .update();
    db.sql("INSERT INTO " + schema + ".stock_entry_lines VALUES (?, 0, ?, 2.125, 3)")
        .params(entry, boots)
        .update();

    flyway(schema, "latest").migrate();

    assertThat(
            db.sql("SELECT SUM(delta) FROM " + schema + ".movement_lines WHERE item_id = ?")
                .param(boots)
                .query(BigDecimal.class)
                .single())
        .isEqualByComparingTo("9.625");
    assertThat(
            db.sql("SELECT type FROM " + schema + ".movements ORDER BY occurred_at")
                .query(String.class)
                .list())
        .containsExactly("INITIAL_STOCK", "ENTRY");
    assertThat(db.sql("SELECT lower(name) FROM " + schema + ".items").query(String.class).list())
        .containsExactlyInAnyOrder("bota 40", "bota 40 (2)");
  }

  private Flyway flyway(String schema, String target) {
    return Flyway.configure().dataSource(dataSource).schemas(schema).target(target).load();
  }
}
