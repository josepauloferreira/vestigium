package io.github.josepauloferreira.vestigium.application.movement;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Read models for screens and reports, computed from the movement ledger. */
public interface StockQueries {

  /** Items whose name or category contains {@code search} (ignoring case and accents). */
  List<ItemBalance> items(String search);

  Optional<ItemBalance> item(ItemId id);

  /** The item with exactly this name, ignoring case and surrounding spaces. */
  Optional<ItemBalance> itemByName(String name);

  /** Every line of the item in chronological order, with the balance after each one. */
  List<HistoryEntry> history(ItemId id);

  /** The most recently recorded lines, newest first. */
  List<RecentLine> recent(int limit);

  record RecentLine(
      MovementId movementId,
      MovementType type,
      Instant occurredAt,
      ItemId itemId,
      String itemName,
      PhysicalUnit unit,
      BigDecimal delta,
      String foremanName,
      boolean reversed) {}

  /** An item with its current balance and its minimum stock ({@code null} when not set). */
  record ItemBalance(
      ItemId id,
      String name,
      PhysicalUnit unit,
      String category,
      BigDecimal balance,
      BigDecimal minimumStock) {

    /** At or below a positive minimum: time to buy more. */
    public boolean needsRestock() {
      return minimumStock != null
          && minimumStock.signum() > 0
          && balance.compareTo(minimumStock) <= 0;
    }
  }

  record HistoryEntry(
      MovementId movementId,
      MovementType type,
      Instant occurredAt,
      Instant recordedAt,
      String foremanName,
      AdjustmentReason adjustmentReason,
      String note,
      MovementId reverses,
      boolean reversed,
      BigDecimal delta,
      BigDecimal unitPrice,
      BigDecimal balanceAfter) {}
}
