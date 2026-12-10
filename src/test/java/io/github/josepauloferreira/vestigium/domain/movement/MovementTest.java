package io.github.josepauloferreira.vestigium.domain.movement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.Movement.Line;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MovementTest {
  private static final Instant AT = Instant.parse("2026-12-01T10:15:30.123456789Z");
  private static final Instant NOW = Instant.parse("2026-12-02T08:00:00Z");
  private final ItemId gloves = ItemId.newId();
  private final ItemId helmet = ItemId.newId();
  private final ForemanId foreman = ForemanId.newId();

  @Test
  void entryAddsStockAndKeepsOptionalPrices() {
    Movement entry =
        Movement.entry(
            List.of(
                new Line(gloves, new BigDecimal("10"), new BigDecimal("12.5")),
                Line.of(helmet, new BigDecimal("1.5"))),
            AT,
            NOW,
            " NF 123 ");

    assertThat(entry.type()).isEqualTo(MovementType.ENTRY);
    assertThat(entry.lines())
        .extracting(MovementLine::delta)
        .containsExactly(new BigDecimal("10.000"), new BigDecimal("1.500"));
    assertThat(entry.lines().getFirst().unitPrice()).isEqualTo(new BigDecimal("12.5000"));
    assertThat(entry.note()).isEqualTo("NF 123");
    assertThat(entry.occurredAt()).isEqualTo(Instant.parse("2026-12-01T10:15:30.123456Z"));
    assertThat(entry.recordedAt()).isEqualTo(NOW);
  }

  @Test
  void exitRemovesStockAndRequiresAForeman() {
    Movement exit =
        Movement.exit(foreman, List.of(Line.of(gloves, new BigDecimal("6"))), AT, NOW, null);

    assertThat(exit.lines().getFirst().delta()).isEqualTo(new BigDecimal("-6.000"));
    assertThat(exit.lines().getFirst().quantity()).isEqualTo(new BigDecimal("6.000"));
    assertThat(exit.foremanId()).isEqualTo(foreman);
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> Movement.exit(null, List.of(Line.of(gloves, BigDecimal.ONE)), AT, NOW, null))
        .withMessage("Encarregado é obrigatório em saídas e devoluções");
  }

  @Test
  void returnAddsStockAndRequiresAForeman() {
    Movement back =
        Movement.returnOf(foreman, List.of(Line.of(gloves, BigDecimal.TWO)), AT, NOW, null);

    assertThat(back.lines().getFirst().delta()).isEqualTo(new BigDecimal("2.000"));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> Movement.returnOf(null, List.of(Line.of(gloves, BigDecimal.ONE)), AT, NOW, null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "-1", "0.000"})
  void movementQuantitiesMustBePositive(String quantity) {
    var lines = List.of(Line.of(gloves, new BigDecimal(quantity)));

    assertThatIllegalArgumentException()
        .isThrownBy(() -> Movement.entry(lines, AT, NOW, null))
        .withMessage("Quantidade deve ser maior que zero");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Movement.exit(foreman, lines, AT, NOW, null));
  }

  @Test
  void rejectsMorePrecisionInsteadOfRounding() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> Movement.entry(List.of(Line.of(gloves, new BigDecimal("1.0005"))), AT, NOW, null))
        .withMessage("Quantidade aceita no máximo 3 casas decimais");
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                Movement.entry(
                    List.of(new Line(gloves, BigDecimal.ONE, new BigDecimal("0.00001"))),
                    AT,
                    NOW,
                    null))
        .withMessage("Preço unitário aceita no máximo 4 casas decimais");
    assertThat(
            Movement.entry(List.of(Line.of(gloves, new BigDecimal("1.25000"))), AT, NOW, null)
                .lines()
                .getFirst()
                .delta())
        .isEqualTo(new BigDecimal("1.250"));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                Movement.entry(
                    List.of(Line.of(gloves, new BigDecimal("1000000000000"))), AT, NOW, null))
        .withMessage("Quantidade é grande demais");
  }

  @Test
  void pricesAreOnlyForEntriesAndInitialStockAndNeverNegative() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                Movement.exit(
                    foreman,
                    List.of(new Line(gloves, BigDecimal.ONE, BigDecimal.TEN)),
                    AT,
                    NOW,
                    null))
        .withMessage("Preço unitário só vale para entradas e estoque inicial");
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                Movement.entry(
                    List.of(new Line(gloves, BigDecimal.ONE, new BigDecimal("-1"))), AT, NOW, null))
        .withMessage("Preço unitário não pode ser negativo");
  }

  @Test
  void eachItemAppearsOnceAndAtLeastOneIsRequired() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                Movement.entry(
                    List.of(Line.of(gloves, BigDecimal.ONE), Line.of(gloves, BigDecimal.TWO)),
                    AT,
                    NOW,
                    null))
        .withMessage("Cada item pode aparecer só uma vez no movimento");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Movement.entry(List.of(), AT, NOW, null))
        .withMessage("Informe pelo menos um item");
  }

  @Test
  void initialStockAllowsZeroButOneItemOnly() {
    Movement opening = Movement.initialStock(Line.of(gloves, BigDecimal.ZERO), AT, NOW, null);

    assertThat(opening.lines().getFirst().delta()).isEqualByComparingTo("0");
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> Movement.initialStock(Line.of(gloves, new BigDecimal("-1")), AT, NOW, null))
        .withMessage("Estoque inicial não pode ser negativo");
  }

  @Test
  void adjustmentLinesGoEitherWayAndNeedAReason() {
    Movement adjustment =
        Movement.adjustment(
            AdjustmentReason.PHYSICAL_COUNT,
            List.of(Line.of(gloves, new BigDecimal("5")), Line.of(helmet, new BigDecimal("-1"))),
            AT,
            NOW,
            "contagem mensal");

    assertThat(adjustment.lines())
        .extracting(MovementLine::delta)
        .containsExactly(new BigDecimal("5.000"), new BigDecimal("-1.000"));
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                Movement.adjustment(null, List.of(Line.of(gloves, BigDecimal.ONE)), AT, NOW, null))
        .withMessage("Motivo do ajuste é obrigatório");
    assertThatIllegalArgumentException()
        .isThrownBy(
            () ->
                Movement.adjustment(
                    AdjustmentReason.OTHER,
                    List.of(Line.of(gloves, BigDecimal.ZERO)),
                    AT,
                    NOW,
                    null))
        .withMessage("Ajuste não pode ter quantidade zero");
  }

  @Test
  void reversalRecordsTheExactOppositeNowAndNeedsANote() {
    Movement exit =
        Movement.exit(foreman, List.of(Line.of(gloves, new BigDecimal("50"))), AT, NOW, null);
    Instant later = NOW.plusSeconds(60);

    Movement reversal = Movement.reversalOf(exit, later, "digitei 50 em vez de 5");

    assertThat(reversal.type()).isEqualTo(MovementType.REVERSAL);
    assertThat(reversal.reverses()).isEqualTo(exit.id());
    assertThat(reversal.occurredAt()).isEqualTo(later);
    assertThat(reversal.foremanId()).isNull();
    assertThat(reversal.lines().getFirst().delta()).isEqualTo(new BigDecimal("50.000"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Movement.reversalOf(exit, later, "  "))
        .withMessage("Explique o motivo do estorno");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Movement.reversalOf(reversal, later, "x"))
        .withMessage("Um estorno não pode ser estornado");
  }

  @Test
  void notesAreLimited() {
    var lines = List.of(Line.of(gloves, BigDecimal.ONE));

    assertThat(Movement.entry(lines, AT, NOW, "x".repeat(500)).note()).hasSize(500);
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Movement.entry(lines, AT, NOW, "x".repeat(501)));
    assertThat(Movement.entry(lines, AT, NOW, "   ").note()).isNull();
  }
}
