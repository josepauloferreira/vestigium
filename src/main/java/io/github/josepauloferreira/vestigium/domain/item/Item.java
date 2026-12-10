package io.github.josepauloferreira.vestigium.domain.item;

import io.github.josepauloferreira.vestigium.domain.Names;
import java.util.Objects;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * A stocked item. Identity is its ID; the name is unique in the catalog (case-insensitive). The
 * optional category groups items for filtering and reports.
 */
@Getter
@Accessors(fluent = true)
public final class Item {
  private final ItemId id;
  private final String name;
  private final PhysicalUnit unit;
  private final String category;

  public Item(ItemId id, String name, PhysicalUnit unit, String category) {
    this.id = Objects.requireNonNull(id, "Item ID is required");
    this.name = Names.require(name, "Nome do item");
    this.unit = Objects.requireNonNull(unit, "Unidade é obrigatória");
    this.category =
        category == null || category.isBlank() ? null : Names.require(category, "Categoria", 100);
  }

  public Item(ItemId id, String name, PhysicalUnit unit) {
    this(id, name, unit, null);
  }

  public static Item create(String name, PhysicalUnit unit, String category) {
    return new Item(ItemId.newId(), name, unit, category);
  }

  public static Item create(String name, PhysicalUnit unit) {
    return create(name, unit, null);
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
