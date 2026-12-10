package io.github.josepauloferreira.vestigium.application.report;

import io.github.josepauloferreira.vestigium.application.report.ReportData.ItemInfo;
import io.github.josepauloferreira.vestigium.application.report.ReportData.LedgerLine;
import io.github.josepauloferreira.vestigium.application.report.StockReport.Abc;
import io.github.josepauloferreira.vestigium.application.report.StockReport.AbcClass;
import io.github.josepauloferreira.vestigium.application.report.StockReport.AbcSummary;
import io.github.josepauloferreira.vestigium.application.report.StockReport.AdjustmentEntry;
import io.github.josepauloferreira.vestigium.application.report.StockReport.AdjustmentGroup;
import io.github.josepauloferreira.vestigium.application.report.StockReport.GroupRow;
import io.github.josepauloferreira.vestigium.application.report.StockReport.Idle;
import io.github.josepauloferreira.vestigium.application.report.StockReport.ItemRow;
import io.github.josepauloferreira.vestigium.application.report.StockReport.Totals;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Turns the ledger into period statistics. Pure and deterministic: everything it needs comes in
 * through {@link ReportData} and the instants, so it is tested without a database.
 *
 * <p>Only live movements count as consumption: a reversed exit, and the reversal itself, are left
 * out. Balances, on the other hand, use every line, because a reversal and its original cancel out.
 */
public final class ReportCalculator {
  /** Days of history behind the daily use and the days of cover. */
  public static final int USE_WINDOW_DAYS = 90;

  /** An item needs this many days of tracking before its daily use is shown. */
  public static final int MIN_DAYS_FOR_USE = 30;

  static final BigDecimal A_LIMIT = new BigDecimal("0.80");
  static final BigDecimal B_LIMIT = new BigDecimal("0.95");
  private static final MathContext MC = MathContext.DECIMAL64;
  private static final BigDecimal SECONDS_PER_DAY = BigDecimal.valueOf(86_400);
  static final String NO_CATEGORY = "Sem categoria";

  private ReportCalculator() {}

  /**
   * Statistics for [{@code from}, {@code to}). Figures that need "now" (balance, daily use) use
   * {@code now}; a period that ends in the future is measured up to {@code now}.
   */
  public static StockReport compute(ReportData data, Instant from, Instant to, Instant now) {
    Instant end = to.isAfter(now) ? now : to;
    if (end.isBefore(from)) {
      end = from;
    }
    Map<ItemId, List<LedgerLine>> byItem = new HashMap<>();
    for (LedgerLine line : data.lines()) {
      byItem.computeIfAbsent(line.itemId(), id -> new ArrayList<>()).add(line);
    }
    Period period = new Period(from, to);

    Map<ItemId, Figures> figures = new LinkedHashMap<>();
    for (ItemInfo item : data.items()) {
      figures.put(
          item.id(), figures(item, byItem.getOrDefault(item.id(), List.of()), period, end, now));
    }
    Map<ItemId, AbcClass> abcClasses = abcClasses(figures.values());

    long withdrawnLines = figures.values().stream().mapToLong(f -> f.withdrawals).sum();
    List<ItemRow> rows =
        figures.values().stream()
            .map(f -> row(f, withdrawnLines, abcClasses.get(f.item.id())))
            .sorted(
                Comparator.comparingLong(ItemRow::withdrawals)
                    .reversed()
                    .thenComparing(ItemRow::netOut, Comparator.reverseOrder())
                    .thenComparing(r -> r.name().toLowerCase()))
            .toList();
    Map<ItemId, ItemRow> rowById = new HashMap<>();
    rows.forEach(r -> rowById.put(r.id(), r));

    List<LedgerLine> periodExits =
        data.lines().stream().filter(l -> l.liveExit() && period.contains(l)).toList();

    return new StockReport(
        from,
        end,
        data.lines().stream()
            .filter(l -> l.type() != MovementType.INITIAL_STOCK)
            .map(LedgerLine::occurredAt)
            .min(Comparator.naturalOrder())
            .orElse(null),
        totals(rows, data.lines(), period, periodExits, figures),
        rows,
        foremen(periodExits, data, rowById),
        categories(periodExits, rowById),
        abc(rows),
        adjustmentGroups(data.lines(), period, rowById),
        adjustments(data.lines(), period, rowById),
        idle(rows, figures, end));
  }

