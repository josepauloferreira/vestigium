package io.github.josepauloferreira.vestigium.application.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.tuple;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockService;
import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemChange;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.Movement.Line;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class ItemServiceTest {
  @Autowired private ItemService items;
  @Autowired private ItemRepository repository;
  @Autowired private StockQueries queries;
  @Autowired private StockService stock;

  @Test
  void settingAMinimumIsSavedAndAudited() {
    Item item = newItem();

    items.setMinimumStock(item.id(), new BigDecimal("5"), "jose");
    items.setMinimumStock(item.id(), new BigDecimal("5.000"), "jose");
    items.setMinimumStock(item.id(), new BigDecimal("8"), "jose");
    items.setMinimumStock(item.id(), null, "outro");

    assertThat(repository.findById(item.id()).orElseThrow().minimumStock()).isNull();
    assertThat(repository.changes(item.id()))
        .extracting(ItemChange::oldValue, ItemChange::newValue, ItemChange::changedBy)
        .containsExactly(
            tuple("8", null, "outro"), tuple("5", "8", "jose"), tuple(null, "5", "jose"));
    assertThat(repository.changes(item.id()))
        .allSatisfy(c -> assertThat(c.field()).isEqualTo(ItemChange.Field.MINIMUM_STOCK));
  }

  @Test
  void itemNeedsRestockAtOrBelowAPositiveMinimum() {
    Item item = newItem();
    var day = Instant.parse("2026-12-01T10:00:00Z");
    stock.record(Movement.initialStock(Line.of(item.id(), new BigDecimal("5")), day, day, null));

    assertThat(balance(item).needsRestock()).isFalse();
    items.setMinimumStock(item.id(), new BigDecimal("4"), "jose");
    assertThat(balance(item).needsRestock()).isFalse();
    items.setMinimumStock(item.id(), new BigDecimal("5"), "jose");
    assertThat(balance(item).needsRestock()).isTrue();
    items.setMinimumStock(item.id(), BigDecimal.ZERO, "jose");
    assertThat(balance(item).needsRestock()).isFalse();
  }

  @Test
  void bulkMinimumsAreAllOrNothing() {
    Item first = newItem();
    Item second = newItem();

    assertThat(
            items.setMinimumStocks(
                Map.of(first.id(), Optional.of(BigDecimal.TWO), second.id(), Optional.empty()),
                "jose"))
        .isEqualTo(1);

    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                items.setMinimumStocks(
                    Map.of(
                        first.id(),
                        Optional.of(BigDecimal.TEN),
                        second.id(),
                        Optional.of(new BigDecimal("-1"))),
                    "jose"))
        .withMessage(second.name() + ": Estoque mínimo não pode ser negativo");

    assertThat(repository.findById(first.id()).orElseThrow().minimumStock())
        .isEqualByComparingTo("2");
    assertThat(repository.changes(first.id())).hasSize(1);
  }

  private Item newItem() {
    return items.create(
        "Mínimo " + UUID.randomUUID().toString().substring(0, 8), PhysicalUnit.UNIT);
  }

  private StockQueries.ItemBalance balance(Item item) {
    return queries.item(item.id()).orElseThrow();
  }
}
