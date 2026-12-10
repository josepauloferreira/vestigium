package io.github.josepauloferreira.vestigium.application.report;

import io.github.josepauloferreira.vestigium.application.report.ReportData.LedgerLine;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Suggests a minimum stock per item: the average daily use over the last {@value #HISTORY_DAYS}
 * days times the days of cover wanted (the time to buy and receive, plus a margin), rounded up to a
 * whole number. Only items with {@value #HISTORY_DAYS} days of history and some use get one.
 */
public final class MinimumSuggestions {
  public static final int HISTORY_DAYS = 90;
  public static final List<Integer> COVER_CHOICES = List.of(15, 30, 45);
  public static final int DEFAULT_COVER_DAYS = 30;

  private MinimumSuggestions() {}

  public static Map<ItemId, BigDecimal> suggest(ReportData data, Instant now, int coverDays) {
    if (coverDays <= 0) {
      throw new IllegalArgumentException("Dias de cobertura devem ser maiores que zero");
    }
    Map<ItemId, List<LedgerLine>> byItem = new HashMap<>();
    for (LedgerLine line : data.lines()) {
      byItem.computeIfAbsent(line.itemId(), id -> new ArrayList<>()).add(line);
    }
    Map<ItemId, BigDecimal> suggestions = new HashMap<>();
    byItem.forEach(
        (item, lines) -> {
          BigDecimal daily = ReportCalculator.dailyUse(lines, now, HISTORY_DAYS, HISTORY_DAYS);
          if (daily != null && daily.signum() > 0) {
            suggestions.put(
                item,
                daily
                    .multiply(BigDecimal.valueOf(coverDays))
                    .setScale(0, RoundingMode.CEILING)
                    .max(BigDecimal.ONE));
          }
        });
    return suggestions;
  }
}
