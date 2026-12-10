package io.github.josepauloferreira.vestigium.domain.count;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StockCountTest {
  private static final Instant NOW = Instant.parse("2026-12-10T10:00:00Z");
  private final ItemId gloves = ItemId.newId();

  @Test
  void lineDifferenceIsShelfMinusSystem() {
    var line = new StockCount.Line(gloves, new BigDecimal("10"), new BigDecimal("8"));

    assertThat(line.difference()).isEqualByComparingTo("-2");
    assertThat(line.matches()).isFalse();
    assertThat(new StockCount.Line(gloves, BigDecimal.TEN, new BigDecimal("10.000")).matches())
        .isTrue();
  }

  @Test
  void rejectsNegativeOrTooPreciseCounts() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new StockCount.Line(gloves, BigDecimal.ONE, new BigDecimal("-1")))
        .withMessage("A quantidade contada não pode ser negativa");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new StockCount.Line(gloves, BigDecimal.ONE, new BigDecimal("0.0001")))
        .withMessage("A quantidade contada aceita no máximo 3 casas decimais");
  }

  @Test
  void aCountNeedsLinesAndAnAdjustmentExactlyWhenSomethingDiffers() {
    var matching = new StockCount.Line(gloves, BigDecimal.ONE, BigDecimal.ONE);
    var differing = new StockCount.Line(ItemId.newId(), BigDecimal.ONE, BigDecimal.TWO);

    assertThatIllegalArgumentException()
        .isThrownBy(() -> new StockCount(UUID.randomUUID(), NOW, "jose", null, null, List.of()))
        .withMessage("Digite a quantidade contada de pelo menos um item");
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new StockCount(
                    UUID.randomUUID(), NOW, "jose", null, null, List.of(matching, differing)));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                new StockCount(
                    UUID.randomUUID(), NOW, "jose", null, null, List.of(matching, matching)))
        .withMessage("Um item aparece duas vezes na contagem");
    var count =
        new StockCount(
            UUID.randomUUID(), NOW, "jose", "  ", MovementId.newId(), List.of(matching, differing));
    assertThat(count.matched()).isEqualTo(1);
    assertThat(count.note()).isNull();
  }
}
