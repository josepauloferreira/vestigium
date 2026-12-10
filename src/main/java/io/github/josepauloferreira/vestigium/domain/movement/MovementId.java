package io.github.josepauloferreira.vestigium.domain.movement;

import java.util.Objects;
import java.util.UUID;

public record MovementId(UUID value) {
  public MovementId {
    Objects.requireNonNull(value, "Movement ID is required");
  }

  public static MovementId newId() {
    return new MovementId(UUID.randomUUID());
  }
}
