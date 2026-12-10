package io.github.josepauloferreira.vestigium.infrastructure.web.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class FormatsTest {
  private final Formats fmt = new Formats("America/Sao_Paulo");

  @Test
  void formatsNumbersTheBrazilianWay() {
    assertThat(fmt.qty(new BigDecimal("1234.500"))).isEqualTo("1.234,5");
    assertThat(fmt.qty(new BigDecimal("10.000"))).isEqualTo("10");
    assertThat(fmt.signed(new BigDecimal("-2.500"))).isEqualTo("−2,5");
    assertThat(fmt.signed(new BigDecimal("3"))).isEqualTo("+3");
    assertThat(fmt.money(new BigDecimal("12.9000"))).isEqualTo("R$ 12,90");
  }

  @Test
  void showsAndReadsLocalTime() {
    Instant instant = Instant.parse("2026-12-10T13:30:00Z");

    assertThat(fmt.dateTime(instant)).isEqualTo("10/12/2026 10:30");
    assertThat(fmt.inputDateTime(instant)).isEqualTo("2026-12-10T10:30");
    assertThat(fmt.parseInputDateTime("2026-12-10T10:30")).isEqualTo(instant);
  }
}
