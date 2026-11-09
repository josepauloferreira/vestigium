package io.github.josepauloferreira.vestigium.domain.foreman;

import java.util.Objects;
import lombok.Getter;
import lombok.experimental.Accessors;

@Getter
@Accessors(fluent = true)
public final class Foreman {
  private final ForemanId id;
  private final String name;

  public Foreman(ForemanId id, String name) {
    this.id = Objects.requireNonNull(id, "Foreman ID is required");
    this.name = Objects.requireNonNull(name, "Foreman name is required");
    if (name.isBlank()) {
      throw new IllegalArgumentException("Foreman name must not be blank");
    }
  }

  @Override
  public boolean equals(Object other) {
    return this == other || other instanceof Foreman foreman && id.equals(foreman.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }
}