  /** Average net use per day over the window, or null with fewer than {@code minDays} tracked. */
  public static BigDecimal dailyUse(
      List<LedgerLine> itemLines, Instant now, int windowDays, int minDays) {
    if (itemLines.isEmpty()) {
      return null;
    }
    Instant trackStart = itemLines.getFirst().occurredAt();
    if (Duration.between(trackStart, now).toDays() < minDays) {
      return null;
    }
    Instant windowStart = later(now.minus(Duration.ofDays(windowDays)), trackStart);
    BigDecimal used = netOut(itemLines, new Period(windowStart, now));
    BigDecimal days = seconds(windowStart, now).divide(SECONDS_PER_DAY, MC);
    if (days.signum() <= 0) {
      return null;
    }
    return used.max(BigDecimal.ZERO).divide(days, MC).setScale(4, RoundingMode.HALF_EVEN);
  }

  // ---------------------------------------------------------------- per item

  /** Intermediate per-item numbers, before ABC classes and shares are known. */
  private record Figures(
      ItemInfo item,
      long withdrawals,
      BigDecimal exits,
      BigDecimal returns,
      BigDecimal netOut,
      BigDecimal averageBalance,
      BigDecimal balance,
      BigDecimal unitCost,
      BigDecimal value,
      BigDecimal dailyUse,
      long trackedDays,
      boolean trackedInPeriod) {}

  private static Figures figures(
      ItemInfo item, List<LedgerLine> lines, Period period, Instant end, Instant now) {
    long withdrawals = lines.stream().filter(l -> l.liveExit() && period.contains(l)).count();
    BigDecimal exits = sum(lines, l -> l.liveExit() && period.contains(l), l -> l.delta().negate());
    BigDecimal returns = sum(lines, l -> l.liveReturn() && period.contains(l), LedgerLine::delta);
    BigDecimal netOut = exits.subtract(returns);
    BigDecimal balance = sum(lines, l -> true, LedgerLine::delta);
    BigDecimal unitCost = unitCost(lines, end);
    Instant trackStart = lines.isEmpty() ? null : lines.getFirst().occurredAt();
    BigDecimal average =
        trackStart == null ? null : averageBalance(lines, later(period.from, trackStart), end);
    return new Figures(
        item,
        withdrawals,
        exits,
        returns,
        netOut,
        average,
        balance,
        unitCost,
        unitCost == null ? null : money(netOut.multiply(unitCost)),
        dailyUse(lines, now, USE_WINDOW_DAYS, MIN_DAYS_FOR_USE),
        trackStart == null ? 0 : Math.max(0, Duration.between(trackStart, now).toDays()),
        trackStart != null && trackStart.isBefore(end));
  }

  private static ItemRow row(Figures f, long withdrawnLines, AbcClass abcClass) {
    BigDecimal turnover =
        f.averageBalance == null || f.averageBalance.signum() <= 0
            ? null
            : f.netOut.divide(f.averageBalance, MC).setScale(4, RoundingMode.HALF_EVEN);
    Long cover =
        f.dailyUse == null || f.dailyUse.signum() <= 0
            ? null
            : f.balance
                .max(BigDecimal.ZERO)
                .divide(f.dailyUse, 0, RoundingMode.FLOOR)
                .longValueExact();
    BigDecimal minimum = f.item.minimumStock();
    return new ItemRow(
        f.item.id(),
        f.item.name(),
        f.item.unit(),
        f.item.category(),
        f.withdrawals,
        share(f.withdrawals, withdrawnLines),
        f.exits,
        f.returns,
        f.netOut,
        f.averageBalance,
        turnover,
        f.balance,
        f.unitCost,
        f.value,
        abcClass,
        f.dailyUse,
        cover,
        f.trackedDays,
        minimum,
        minimum != null && minimum.signum() > 0 && f.balance.compareTo(minimum) <= 0);
  }

