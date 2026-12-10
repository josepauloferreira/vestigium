package io.github.josepauloferreira.vestigium.application.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import io.github.josepauloferreira.vestigium.application.importing.InitialStockImport.Row;
import io.github.josepauloferreira.vestigium.application.importing.InitialStockImport.Status;
import io.github.josepauloferreira.vestigium.application.item.ItemService;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockService;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class InitialStockImportTest {
  private static final Instant COUNT = Instant.parse("2026-12-08T11:00:00Z");

  @Autowired private InitialStockImport importer;
  @Autowired private ItemService items;
  @Autowired private StockService stock;
  @Autowired private StockQueries queries;

  private String tag;

  @BeforeEach
  void setUp() {
    tag = " " + UUID.randomUUID().toString().substring(0, 8);
  }

  @Test
  void createsItemsWithCategoryAndTheirInitialStock() {
    var rows =
        List.of(
            row(2, "BOTA 35" + tag, PhysicalUnit.UNIT, "BOTA", "12"),
            new Row(
                3,
                "OLEO 15W40" + tag,
                PhysicalUnit.LITRE,
                "OLEO",
                new BigDecimal("20.5"),
                new BigDecimal("31.9"),
                null),
            row(4, "CABO DE AÇO" + tag, PhysicalUnit.METRE, null, "0"));

    var plan = importer.plan(rows, COUNT);
    var result = importer.apply(rows, COUNT);

    assertThat(plan.count(Status.NEW_ITEM)).isEqualTo(3);
    assertThat(result.created()).isEqualTo(3);
    var boot = queries.itemByName("bota 35" + tag).orElseThrow();
    assertThat(boot.category()).isEqualTo("BOTA");
    assertThat(boot.balance()).isEqualByComparingTo("12");
    var history = queries.history(queries.itemByName("OLEO 15W40" + tag).orElseThrow().id());
    assertThat(history)
        .singleElement()
        .satisfies(
            entry -> {
              assertThat(entry.type()).isEqualTo(MovementType.INITIAL_STOCK);
              assertThat(entry.occurredAt()).isEqualTo(COUNT);
              assertThat(entry.unitPrice()).isEqualByComparingTo("31.9");
              assertThat(entry.note()).isEqualTo(InitialStockImport.NOTE);
            });
    assertThat(queries.itemByName("CABO DE AÇO" + tag).orElseThrow().unit())
        .isEqualTo(PhysicalUnit.METRE);
  }

  @Test
  void anExistingItemOnlyGetsItsInitialStock() {
    items.create("LUVA" + tag, PhysicalUnit.PAIR);

    var rows = List.of(row(2, "luva" + tag, PhysicalUnit.PAIR, "EPI", "7"));
    assertThat(importer.plan(rows, COUNT).rows())
        .singleElement()
        .extracting(InitialStockImport.PlannedRow::status)
        .isEqualTo(Status.EXISTING_ITEM);
    var result = importer.apply(rows, COUNT);

    assertThat(result.existing()).isEqualTo(1);
    assertThat(queries.itemByName("LUVA" + tag).orElseThrow().balance()).isEqualByComparingTo("7");
  }

  @Test
  void problemsAreShownPerRowAndNothingIsWritten() {
    var withStock = items.create("CAPACETE" + tag, PhysicalUnit.UNIT);
    stock.record(
        Movement.initialStock(
            Movement.Line.of(withStock.id(), BigDecimal.ONE), COUNT, COUNT, null));
    items.create("FITA" + tag, PhysicalUnit.ROLL);

    var rows =
        List.of(
            row(2, "NOVO OK" + tag, PhysicalUnit.UNIT, null, "1"),
            row(3, "REPETIDO" + tag, PhysicalUnit.UNIT, null, "1"),
            row(4, "repetido" + tag, PhysicalUnit.UNIT, null, "2"),
            row(5, "CAPACETE" + tag, PhysicalUnit.UNIT, null, "3"),
            row(6, "FITA" + tag, PhysicalUnit.UNIT, null, "3"),
            row(7, "DECIMAIS" + tag, PhysicalUnit.KG, null, "1.0005"),
            row(8, "NEGATIVO" + tag, PhysicalUnit.KG, null, "-1"),
            new Row(9, "LIDO COM ERRO", null, null, null, null, "Unidade desconhecida: CAIXA"));

    var plan = importer.plan(rows, COUNT);

    assertThat(plan.rows())
        .extracting(InitialStockImport.PlannedRow::message)
        .containsExactly(
            "Item novo",
            "Item repetido na planilha",
            "Item repetido na planilha",
            "Item já tem estoque inicial",
            "Item já cadastrado com outra unidade (ROLL)",
            "Quantidade aceita no máximo 3 casas decimais",
            "Estoque inicial não pode ser negativo",
            "Unidade desconhecida: CAIXA");
    assertThatThrownBy(() -> importer.apply(rows, COUNT)).isInstanceOf(BusinessRuleException.class);
    assertThat(queries.itemByName("NOVO OK" + tag)).isEmpty();
  }

  @Test
  void aFailureHalfwayRollsBackTheWholeImport() {
    var item = items.create("MOVIDO" + tag, PhysicalUnit.UNIT);
    stock.record(
        Movement.entry(
            List.of(Movement.Line.of(item.id(), BigDecimal.TEN)),
            COUNT.minusSeconds(3600),
            COUNT,
            null));

    var rows =
        List.of(
            row(2, "PRIMEIRO" + tag, PhysicalUnit.UNIT, null, "1"),
            row(3, "MOVIDO" + tag, PhysicalUnit.UNIT, null, "1"));

    assertThat(importer.plan(rows, COUNT).rows().get(1).message())
        .isEqualTo("Item já tem movimentos antes da data da contagem");
    assertThatThrownBy(() -> importer.apply(rows, COUNT)).isInstanceOf(BusinessRuleException.class);
    assertThat(queries.itemByName("PRIMEIRO" + tag)).isEmpty();
  }

  private static Row row(int line, String name, PhysicalUnit unit, String category, String qty) {
    return new Row(line, name, unit, category, new BigDecimal(qty), null, null);
  }
}
