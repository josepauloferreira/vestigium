package io.github.josepauloferreira.vestigium.infrastructure.web.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ReportPeriodTest {
  private static final LocalDate TODAY = LocalDate.parse("2026-12-10");

  @Test
  void quickChoices() {
    assertThat(ReportPeriod.of(null, null, null, TODAY))
        .extracting(ReportPeriod::title, ReportPeriod::first, ReportPeriod::last)
        .containsExactly(
            "Dezembro de 2026", LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-31"));
    assertThat(ReportPeriod.of("mes-anterior", null, null, TODAY).first())
        .isEqualTo(LocalDate.parse("2026-11-01"));
    assertThat(ReportPeriod.of("30d", null, null, TODAY).first())
        .isEqualTo(LocalDate.parse("2026-11-11"));
    assertThat(ReportPeriod.of("ano", null, null, TODAY).last())
        .isEqualTo(LocalDate.parse("2026-12-31"));
    assertThat(ReportPeriod.of("qualquer", null, null, TODAY).key()).isEqualTo("mes");
  }

  @Test
  void previousPeriodHasTheSameShape() {
    assertThat(ReportPeriod.of("mes", null, null, TODAY).previous())
        .extracting(ReportPeriod::first, ReportPeriod::last)
        .containsExactly(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"));
    assertThat(ReportPeriod.of("30d", null, null, TODAY).previous())
        .extracting(ReportPeriod::first, ReportPeriod::last)
        .containsExactly(LocalDate.parse("2026-10-12"), LocalDate.parse("2026-11-10"));
  }

  @Test
  void customRangeIsOrderedAndValidated() {
    assertThat(ReportPeriod.of("intervalo", "2026-12-09", "2026-12-01", TODAY))
        .extracting(ReportPeriod::first, ReportPeriod::last)
        .containsExactly(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-09"));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ReportPeriod.of("intervalo", "ontem", "2026-12-01", TODAY))
        .withMessage("Data de início inválida");
  }
}