  /**
   * Time-weighted average balance over [from, to): each balance counts for as long as it lasted.
   * Null when the window is empty.
   */
  static BigDecimal averageBalance(List<LedgerLine> lines, Instant from, Instant to) {
    if (!to.isAfter(from)) {
      return null;
    }
    BigDecimal balance = BigDecimal.ZERO;
    BigDecimal area = BigDecimal.ZERO;
    Instant previous = from;
    for (LedgerLine line : lines) {
      Instant at = line.occurredAt();
      if (at.isBefore(from)) {
        balance = balance.add(line.delta());
        continue;
      }
      if (!at.isBefore(to)) {
        break;
      }
      area = area.add(balance.multiply(seconds(previous, at)));
      balance = balance.add(line.delta());
      previous = at;
    }
    area = area.add(balance.multiply(seconds(previous, to)));
    return area.divide(seconds(from, to), MC).setScale(3, RoundingMode.HALF_EVEN);
  }

  /** Weighted average price of the priced entries and opening stock before {@code end}. */
  static BigDecimal unitCost(List<LedgerLine> lines, Instant end) {
    BigDecimal quantity = BigDecimal.ZERO;
    BigDecimal cost = BigDecimal.ZERO;
    for (LedgerLine line : lines) {
      boolean priced =
          line.live()
              && line.unitPrice() != null
              && line.delta().signum() > 0
              && (line.type() == MovementType.ENTRY || line.type() == MovementType.INITIAL_STOCK)
              && line.occurredAt().isBefore(end.plusNanos(1));
      if (priced) {
        quantity = quantity.add(line.delta());
        cost = cost.add(line.delta().multiply(line.unitPrice()));
      }
    }
    return quantity.signum() == 0
        ? null
        : cost.divide(quantity, MC).setScale(4, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal netOut(List<LedgerLine> lines, Period period) {
    return sum(lines, l -> l.liveExit() && period.contains(l), l -> l.delta().negate())
        .subtract(sum(lines, l -> l.liveReturn() && period.contains(l), LedgerLine::delta));
  }

  // ---------------------------------------------------------------- groups

  private static List<GroupRow> foremen(
      List<LedgerLine> exits, ReportData data, Map<ItemId, ItemRow> rows) {
    long movements = exits.stream().map(LedgerLine::movementId).distinct().count();
    Map<String, Group> groups = new LinkedHashMap<>();
    for (LedgerLine line : exits) {
      String key = line.foremanId() == null ? "" : line.foremanId().value().toString();
      String name = data.foremen().getOrDefault(line.foremanId(), "Sem encarregado");
      groups.computeIfAbsent(key, k -> new Group(name)).add(line, rows.get(line.itemId()));
    }
    return groups.entrySet().stream()
        .map(e -> e.getValue().row(e.getKey(), e.getValue().movements.size(), movements))
        .sorted(groupOrder())
        .toList();
  }

  private static List<GroupRow> categories(List<LedgerLine> exits, Map<ItemId, ItemRow> rows) {
    Map<String, Group> groups = new LinkedHashMap<>();
    for (LedgerLine line : exits) {
      ItemRow row = rows.get(line.itemId());
      String category = row == null || row.category() == null ? NO_CATEGORY : row.category();
      groups.computeIfAbsent(category, Group::new).add(line, row);
    }
    return groups.entrySet().stream()
        .map(e -> e.getValue().row(e.getKey(), e.getValue().lines, exits.size()))
        .sorted(groupOrder())
        .toList();
  }

  private static Comparator<GroupRow> groupOrder() {
    return Comparator.comparingLong(GroupRow::withdrawals)
        .reversed()
        .thenComparing(g -> g.name().toLowerCase());
  }

  /** Accumulates withdrawals of a foreman or a category. */
  private static final class Group {
    private final String name;
    private final Set<MovementId> movements = new HashSet<>();
    private final Set<ItemId> items = new HashSet<>();
    private long lines;
    private BigDecimal value = BigDecimal.ZERO;
    private boolean unpriced;

    Group(String name) {
      this.name = name;
    }

    void add(LedgerLine line, ItemRow row) {
      movements.add(line.movementId());
      items.add(line.itemId());
      lines++;
      if (row == null || row.unitCost() == null) {
        unpriced = true;
      } else {
        value = value.add(money(line.delta().negate().multiply(row.unitCost())));
      }
    }

    GroupRow row(String key, long withdrawals, long total) {
      return new GroupRow(
          key, name, withdrawals, share(withdrawals, total), items.size(), value, unpriced);
    }
  }

  // ---------------------------------------------------------------- ABC

  private static Map<ItemId, AbcClass> abcClasses(Iterable<Figures> all) {
    List<Figures> priced = new ArrayList<>();
    for (Figures f : all) {
      if (f.value != null && f.value.signum() > 0) {
        priced.add(f);
      }
    }
    priced.sort(Comparator.comparing(Figures::value).reversed());
    BigDecimal total = priced.stream().map(Figures::value).reduce(BigDecimal.ZERO, BigDecimal::add);
    Map<ItemId, AbcClass> classes = new HashMap<>();
    BigDecimal before = BigDecimal.ZERO;
    for (Figures f : priced) {
      BigDecimal shareBefore = before.divide(total, MC);
      classes.put(
          f.item.id(),
          shareBefore.compareTo(A_LIMIT) < 0
              ? AbcClass.A
              : shareBefore.compareTo(B_LIMIT) < 0 ? AbcClass.B : AbcClass.C);
      before = before.add(f.value);
    }
    return classes;
  }

  private static Abc abc(List<ItemRow> rows) {
    List<ItemRow> ranked =
        rows.stream()
            .filter(r -> r.abcClass() != null)
            .sorted(Comparator.comparing(ItemRow::value).reversed())
            .toList();
    BigDecimal total = ranked.stream().map(ItemRow::value).reduce(BigDecimal.ZERO, BigDecimal::add);
    List<AbcSummary> classes = new ArrayList<>();
    for (AbcClass abcClass : AbcClass.values()) {
      List<ItemRow> inClass = ranked.stream().filter(r -> r.abcClass() == abcClass).toList();
      BigDecimal value =
          inClass.stream().map(ItemRow::value).reduce(BigDecimal.ZERO, BigDecimal::add);
      classes.add(
          new AbcSummary(
              abcClass,
              inClass.size(),
              value,
              total.signum() == 0
                  ? BigDecimal.ZERO
                  : value.divide(total, MC).setScale(4, RoundingMode.HALF_EVEN)));
    }
    long unpriced =
        rows.stream().filter(r -> r.netOut().signum() > 0 && r.unitCost() == null).count();
    return new Abc(classes, ranked, total, unpriced);
  }

  // ---------------------------------------------------------------- adjustments and idle stock

  private static List<AdjustmentGroup> adjustmentGroups(
      List<LedgerLine> lines, Period period, Map<ItemId, ItemRow> rows) {
    Map<AdjustmentReason, long[]> counts = new EnumMap<>(AdjustmentReason.class);
    Map<AdjustmentReason, BigDecimal> losses = new EnumMap<>(AdjustmentReason.class);
    for (LedgerLine line : lines) {
      if (!isAdjustment(line, period)) {
        continue;
      }
      long[] c = counts.computeIfAbsent(line.reason(), r -> new long[3]);
      c[0]++;
      c[line.delta().signum() > 0 ? 1 : 2]++;
      BigDecimal value = lineValue(line, rows);
      if (value != null && line.delta().signum() < 0) {
        losses.merge(line.reason(), value.negate(), BigDecimal::add);
      }
    }
    return counts.entrySet().stream()
        .map(
            e ->
                new AdjustmentGroup(
                    e.getKey(),
                    e.getValue()[0],
                    e.getValue()[1],
                    e.getValue()[2],
                    losses.getOrDefault(e.getKey(), BigDecimal.ZERO)))
        .sorted(Comparator.comparingLong(AdjustmentGroup::lines).reversed())
        .toList();
  }

  private static List<AdjustmentEntry> adjustments(
      List<LedgerLine> lines, Period period, Map<ItemId, ItemRow> rows) {
    return lines.stream()
        .filter(l -> isAdjustment(l, period))
        .map(
            l -> {
              ItemRow row = rows.get(l.itemId());
              return new AdjustmentEntry(
                  l.movementId(),
                  l.occurredAt(),
                  l.itemId(),
                  row == null ? "?" : row.name(),
                  row == null ? null : row.unit(),
                  l.delta(),
                  l.reason(),
                  l.note(),
                  lineValue(l, rows));
            })
        .sorted(Comparator.comparing(AdjustmentEntry::occurredAt).reversed())
        .toList();
  }

  private static boolean isAdjustment(LedgerLine line, Period period) {
    return line.live() && line.type() == MovementType.ADJUSTMENT && period.contains(line);
  }

  private static BigDecimal lineValue(LedgerLine line, Map<ItemId, ItemRow> rows) {
    ItemRow row = rows.get(line.itemId());
    return row == null || row.unitCost() == null
        ? null
        : money(line.delta().multiply(row.unitCost()));
  }

  private static Idle idle(List<ItemRow> rows, Map<ItemId, Figures> figures, Instant end) {
    List<ItemRow> idle =
        rows.stream()
            .filter(r -> r.balance().signum() > 0 && r.withdrawals() == 0)
            .filter(r -> figures.get(r.id()).trackedInPeriod())
            .toList();
    BigDecimal value =
        idle.stream()
            .filter(r -> r.unitCost() != null)
            .map(r -> money(r.balance().multiply(r.unitCost())))
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    List<ItemRow> top =
        idle.stream()
            .sorted(
                Comparator.comparing(
                        (ItemRow r) ->
                            r.unitCost() == null
                                ? BigDecimal.valueOf(-1)
                                : r.balance().multiply(r.unitCost()))
                    .reversed()
                    .thenComparing(r -> r.name().toLowerCase()))
            .limit(10)
            .toList();
    return new Idle(
        idle.size(), value, idle.stream().filter(r -> r.unitCost() == null).count(), top);
  }

  // ---------------------------------------------------------------- totals and helpers

  private static Totals totals(
      List<ItemRow> rows,
      List<LedgerLine> lines,
      Period period,
      List<LedgerLine> exits,
      Map<ItemId, Figures> figures) {
    Map<ItemId, ItemRow> byId = new HashMap<>();
    rows.forEach(r -> byId.put(r.id(), r));
    BigDecimal loss =
        lines.stream()
            .filter(l -> isAdjustment(l, period) && l.delta().signum() < 0)
            .map(l -> lineValue(l, byId))
            .filter(v -> v != null)
            .map(BigDecimal::negate)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    List<ItemRow> consumed = rows.stream().filter(r -> r.netOut().signum() > 0).toList();
    return new Totals(
        exits.stream().map(LedgerLine::movementId).distinct().count(),
        exits.size(),
        rows.stream().filter(r -> r.withdrawals() > 0).count(),
        lines.stream()
            .filter(l -> l.liveReturn() && period.contains(l))
            .map(LedgerLine::movementId)
            .distinct()
            .count(),
        rows.stream()
            .map(ItemRow::value)
            .filter(v -> v != null)
            .reduce(BigDecimal.ZERO, BigDecimal::add),
        consumed.size(),
        consumed.stream().filter(r -> r.unitCost() != null).count(),
        loss,
        lines.stream().filter(l -> isAdjustment(l, period)).count(),
        rows.stream().filter(ItemRow::needsRestock).count());
  }

  private record Period(Instant from, Instant to) {
    boolean contains(LedgerLine line) {
      return !line.occurredAt().isBefore(from) && line.occurredAt().isBefore(to);
    }
  }

  private static BigDecimal sum(
      List<LedgerLine> lines,
      java.util.function.Predicate<LedgerLine> filter,
      Function<LedgerLine, BigDecimal> value) {
    return lines.stream().filter(filter).map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
  }

  private static BigDecimal share(long part, long total) {
    return total == 0
        ? BigDecimal.ZERO
        : BigDecimal.valueOf(part).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal money(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_EVEN);
  }

  private static BigDecimal seconds(Instant from, Instant to) {
    return BigDecimal.valueOf(Duration.between(from, to).toMillis()).movePointLeft(3);
  }

  private static Instant later(Instant a, Instant b) {
    return a.isAfter(b) ? a : b;
  }
}
