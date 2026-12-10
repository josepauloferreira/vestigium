package io.github.josepauloferreira.vestigium.application.report;

import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Everything a report is computed from: the catalog, the foremen and every ledger line up to the
 * report's end, in chronological order.
 */
public record ReportData(
    List<ItemInfo> items, List<LedgerLine> lines, Map<ForemanId, String> foremen) {

  public record ItemInfo(
      ItemId id, String name, PhysicalUnit unit, String category, BigDecimal minimumStock) {}

  /** One movement line; {@code reversed} is true when its whole movement was reversed later. */
  public record LedgerLine(
      MovementId movementId,
      MovementType type,
      Instant occurredAt,
      ItemId itemId,
      BigDecimal delta,
      BigDecimal unitPrice,
      ForemanId foremanId,
      AdjustmentReason reason,
      String note,
      boolean reversed) {

    /** A movement that still counts: not reversed, and not a reversal itself. */
    public boolean live() {
      return !reversed && type != MovementType.REVERSAL;
    }

    boolean liveExit() {
      return live() && type == MovementType.EXIT;
    }

    boolean liveReturn() {
      return live() && type == MovementType.RETURN;
    }
  }

  public ReportData {
    items = List.copyOf(items);
    lines = List.copyOf(lines);
    foremen = Map.copyOf(foremen);
  }
}
