package io.github.josepauloferreira.vestigium.application.movement;

import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Read models for the journal, movement details, the overview and foremen. */
public interface JournalQueries {

  /** Movements matching {@code filter}, newest occurrence first, {@code size} per page. */
  Page<MovementSummary> movements(Filter filter, int page, int size);

  Optional<MovementDetail> movement(MovementId id);

  /** Figures for the overview screen; "today" and "week" start at the given instants. */
  Overview overview(Instant startOfToday, Instant startOfWeek, Instant since);

  /** Exits and entries of one item since {@code since}, and its last movement. */
  ItemActivity itemActivity(ItemId id, Instant since);

  /** Foremen with their withdrawals since {@code since}, ordered by name. */
  List<ForemanSummary> foremen(Instant since);

  /** Items a foreman withdrew (exits that were not reversed) since {@code since}, largest first. */
  List<Consumption> withdrawnBy(ForemanId id, Instant since);

  record Filter(MovementType type, ForemanId foreman, ItemId item, Instant from, Instant to) {
    public static Filter none() {
      return new Filter(null, null, null, null, null);
    }
  }

  record Page<T>(List<T> rows, int page, boolean hasNext) {}

  record MovementSummary(
      MovementId id,
      MovementType type,
      Instant occurredAt,
      Instant recordedAt,
      ForemanId foremanId,
      String foremanName,
      AdjustmentReason adjustmentReason,
      String note,
      boolean reversed,
      MovementId reverses,
      int lineCount,
      String firstItem,
      BigDecimal firstDelta,
      PhysicalUnit firstUnit) {}

  record DetailLine(
      ItemId itemId, String itemName, PhysicalUnit unit, BigDecimal delta, BigDecimal unitPrice) {}

  record MovementDetail(MovementSummary summary, List<DetailLine> lines, MovementId reversedBy) {}

  record Consumption(
      ItemId itemId, String name, PhysicalUnit unit, BigDecimal quantity, long withdrawals) {}

  record Overview(
      long items,
      long zeroItems,
      long restockItems,
      long movementsToday,
      long movementsWeek,
      List<Consumption> topExits,
      List<MovementSummary> latest) {}

  record ItemActivity(BigDecimal exits, BigDecimal entries, long withdrawals, Instant last) {}

  record ForemanSummary(ForemanId id, String name, long withdrawals, Instant last) {}
}
