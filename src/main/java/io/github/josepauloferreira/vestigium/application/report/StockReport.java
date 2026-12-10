package io.github.josepauloferreira.vestigium.application.report;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Statistics of one period, computed from the ledger. Shares are fractions (0.25 = 25%). A {@code
 * null} figure means "cannot be computed" (no price, not enough history), never zero.
 */
public record StockReport(
    Instant from,
    Instant to,
    Instant dataSince,
    Totals totals,
    List<ItemRow> items,
    List<GroupRow> foremen,
    List<GroupRow> categories,
    Abc abc,
    List<AdjustmentGroup> adjustmentReasons,
    List<AdjustmentEntry> adjustments,
    Idle idle) {

  /** Headline figures of the period. */
  public record Totals(
      long withdrawals,
      long withdrawnLines,
      long itemsWithdrawn,
      long returns,
      BigDecimal consumptionValue,
      long itemsConsumed,
      long itemsConsumedPriced,
      BigDecimal lossValue,
      long adjustmentLines,
      long restockItems) {}

  /**
   * One item in the period.
   *
   * <ul>
   *   <li>{@code withdrawals}: exits that included the item; {@code withdrawalShare}: its fraction
   *       of all withdrawn lines.
   *   <li>{@code netOut}: exits minus returns.
   *   <li>{@code turnover}: net out ÷ average balance (1 = the average stock was used once).
   *   <li>{@code dailyUse}: average net use per day over the last {@value
   *       ReportCalculator#USE_WINDOW_DAYS} days, once the item has {@value
   *       ReportCalculator#MIN_DAYS_FOR_USE} days of tracking; {@code daysOfCover}: how long the
   *       current balance lasts at that pace.
   * </ul>
   */
  public record ItemRow(
      ItemId id,
      String name,
      PhysicalUnit unit,
      String category,
      long withdrawals,
      BigDecimal withdrawalShare,
      BigDecimal exits,
      BigDecimal returns,
      BigDecimal netOut,
      BigDecimal averageBalance,
      BigDecimal turnover,
      BigDecimal balance,
      BigDecimal unitCost,
      BigDecimal value,
      AbcClass abcClass,
      BigDecimal dailyUse,
      Long daysOfCover,
      long trackedDays,
      BigDecimal minimumStock,
      boolean needsRestock) {

    public boolean moved() {
      return withdrawals > 0 || returns.signum() != 0;
    }
  }

  /** A foreman or a category. {@code key} is the foreman ID or the category name. */
  public record GroupRow(
      String key,
      String name,
      long withdrawals,
      BigDecimal share,
      long items,
      BigDecimal value,
      boolean partlyUnpriced) {}

  public enum AbcClass {
    A,
    B,
    C
  }

  /** Pareto split of the priced consumption: A up to 80% of the value, B up to 95%, C the rest. */
  public record Abc(
      List<AbcSummary> classes, List<ItemRow> ranked, BigDecimal value, long unpricedItems) {}

  public record AbcSummary(AbcClass abcClass, long items, BigDecimal value, BigDecimal share) {}

  public record AdjustmentGroup(
      AdjustmentReason reason, long lines, long up, long down, BigDecimal lossValue) {}

  public record AdjustmentEntry(
      MovementId movementId,
      Instant occurredAt,
      ItemId itemId,
      String itemName,
      PhysicalUnit unit,
      BigDecimal delta,
      AdjustmentReason reason,
      String note,
      BigDecimal value) {}

  /** Items with stock and no exit in the period: money standing on the shelf. */
  public record Idle(long items, BigDecimal value, long unpricedItems, List<ItemRow> top) {}
}
