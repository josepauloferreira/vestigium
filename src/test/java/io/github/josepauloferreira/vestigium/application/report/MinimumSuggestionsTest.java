package io.github.josepauloferreira.vestigium.application.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.josepauloferreira.vestigium.application.report.ReportData.ItemInfo;
import io.github.josepauloferreira.vestigium.application.report.ReportData.LedgerLine;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MinimumSuggestionsTest {
  private static final Instant NOW = Instant.parse("2026-12-10T00:00:00Z");

  @Test
  void dailyUseOverNinetyDaysTimesCoverRoundedUp() {
    var old = item();
    var young = item();
    var idle = item();
    var lines =
        List.of(
            line(old, MovementType.INITIAL_STOCK, "2026-08-01", "500", false),
            line(young, MovementType.INITIAL_STOCK, "2026-11-01", "50", false),
            line(idle, MovementType.INITIAL_STOCK, "2026-08-01", "9", false),
            // 45 used in the last 90 days: 0.5 per day. The reversed exit does not count.
            line(old, MovementType.EXIT, "2026-10-01", "-30", false),
            line(old, MovementType.EXIT, "2026-11-01", "-20", false),
            line(old, MovementType.RETURN, "2026-11-02", "5", false),
            line(old, MovementType.EXIT, "2026-11-03", "-40", true),
            line(young, MovementType.EXIT, "2026-11-10", "-10", false));
    var data = new ReportData(List.of(old, young, idle), lines, Map.of());

    var suggestions = MinimumSuggestions.suggest(data, NOW, 30);

    assertThat(suggestions.get(old.id())).isEqualByComparingTo("15");
    assertThat(MinimumSuggestions.suggest(data, NOW, 45).get(old.id())).isEqualByComparingTo("23");
    assertThat(suggestions).doesNotContainKeys(young.id(), idle.id());
    assertThatIllegalArgumentException().isThrownBy(() -> MinimumSuggestions.suggest(data, NOW, 0));
  }

  private static ItemInfo item() {
    return new ItemInfo(ItemId.newId(), "x", PhysicalUnit.UNIT, null, null);
  }

  private static LedgerLine line(
      ItemInfo item, MovementType type, String day, String delta, boolean reversed) {
    return new LedgerLine(
        MovementId.newId(),
        type,
        Instant.parse(day + "T00:00:00Z"),
        item.id(),
        new BigDecimal(delta),
        null,
        null,
        null,
        null,
        reversed);
  }
}
