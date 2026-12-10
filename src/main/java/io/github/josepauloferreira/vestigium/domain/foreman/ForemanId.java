package io.github.josepauloferreira.vestigium.domain.foreman;

import java.util.Objects;
import java.util.UUID;

public record ForemanId(UUID value) {
  public ForemanId {
    Objects.requireNonNull(value, "Foreman ID is required");
  }

  public static ForemanId newId() {
    return new ForemanId(UUID.randomUUID());
  }
}
