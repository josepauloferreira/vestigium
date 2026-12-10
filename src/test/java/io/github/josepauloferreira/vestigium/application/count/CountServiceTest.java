package io.github.josepauloferreira.vestigium.application.count;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import io.github.josepauloferreira.vestigium.application.item.ItemService;
import io.github.josepauloferreira.vestigium.application.movement.JournalQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockService;
import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.Movement.Line;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class CountServiceTest {
  private static final Instant DAY = Instant.parse("2026-12-01T10:00:00Z");

  @Autowired private CountService counts;
  @Autowired private CountQueries queries;
  @Autowired private ItemService items;
  @Autowired private StockService stock;
  @Autowired private StockQueries stockQueries;
  @Autowired private JournalQueries journal;

  @Test
  void differencesBecomeOneAdjustmentAndEveryLineIsKept() {
    Item gloves = item("10");
    Item boots = item("4");
    Item oil = item("7");
    Map<io.github.josepauloferreira.vestigium.domain.item.ItemId, BigDecimal> counted =
        new LinkedHashMap<>();
    counted.put(gloves.id(), new BigDecimal("8"));
    counted.put(boots.id(), new BigDecimal("4"));
    counted.put(oil.id(), new BigDecimal("9.5"));

    var count = counts.record(counted, "jose", "prateleira B");

    assertThat(count.matched()).isEqualTo(1);
    assertThat(balance(gloves)).isEqualByComparingTo("8");
    assertThat(balance(boots)).isEqualByComparingTo("4");
    assertThat(balance(oil)).isEqualByComparingTo("9.5");
    var adjustment = journal.movement(count.adjustmentId()).orElseThrow();
    assertThat(adjustment.summary().adjustmentReason()).isEqualTo(AdjustmentReason.PHYSICAL_COUNT);
    assertThat(adjustment.summary().note()).isEqualTo("Contagem rotativa: prateleira B");
    assertThat(adjustment.lines()).hasSize(2);

    var detail = queries.count(count.id()).orElseThrow();
    assertThat(detail.summary().items()).isEqualTo(3);
    assertThat(detail.summary().matched()).isEqualTo(1);
    assertThat(detail.lines().getFirst().difference().signum()).isNotZero();
    var last = queries.lastCount(gloves.id()).orElseThrow();
    assertThat(last.expected()).isEqualByComparingTo("10");
    assertThat(last.counted()).isEqualByComparingTo("8");
    assertThat(queries.accuracy(DAY, Instant.now().plusSeconds(60)).lines())
        .isGreaterThanOrEqualTo(3);
  }

  @Test
  void aCountWhereEverythingMatchesRecordsNoAdjustment() {
    Item gloves = item("3");

    var count = counts.record(Map.of(gloves.id(), new BigDecimal("3")), "jose", null);

    assertThat(count.adjustmentId()).isNull();
    assertThat(queries.lastCount(gloves.id()).orElseThrow().difference()).isZero();
    // Never-counted items come first, then the longest since their last count.
    var suggestions = queries.suggestions(100_000, DAY);
    var counted =
        suggestions.stream().filter(i -> i.id().equals(gloves.id())).findFirst().orElseThrow();
    assertThat(counted.lastCountedAt()).isNotNull();
    assertThat(suggestions.subList(0, suggestions.indexOf(counted)))
        .allSatisfy(
            i ->
                assertThat(
                        i.lastCountedAt() == null
                            || !i.lastCountedAt().isAfter(counted.lastCountedAt()))
                    .isTrue());
  }

  @Test
  void anEmptyCountIsRejected() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> counts.record(Map.of(), "jose", null))
        .withMessage("Digite a quantidade contada de pelo menos um item");
  }

  private Item item(String opening) {
    Item item =
        items.create("Contagem " + UUID.randomUUID().toString().substring(0, 8), PhysicalUnit.UNIT);
    stock.record(
        Movement.initialStock(Line.of(item.id(), new BigDecimal(opening)), DAY, DAY, null));
    return item;
  }

  private BigDecimal balance(Item item) {
    return stockQueries.item(item.id()).orElseThrow().balance();
  }
}
