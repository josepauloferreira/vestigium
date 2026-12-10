package io.github.josepauloferreira.vestigium.domain.item;

import io.github.josepauloferreira.vestigium.domain.Names;
import java.math.BigDecimal;
import java.util.Objects;
import lombok.Getter;
import lombok.experimental.Accessors;

/**
 * A stocked item. Identity is its ID; the name is unique in the catalog (case-insensitive). The
 * optional category groups items for filtering and reports. The optional minimum stock is the level
 * at or below which the item should be restocked; like quantities, it keeps at most 3 decimals and
 * is never rounded.
 */
@Getter
@Accessors(fluent = true)
public final class Item {
  private static final int MINIMUM_SCALE = 3;
  private static final BigDecimal MINIMUM_LIMIT = new BigDecimal("1000000000000");

  private final ItemId id;
  private final String name;
  private final PhysicalUnit unit;
  private final String category;
  private final BigDecimal minimumStock;

  public Item(ItemId id, String name, PhysicalUnit unit, String category, BigDecimal minimumStock) {
    this.id = Objects.requireNonNull(id, "Item ID is required");
    this.name = Names.require(name, "Nome do item");
    this.unit = Objects.requireNonNull(unit, "Unidade é obrigatória");
    this.category =
        category == null || category.isBlank() ? null : Names.require(category, "Categoria", 100);
    this.minimumStock = minimum(minimumStock);
  }

  public Item(ItemId id, String name, PhysicalUnit unit, String category) {
    this(id, name, unit, category, null);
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

  /** The same item with another minimum stock; {@code null} removes the minimum. */
  public Item withMinimumStock(BigDecimal minimum) {
    return new Item(id, name, unit, category, minimum);
  }

  private static BigDecimal minimum(BigDecimal value) {
    if (value == null) {
      return null;
    }
    if (value.signum() < 0) {
      throw new IllegalArgumentException("Estoque mínimo não pode ser negativo");
    }
    if (value.stripTrailingZeros().scale() > MINIMUM_SCALE) {
      throw new IllegalArgumentException(
          "Estoque mínimo aceita no máximo " + MINIMUM_SCALE + " casas decimais");
    }
    if (value.compareTo(MINIMUM_LIMIT) >= 0) {
      throw new IllegalArgumentException("Estoque mínimo é grande demais");
    }
    return value.setScale(MINIMUM_SCALE);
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
