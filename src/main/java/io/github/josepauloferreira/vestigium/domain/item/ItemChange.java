package io.github.josepauloferreira.vestigium.domain.item;

import java.time.Instant;
import java.util.Objects;

/**
 * One change to an item's catalog data, kept for audit. Values are stored as plain text ({@code
 * null} means "not set"); screens format them by {@link Field}.
 */
public record ItemChange(
    ItemId itemId,
    Field field,
    String oldValue,
    String newValue,
    Instant changedAt,
    String changedBy) {

  public enum Field {
    MINIMUM_STOCK
  }

  public ItemChange {
    Objects.requireNonNull(itemId, "Item é obrigatório");
    Objects.requireNonNull(field, "Campo é obrigatório");
    Objects.requireNonNull(changedAt, "Data da alteração é obrigatória");
    if (changedBy == null || changedBy.isBlank()) {
      throw new IllegalArgumentException("Usuário da alteração é obrigatório");
    }
    if (Objects.equals(oldValue, newValue)) {
      throw new IllegalArgumentException("Uma alteração precisa mudar o valor");
    }
  }
}
