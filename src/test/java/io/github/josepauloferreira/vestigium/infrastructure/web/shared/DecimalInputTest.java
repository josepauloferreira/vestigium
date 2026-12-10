package io.github.josepauloferreira.vestigium.infrastructure.web.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DecimalInputTest {

  @ParameterizedTest
  @CsvSource({"1,1", "'1,5',1.5", "' 0,75 ',0.75", "'-2,5',-2.5", "'+3',3", "'1 000',1000"})
  void readsBrazilianNumbers(String text, BigDecimal expected) {
    assertThat(DecimalInput.parse(text, "Qtd")).isEqualByComparingTo(expected);
  }

  @Test
  void blankMeansNoValue() {
    assertThat(DecimalInput.parse("  ", "Qtd")).isNull();
    assertThat(DecimalInput.parse(null, "Qtd")).isNull();
  }

  @ParameterizedTest
  @ValueSource(strings = {"1.5", "1.000", "1.000,5"})
  void refusesToGuessWhatADotMeans(String text) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> DecimalInput.parse(text, "Qtd"))
        .withMessage("Qtd: use vírgula para decimais (ex.: 1,5) e não use ponto");
  }

  @ParameterizedTest
  @ValueSource(strings = {"abc", "1,2,3", ",5", "5,"})
  void rejectsNonNumbers(String text) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> DecimalInput.parse(text, "Qtd"))
        .withMessageStartingWith("Qtd: número inválido");
  }
}
