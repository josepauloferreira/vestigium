package io.github.josepauloferreira.vestigium.domain.item;

import io.github.josepauloferreira.vestigium.domain.Names;
import java.util.Objects;
import lombok.Getter;
import lombok.experimental.Accessors;

/** A stocked item. Identity is its ID; the name is unique in the catalog (case-insensitive). */
@Getter
@Accessors(fluent = true)
public final class Item {
  private final ItemId id;
  private final String name;
  private final PhysicalUnit unit;

  public Item(ItemId id, String name, PhysicalUnit unit) {
    this.id = Objects.requireNonNull(id, "Item ID is required");
    this.name = Names.require(name, "Nome do item");
    this.unit = Objects.requireNonNull(unit, "Unidade é obrigatória");
  }

  public static Item create(String name, PhysicalUnit unit) {
    return new Item(ItemId.newId(), name, unit);
  }

  @Override
  public boolean equals(Object other) {
    return this == other || other instanceof Item item && id.equals(item.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }
}
