package io.github.josepauloferreira.vestigium.infrastructure.web.report;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;

/**
 * A report period of whole local days, {@code first} to {@code last} inclusive. The keys are the
 * values of the {@code periodo} parameter.
 */
record ReportPeriod(String key, String title, LocalDate first, LocalDate last) {
  static final String DEFAULT = "mes";
  static final String CUSTOM = "intervalo";

  /** The quick choices, in screen order: key and label. */
  static final List<List<String>> CHOICES =
      List.of(
          List.of("mes", "Este mês"),
          List.of("mes-anterior", "Mês passado"),
          List.of("30d", "30 dias"),
          List.of("90d", "90 dias"),
          List.of("ano", "Este ano"));

  static ReportPeriod of(String key, String from, String to, LocalDate today) {
    String chosen = key == null || key.isBlank() ? DEFAULT : key;
    return switch (chosen) {
      case "mes-anterior" -> month("mes-anterior", today.minusMonths(1));
      case "30d" -> new ReportPeriod("30d", "Últimos 30 dias", today.minusDays(29), today);
      case "90d" -> new ReportPeriod("90d", "Últimos 90 dias", today.minusDays(89), today);
      case "ano" ->
          new ReportPeriod(
              "ano",
              "Ano de " + today.getYear(),
              today.withDayOfYear(1),
              today.with(TemporalAdjusters.lastDayOfYear()));
      case CUSTOM -> range(from, to);
      default -> month(DEFAULT, today);
    };
  }

  /** The period of the same kind just before this one, for comparisons. */
  ReportPeriod previous() {
    if (key.equals(DEFAULT) || key.equals("mes-anterior")) {
      return month(key, first.minusMonths(1));
    }
    if (key.equals("ano")) {
      return new ReportPeriod(key, "", first.minusYears(1), first.minusDays(1));
    }
    long days = ChronoUnit.DAYS.between(first, last) + 1;
    return new ReportPeriod(key, "", first.minusDays(days), first.minusDays(1));
  }

  Instant from(ZoneId zone) {
    return first.atStartOfDay(zone).toInstant();
  }

  Instant to(ZoneId zone) {
    return last.plusDays(1).atStartOfDay(zone).toInstant();
  }

  public boolean custom() {
    return key.equals(CUSTOM);
  }

  private static ReportPeriod month(String key, LocalDate day) {
    String name =
        day.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.of("pt", "BR"));
    return new ReportPeriod(
        key,
        Character.toUpperCase(name.charAt(0)) + name.substring(1) + " de " + day.getYear(),
        day.withDayOfMonth(1),
        day.with(TemporalAdjusters.lastDayOfMonth()));
  }

  private static ReportPeriod range(String from, String to) {
    LocalDate first = parse(from, "início");
    LocalDate last = parse(to, "fim");
    if (last.isBefore(first)) {
      LocalDate swap = first;
      first = last;
      last = swap;
    }
    return new ReportPeriod(CUSTOM, "Período escolhido", first, last);
  }

  private static LocalDate parse(String text, String label) {
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("Informe a data de " + label + " do período");
    }
    try {
      return LocalDate.parse(text.strip());
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("Data de " + label + " inválida");
    }
  }
}
