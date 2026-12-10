package io.github.josepauloferreira.vestigium.infrastructure.web.shared;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Parses numbers typed by the operator. The comma is the decimal separator ("1,5"). A dot is
 * rejected instead of guessed: in Brazil "1.000" means one thousand, elsewhere it means one.
 */
public final class DecimalInput {
  private static final Pattern NUMBER = Pattern.compile("[+-]?\\d+(,\\d+)?");

  private DecimalInput() {}

  /** Returns null for blank input. */
  public static BigDecimal parse(String text, String label) {
    if (text == null || text.isBlank()) {
      return null;
    }
    String trimmed = text.strip().replace(" ", "");
    if (trimmed.contains(".")) {
      throw new IllegalArgumentException(
          label + ": use vírgula para decimais (ex.: 1,5) e não use ponto");
    }
    if (!NUMBER.matcher(trimmed).matches()) {
      throw new IllegalArgumentException(label + ": número inválido \"" + text.strip() + "\"");
    }
    return new BigDecimal(trimmed.replace(',', '.').replace("+", ""));
  }
}
