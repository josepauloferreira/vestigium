package io.github.josepauloferreira.vestigium.infrastructure.persistence.foreman;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import io.github.josepauloferreira.vestigium.VestigiumApplication;
import io.github.josepauloferreira.vestigium.application.foreman.DuplicateForemanIdException;
import io.github.josepauloferreira.vestigium.application.foreman.ForemanRepository;
import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import java.sql.SQLException;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = WebEnvironment.NONE)
@Import(PostgresTestConfiguration.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class JpaForemanRepositoryTest {

  @Autowired private ForemanRepository repository;
  @Autowired private Flyway flyway;
  @Autowired private PostgreSQLContainer postgres;
  @Autowired private PlatformTransactionManager transactionManager;
  @Autowired private JdbcTemplate jdbc;

  @ParameterizedTest
  @ValueSource(
      strings = {
        "  Synthetic OIL  ",
        "D'água; DROP TABLE foremen; --",
        "Óleo hidráulico 🛠",
        "\tSynthetic\nforeman\t"
      })
  void preservesNamesWithoutNormalization(String name) {
    Foreman foreman = foreman(name);

    repository.insert(foreman);

    assertAttributes(repository.findById(foreman.id()).orElseThrow(), foreman);
  }

  @Test
  void preservesNamesLongerThanTheDefaultVarcharLength() {
    Foreman foreman = foreman("Synthetic material ".repeat(100));

    repository.insert(foreman);

    assertAttributes(repository.findById(foreman.id()).orElseThrow(), foreman);
  }

  @Test
  void databaseRejectsMissingNamesWithoutJpa() {
    UUID id = UUID.randomUUID();
    assertThatThrownBy(() -> jdbc.update("INSERT INTO foremen (id,name) VALUES (?,NULL)", id))
        .isInstanceOf(DataIntegrityViolationException.class)
        .rootCause()
        .isInstanceOfSatisfying(
            SQLException.class, cause -> assertThat(cause.getSQLState()).isEqualTo("23502"));
    assertThat(repository.findById(new ForemanId(id))).isEmpty();
  }

  @Test
  void returnsAbsenceForUnknownIdentity() {
    assertThat(repository.findById(new ForemanId(UUID.randomUUID()))).isEmpty();
  }

  @Test
  void rejectsRepeatedIdentityWithoutOverwritingTheOriginal() {
    Foreman original = foreman("Original material");
    Foreman replacement = new Foreman(original.id(), "Different material");
    repository.insert(original);

    assertThatThrownBy(() -> repository.insert(replacement))
        .isInstanceOf(DuplicateForemanIdException.class);
    assertAttributes(repository.findById(original.id()).orElseThrow(), original);
  }

  @Test
  void rejectsRepeatedIdentityEvenWithIdenticalAttributes() {
    Foreman original = foreman("Synthetic material");
    repository.insert(original);

    assertThatThrownBy(() -> repository.insert(original))
        .isInstanceOf(DuplicateForemanIdException.class);
    assertAttributes(repository.findById(original.id()).orElseThrow(), original);
  }

  @Test
  void rejectsIdentityAlreadyLoadedInTheCurrentTransaction() {
    Foreman original = foreman("Original material");
    Foreman replacement = new Foreman(original.id(), "Different material");
    repository.insert(original);

    assertThatThrownBy(
            () ->
                new TransactionTemplate(transactionManager)
                    .executeWithoutResult(
                        status -> {
                          assertAttributes(
                              repository.findById(original.id()).orElseThrow(), original);
                          repository.insert(replacement);
                        }))
        .isInstanceOf(DuplicateForemanIdException.class);
    assertAttributes(repository.findById(original.id()).orElseThrow(), original);
  }

  @Test
  void preservesOtherDataFailuresInsteadOfReportingAnIdentityConflict() {
    Foreman foreman = foreman("Synthetic" + Character.MIN_VALUE + "material");

    assertThatThrownBy(() -> repository.insert(foreman))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThat(repository.findById(foreman.id())).isEmpty();
  }

  @Test
  void allowsSeparateIdentitiesWithTheSameName() {
    Foreman first = foreman("Synthetic material");
    Foreman second = foreman("Synthetic material");

    repository.insert(first);
    repository.insert(second);

    assertAttributes(repository.findById(first.id()).orElseThrow(), first);
    assertAttributes(repository.findById(second.id()).orElseThrow(), second);
  }

  @Test
  void appliesTheVersionedSchemaWithoutReapplyingIt() {
    assertThat(flyway.info().applied())
        .extracting(info -> info.getVersion().toString())
        .containsExactly("1", "2", "3", "4", "5");
    assertThat(flyway.migrate().migrationsExecuted).isZero();
  }

  @Test
  void retainsCommittedForemanAfterClosingAndReopeningTheApplication() {
    Foreman foreman = foreman("Persisted across application contexts");

    try (ConfigurableApplicationContext first = startApplication()) {
      first.getBean(ForemanRepository.class).insert(foreman);
    }

    try (ConfigurableApplicationContext second = startApplication()) {
      Foreman stored = second.getBean(ForemanRepository.class).findById(foreman.id()).orElseThrow();
      assertAttributes(stored, foreman);
    }
  }

  @Test
  void upgradesV4WithoutChangingExistingInventoryFacts() {
    String schema = "foreman_upgrade_" + UUID.randomUUID().toString().replace("-", "");
    Flyway v4 =
        Flyway.configure()
            .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
            .schemas(schema)
            .defaultSchema(schema)
            .target("4")
            .load();
    try {
      assertThat(v4.migrate().migrationsExecuted).isEqualTo(4);
      UUID item = UUID.randomUUID(), entry = UUID.randomUUID();
      java.sql.Timestamp time =
          java.sql.Timestamp.from(java.time.Instant.parse("2026-01-01T08:00:00.123456Z"));
      jdbc.update(
          "INSERT INTO " + schema + ".items (id,name,unit) VALUES (?,'Synthetic material','UNIT')",
          item);
      jdbc.update(
          "INSERT INTO " + schema + ".stock_entries (id,occurred_at) VALUES (?,?)", entry, time);
      jdbc.update(
          "INSERT INTO "
              + schema
              + ".stock_entry_lines (entry_id,line_number,item_id,quantity,quantity_scale) VALUES (?,0,?,3.50,2)",
          entry,
          item);
      jdbc.update(
          "INSERT INTO "
              + schema
              + ".initial_stock (item_id,quantity,quantity_scale,occurred_at) VALUES (?,2.00,2,?)",
          item,
          time);
      var beforeItem = jdbc.queryForMap("SELECT * FROM " + schema + ".items WHERE id=?", item);
      var beforeEntry =
          jdbc.queryForMap("SELECT * FROM " + schema + ".stock_entries WHERE id=?", entry);
      var beforeLine =
          jdbc.queryForMap(
              "SELECT * FROM " + schema + ".stock_entry_lines WHERE entry_id=?", entry);
      var beforeOpening =
          jdbc.queryForMap("SELECT * FROM " + schema + ".initial_stock WHERE item_id=?", item);
      Flyway latest =
          Flyway.configure()
              .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
              .schemas(schema)
              .defaultSchema(schema)
              .load();
      assertThat(latest.migrate().migrationsExecuted).isEqualTo(1);
      assertThat(jdbc.queryForMap("SELECT * FROM " + schema + ".items WHERE id=?", item))
          .isEqualTo(beforeItem);
      assertThat(jdbc.queryForMap("SELECT * FROM " + schema + ".stock_entries WHERE id=?", entry))
          .isEqualTo(beforeEntry);
      assertThat(
              jdbc.queryForMap(
                  "SELECT * FROM " + schema + ".stock_entry_lines WHERE entry_id=?", entry))
          .isEqualTo(beforeLine);
      assertThat(
              jdbc.queryForMap("SELECT * FROM " + schema + ".initial_stock WHERE item_id=?", item))
          .isEqualTo(beforeOpening);
      UUID foreman = UUID.randomUUID();
      jdbc.update(
          "INSERT INTO " + schema + ".foremen (id,name) VALUES (?,'Alex Example')", foreman);
      assertThat(
              jdbc.queryForObject(
                  "SELECT name FROM " + schema + ".foremen WHERE id=?", String.class, foreman))
          .isEqualTo("Alex Example");
      assertThat(latest.migrate().migrationsExecuted).isZero();
    } finally {
      jdbc.execute("DROP SCHEMA " + schema + " CASCADE");
    }
  }

  private ConfigurableApplicationContext startApplication() {
    return new SpringApplicationBuilder(VestigiumApplication.class)
        .web(WebApplicationType.NONE)
        .bannerMode(Banner.Mode.OFF)
        .logStartupInfo(false)
        .run(
            "--spring.datasource.url=" + postgres.getJdbcUrl(),
            "--spring.datasource.username=" + postgres.getUsername(),
            "--spring.datasource.password=" + postgres.getPassword());
  }

  private static Foreman foreman(String name) {
    return new Foreman(new ForemanId(UUID.randomUUID()), name);
  }

  private static void assertAttributes(Foreman actual, Foreman expected) {
    assertThat(actual)
        .extracting(Foreman::id, Foreman::name)
        .containsExactly(expected.id(), expected.name());
  }
}
