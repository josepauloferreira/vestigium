package io.github.josepauloferreira.vestigium.domain;

import java.util.Objects;

/** Normalizes the human-entered names of catalog entries. */
public final class Names {
  public static final int MAX_LENGTH = 200;

  private Names() {}

  /** Strips surrounding whitespace and rejects blank, overlong or NUL-containing names. */
  public static String require(String name, String label) {
    Objects.requireNonNull(name, label + " é obrigatório");
    String stripped = name.strip();
    if (stripped.isEmpty()) {
      throw new IllegalArgumentException(label + " não pode ficar em branco");
    }
    if (stripped.length() > MAX_LENGTH) {
      throw new IllegalArgumentException(
          label + " deve ter no máximo " + MAX_LENGTH + " caracteres");
    }
    if (stripped.indexOf('\0') >= 0) {
      throw new IllegalArgumentException(label + " contém caracteres inválidos");
    }
    return stripped;
  }
}
