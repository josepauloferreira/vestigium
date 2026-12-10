package io.github.josepauloferreira.vestigium.infrastructure.web.report;

import io.github.josepauloferreira.vestigium.application.count.CountQueries;
import io.github.josepauloferreira.vestigium.application.report.ReportCalculator;
import io.github.josepauloferreira.vestigium.application.report.ReportQueries;
import io.github.josepauloferreira.vestigium.application.report.StockReport;
import io.github.josepauloferreira.vestigium.application.report.StockReport.GroupRow;
import io.github.josepauloferreira.vestigium.application.report.StockReport.ItemRow;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.Formats;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.function.ToLongFunction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** "Relatórios": the period dashboard for both logins, and the same data as an Excel file. */
@Controller
@RequiredArgsConstructor
class ReportController {
  static final int TOP_ITEMS = 15;

  private final ReportQueries queries;
  private final CountQueries counts;
  private final Formats fmt;
  private final Clock clock;

  @GetMapping("/relatorios")
  String dashboard(
      @RequestParam(name = "periodo", required = false) String key,
      @RequestParam(name = "de", required = false) String from,
      @RequestParam(name = "ate", required = false) String to,
      @RequestParam(name = "todos", defaultValue = "false") boolean all,
      Model model) {
    ReportPeriod period = period(key, from, to, model);
    Instant now = clock.instant();
    StockReport report = compute(period, now);
    StockReport previous = compute(period.previous(), now);
    boolean comparable =
        report.dataSince() != null && report.dataSince().isBefore(period.previous().to(fmt.zone()));

    List<ItemRow> moved = report.items().stream().filter(ItemRow::moved).toList();
    long maxWithdrawals = max(moved, ItemRow::withdrawals);
    model.addAttribute("period", period);
    model.addAttribute("choices", ReportPeriod.CHOICES);
    model.addAttribute("report", report);
    model.addAttribute("totals", report.totals());
    var accuracy = counts.accuracy(period.from(fmt.zone()), period.to(fmt.zone()));
    model.addAttribute("metrics", metrics(report, previous, comparable, period, accuracy));
    model.addAttribute("all", all);
    model.addAttribute("movedCount", moved.size());
    model.addAttribute(
        "items",
        moved.stream()
            .limit(all ? Long.MAX_VALUE : TOP_ITEMS)
            .map(r -> new Bar<>(r, width(r.withdrawals(), maxWithdrawals)))
            .toList());
    model.addAttribute("foremen", bars(report.foremen()));
    model.addAttribute("categories", bars(report.categories()));
    model.addAttribute(
        "abcWidths",
        report.abc().classes().stream().map(c -> css(c.share().movePointRight(2))).toList());
    // Thymeleaf forbids bean calls in plain attributes, so the chart's text is prepared here.
    var classes = report.abc().classes();
    model.addAttribute(
        "abcLabel",
        "Classe A: "
            + fmt.pct(classes.get(0).share())
            + " do valor; B: "
            + fmt.pct(classes.get(1).share())
            + "; C: "
            + fmt.pct(classes.get(2).share()));
    model.addAttribute("youngData", youngData(report, now));
    model.addAttribute("minDays", ReportCalculator.MIN_DAYS_FOR_USE);
    model.addAttribute("xlsxQuery", query(period));
    return "reports";
  }

  @GetMapping("/relatorios.xlsx")
  void download(
      @RequestParam(name = "periodo", required = false) String key,
      @RequestParam(name = "de", required = false) String from,
      @RequestParam(name = "ate", required = false) String to,
      HttpServletResponse response)
      throws IOException {
    ReportPeriod period;
    try {
      period = ReportPeriod.of(key, from, to, today());
    } catch (IllegalArgumentException e) {
      period = ReportPeriod.of(ReportPeriod.DEFAULT, null, null, today());
    }
    StockReport report = compute(period, clock.instant());
    var accuracy = counts.accuracy(period.from(fmt.zone()), period.to(fmt.zone()));
    response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    response.setHeader(
        "Content-Disposition",
        "attachment; filename=\"vestigium-relatorio-"
            + period.first()
            + "-a-"
            + period.last()
            + ".xlsx\"");
    ReportWorkbook.write(report, period, accuracy, fmt, response.getOutputStream());
  }

