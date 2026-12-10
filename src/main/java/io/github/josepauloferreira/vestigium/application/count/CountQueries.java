package io.github.josepauloferreira.vestigium.application.count;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Read models for counting: what to count next, past counts and accuracy. */
public interface CountQueries {

  /**
   * Items to count next: never counted first, then the longest since their last count; ties go to
   * the items withdrawn most since {@code busySince}.
   */
  List<CountItem> suggestions(int limit, Instant busySince);

  /** Every item of a category (or every item when {@code category} is blank), by name. */
  List<CountItem> category(String category);

  List<CountSummary> recent(int limit);

  Optional<CountDetail> count(UUID id);

  Optional<LastCount> lastCount(ItemId item);

  /** Counted lines and how many matched, for counts in [from, to). */
  Accuracy accuracy(Instant from, Instant to);

  record CountItem(
      ItemId id, String name, PhysicalUnit unit, String category, Instant lastCountedAt) {}

  record CountSummary(
      UUID id,
      Instant countedAt,
      String countedBy,
      long items,
      long matched,
      MovementId adjustmentId) {}

  record CountDetail(CountSummary summary, String note, List<CountLine> lines) {}

  record CountLine(
      ItemId itemId, String name, PhysicalUnit unit, BigDecimal expected, BigDecimal counted) {
    public BigDecimal difference() {
      return counted.subtract(expected);
    }
  }

  record LastCount(UUID countId, Instant countedAt, BigDecimal expected, BigDecimal counted) {
    public BigDecimal difference() {
      return counted.subtract(expected);
    }
  }

  record Accuracy(long lines, long matched) {
    /** Fraction of counted items that matched, or null without counts. */
    public BigDecimal rate() {
      return lines == 0
          ? null
          : BigDecimal.valueOf(matched)
              .divide(BigDecimal.valueOf(lines), 4, java.math.RoundingMode.HALF_EVEN);
    }
  }
}
