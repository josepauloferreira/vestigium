package io.github.josepauloferreira.vestigium.domain.foreman;

import io.github.josepauloferreira.vestigium.domain.Names;
import java.util.Objects;
import lombok.Getter;
import lombok.experimental.Accessors;

/** A person responsible for exits and returns. Different foremen may share a name. */
@Getter
@Accessors(fluent = true)
public final class Foreman {
  private final ForemanId id;
  private final String name;

  public Foreman(ForemanId id, String name) {
    this.id = Objects.requireNonNull(id, "Foreman ID is required");
    this.name = Names.require(name, "Nome do encarregado");
  }

  public static Foreman create(String name) {
    return new Foreman(ForemanId.newId(), name);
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