  /** A row with the width of its bar, in percent of the largest row ("62.5"). */
  record Bar<T>(T row, String width) {}

  /** One headline figure; {@code warn} colours it when someone should act. */
  record Metric(String label, String value, String caption, String href, boolean warn) {}

  private List<Metric> metrics(
      StockReport report,
      StockReport previous,
      boolean comparable,
      ReportPeriod period,
      CountQueries.Accuracy accuracy) {
    var t = report.totals();
    var p = previous.totals();
    String exits = "/movimentos?tipo=EXIT&de=" + period.first() + "&ate=" + period.last();
    return List.of(
        new Metric(
            "Retiradas",
            String.valueOf(t.withdrawals()),
            comparable ? change(t.withdrawals() - p.withdrawals()) : "saídas lançadas",
            exits,
            false),
        new Metric(
            "Itens retirados",
            String.valueOf(t.itemsWithdrawn()),
            "de " + report.items().size() + " itens",
            "#consumo",
            false),
        new Metric(
            "Consumo em R$",
            fmt.money2(t.consumptionValue()),
            t.itemsConsumed() == 0
                ? "nenhum item consumido"
                : t.itemsConsumedPriced() + " de " + t.itemsConsumed() + " itens têm preço",
            "#abc",
            false),
        new Metric(
            "Perdas em ajustes",
            fmt.money2(t.lossValue()),
            t.adjustmentLines() + (t.adjustmentLines() == 1 ? " ajuste" : " ajustes"),
            "#ajustes",
            t.lossValue().signum() > 0),
        new Metric(
            "Contagens que bateram",
            accuracy.rate() == null ? "—" : fmt.pct(accuracy.rate()),
            accuracy.lines() == 0
                ? "nenhuma contagem"
                : accuracy.matched() + " de " + accuracy.lines() + " itens contados",
            "/contagem",
            accuracy.rate() != null && accuracy.matched() < accuracy.lines()),
        new Metric(
            "Para repor",
            String.valueOf(t.restockItems()),
            "hoje, no mínimo ou abaixo",
            "/itens?repor=true",
            t.restockItems() > 0));
  }

  private static String change(long difference) {
    if (difference == 0) {
      return "igual ao período anterior";
    }
    return (difference > 0 ? "+" : "−") + Math.abs(difference) + " vs. período anterior";
  }

  private StockReport compute(ReportPeriod period, Instant now) {
    Instant to = period.to(fmt.zone());
    return ReportCalculator.compute(
        queries.load(to.isAfter(now) ? to : now), period.from(fmt.zone()), to, now);
  }

  private ReportPeriod period(String key, String from, String to, Model model) {
    try {
      return ReportPeriod.of(key, from, to, today());
    } catch (IllegalArgumentException e) {
      model.addAttribute("error", e.getMessage());
      return ReportPeriod.of(ReportPeriod.DEFAULT, null, null, today());
    }
  }

  private java.time.LocalDate today() {
    return clock.instant().atZone(fmt.zone()).toLocalDate();
  }

  private static List<Bar<GroupRow>> bars(List<GroupRow> groups) {
    long max = max(groups, GroupRow::withdrawals);
    return groups.stream().map(g -> new Bar<>(g, width(g.withdrawals(), max))).toList();
  }

  private static <T> long max(List<T> rows, ToLongFunction<T> value) {
    return rows.stream().mapToLong(value).max().orElse(0);
  }

  private static String width(long value, long max) {
    return max == 0
        ? "0"
        : css(
            BigDecimal.valueOf(value * 100).divide(BigDecimal.valueOf(max), 1, RoundingMode.DOWN));
  }

  private static String css(BigDecimal percent) {
    return String.format(Locale.ROOT, "%.1f", percent);
  }

  /** True while the oldest recorded movement (after the opening stock) is younger than needed. */
  private static boolean youngData(StockReport report, Instant now) {
    return report.dataSince() == null
        || java.time.Duration.between(report.dataSince(), now).toDays()
            < ReportCalculator.MIN_DAYS_FOR_USE;
  }

  private static String query(ReportPeriod period) {
    return period.custom()
        ? "periodo=" + period.key() + "&de=" + period.first() + "&ate=" + period.last()
        : "periodo=" + period.key();
  }
}
