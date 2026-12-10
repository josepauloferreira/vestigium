package io.github.josepauloferreira.vestigium.application.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.josepauloferreira.vestigium.application.report.ReportData.ItemInfo;
import io.github.josepauloferreira.vestigium.application.report.ReportData.LedgerLine;
import io.github.josepauloferreira.vestigium.application.report.StockReport.AbcClass;
import io.github.josepauloferreira.vestigium.application.report.StockReport.AbcSummary;
import io.github.josepauloferreira.vestigium.application.report.StockReport.GroupRow;
import io.github.josepauloferreira.vestigium.application.report.StockReport.ItemRow;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportCalculatorTest {
  private static final Instant JAN1 = Instant.parse("2026-01-01T00:00:00Z");
  private static final Instant FEB1 = Instant.parse("2026-02-01T00:00:00Z");
  private static final Instant MAR1 = Instant.parse("2026-03-01T00:00:00Z");

  private final ItemInfo gloves = item("Luva", PhysicalUnit.PAIR, "EPI", "5");
  private final ItemInfo oil = item("Óleo", PhysicalUnit.LITRE, "OLEO", null);
  private final ItemInfo boots = item("Bota", PhysicalUnit.PAIR, "BOTA", null);
  private final ItemInfo idle = item("Parado", PhysicalUnit.UNIT, "EPI", "5");
  private final ForemanId joao = ForemanId.newId();
  private final ForemanId maria = ForemanId.newId();
  private final List<LedgerLine> lines = new ArrayList<>();

  private StockReport february() {
    MovementId e1 = MovementId.newId();
    MovementId e3 = MovementId.newId();
    add(MovementId.newId(), MovementType.INITIAL_STOCK, JAN1, gloves, "10", "2", null, false);
    add(MovementId.newId(), MovementType.INITIAL_STOCK, JAN1, oil, "100", null, null, false);
    add(MovementId.newId(), MovementType.INITIAL_STOCK, JAN1, boots, "20", "50", null, false);
    add(MovementId.newId(), MovementType.INITIAL_STOCK, JAN1, idle, "5", "10", null, false);
    add(MovementId.newId(), MovementType.ENTRY, day("2026-01-15"), gloves, "10", "3", null, false);
    add(e1, MovementType.EXIT, FEB1, gloves, "-4", null, joao, false);
    add(e1, MovementType.EXIT, FEB1, boots, "-2", null, joao, false);
    lines.add(
        new LedgerLine(
            MovementId.newId(),
            MovementType.ADJUSTMENT,
            day("2026-02-10"),
            boots.id(),
            new BigDecimal("-1"),
            null,
            null,
            AdjustmentReason.DAMAGE_OR_LOSS,
            "rasgou",
            false));
    add(MovementId.newId(), MovementType.EXIT, day("2026-02-15"), gloves, "-2", null, maria, false);
    add(e3, MovementType.EXIT, day("2026-02-20"), oil, "-10", null, maria, true);
    add(MovementId.newId(), MovementType.REVERSAL, day("2026-02-20"), oil, "10", null, null, false);
    add(MovementId.newId(), MovementType.RETURN, day("2026-02-21"), gloves, "1", null, joao, false);
    var data =
        new ReportData(
            List.of(gloves, oil, boots, idle), lines, Map.of(joao, "João", maria, "Maria"));
    return ReportCalculator.compute(data, FEB1, MAR1, MAR1);
  }

  @Test
  void itemFiguresCountOnlyLiveExitsAndNetReturns() {
    StockReport report = february();
    ItemRow row = row(report, gloves);

    assertThat(row.withdrawals()).isEqualTo(2);
    assertThat(row.withdrawalShare()).isEqualByComparingTo("0.6667");
    assertThat(row.exits()).isEqualByComparingTo("6");
    assertThat(row.returns()).isEqualByComparingTo("1");
    assertThat(row.netOut()).isEqualByComparingTo("5");
    assertThat(row.balance()).isEqualByComparingTo("15");
    assertThat(row.unitCost()).isEqualByComparingTo("2.5");
    assertThat(row.value()).isEqualByComparingTo("12.50");
    // 20 for 0 days, 16 for 14 days, 14 for 6 days, 15 for 8 days, over 28 days.
    assertThat(row.averageBalance()).isEqualByComparingTo("15.286");
    assertThat(row.turnover()).isEqualByComparingTo("0.3271");
    assertThat(row.dailyUse()).isEqualByComparingTo("0.0847");
    assertThat(row.daysOfCover()).isEqualTo(177);
    assertThat(row.needsRestock()).isFalse();

    ItemRow oilRow = row(report, oil);
    assertThat(oilRow.withdrawals()).isZero();
    assertThat(oilRow.netOut()).isEqualByComparingTo("0");
    assertThat(oilRow.balance()).isEqualByComparingTo("100");
    assertThat(oilRow.unitCost()).isNull();
    assertThat(oilRow.value()).isNull();
  }

  @Test
  void totalsGroupsAndPareto() {
    StockReport report = february();

    assertThat(report.totals().withdrawals()).isEqualTo(2);
    assertThat(report.totals().withdrawnLines()).isEqualTo(3);
    assertThat(report.totals().itemsWithdrawn()).isEqualTo(2);
    assertThat(report.totals().returns()).isEqualTo(1);
    assertThat(report.totals().consumptionValue()).isEqualByComparingTo("112.50");
    assertThat(report.totals().itemsConsumed()).isEqualTo(2);
    assertThat(report.totals().itemsConsumedPriced()).isEqualTo(2);
    assertThat(report.totals().lossValue()).isEqualByComparingTo("50.00");
    assertThat(report.totals().adjustmentLines()).isEqualTo(1);
    assertThat(report.totals().restockItems()).isEqualTo(1);
    assertThat(report.dataSince()).isEqualTo(day("2026-01-15"));

    assertThat(report.items()).extracting(ItemRow::name).startsWith("Luva", "Bota");
    assertThat(report.foremen())
        .extracting(GroupRow::name, GroupRow::withdrawals, GroupRow::items, GroupRow::value)
        .containsExactly(
            tuple("João", 1L, 2L, new BigDecimal("110.00")),
            tuple("Maria", 1L, 1L, new BigDecimal("5.00")));
    assertThat(report.categories())
        .extracting(GroupRow::name, GroupRow::withdrawals, GroupRow::value)
        .containsExactly(
            tuple("EPI", 2L, new BigDecimal("15.00")), tuple("BOTA", 1L, new BigDecimal("100.00")));

    assertThat(report.abc().classes())
        .extracting(AbcSummary::abcClass, AbcSummary::items, AbcSummary::share)
        .containsExactly(
            tuple(AbcClass.A, 1L, new BigDecimal("0.8889")),
            tuple(AbcClass.B, 1L, new BigDecimal("0.1111")),
            tuple(AbcClass.C, 0L, new BigDecimal("0.0000")));
    assertThat(report.abc().ranked()).extracting(ItemRow::name).containsExactly("Bota", "Luva");

    assertThat(report.adjustments())
        .singleElement()
        .satisfies(
            a -> {
              assertThat(a.itemName()).isEqualTo("Bota");
              assertThat(a.value()).isEqualByComparingTo("-50.00");
            });
    assertThat(report.adjustmentReasons())
        .singleElement()
        .satisfies(
            g -> {
              assertThat(g.reason()).isEqualTo(AdjustmentReason.DAMAGE_OR_LOSS);
              assertThat(g.down()).isEqualTo(1);
              assertThat(g.lossValue()).isEqualByComparingTo("50.00");
            });

    assertThat(report.idle().items()).isEqualTo(2);
    assertThat(report.idle().value()).isEqualByComparingTo("50.00");
    assertThat(report.idle().unpricedItems()).isEqualTo(1);
    assertThat(report.idle().top()).extracting(ItemRow::name).containsExactly("Parado", "Óleo");
  }

  @Test
  void youngItemsHaveNoDailyUseAndEmptyLedgersGiveZeros() {
    add(
        MovementId.newId(),
        MovementType.INITIAL_STOCK,
        day("2026-02-20"),
        gloves,
        "3",
        null,
        null,
        false);
    var data = new ReportData(List.of(gloves, oil), lines, Map.of());

    StockReport report = ReportCalculator.compute(data, FEB1, MAR1, MAR1);

    assertThat(row(report, gloves).dailyUse()).isNull();
    assertThat(row(report, gloves).daysOfCover()).isNull();
    assertThat(row(report, gloves).averageBalance()).isEqualByComparingTo("3");
    assertThat(row(report, oil).averageBalance()).isNull();
    assertThat(report.totals().withdrawals()).isZero();
    assertThat(report.abc().ranked()).isEmpty();
    assertThat(report.dataSince()).isNull();
  }

  @Test
  void aPeriodEndingInTheFutureIsMeasuredUntilNow() {
    add(MovementId.newId(), MovementType.INITIAL_STOCK, JAN1, gloves, "10", null, null, false);
    var data = new ReportData(List.of(gloves), lines, Map.of());

    StockReport report = ReportCalculator.compute(data, FEB1, MAR1, day("2026-02-10"));

    assertThat(report.to()).isEqualTo(day("2026-02-10"));
    assertThat(row(report, gloves).averageBalance()).isEqualByComparingTo("10");
  }

  private void add(
      MovementId id,
      MovementType type,
      Instant at,
      ItemInfo item,
      String delta,
      String price,
      ForemanId foreman,
      boolean reversed) {
    lines.add(
        new LedgerLine(
            id,
            type,
            at,
            item.id(),
            new BigDecimal(delta),
            price == null ? null : new BigDecimal(price),
            foreman,
            null,
            null,
            reversed));
  }

  private static ItemRow row(StockReport report, ItemInfo item) {
    return report.items().stream().filter(r -> r.id().equals(item.id())).findFirst().orElseThrow();
  }

  private static ItemInfo item(String name, PhysicalUnit unit, String category, String minimum) {
    return new ItemInfo(
        ItemId.newId(), name, unit, category, minimum == null ? null : new BigDecimal(minimum));
  }

  private static Instant day(String date) {
    return Instant.parse(date + "T00:00:00Z");
  }
}
