package io.github.josepauloferreira.vestigium.infrastructure.persistence.item;

import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "items")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class ItemEntity {

  @Id private UUID id;

  private String name;

  @Enumerated(EnumType.STRING)
  private PhysicalUnit unit;

  private String category;

  private BigDecimal minimumStock;

  ItemEntity(Item item) {
    id = item.id().value();
    name = item.name();
    unit = item.unit();
    category = item.category();
    minimumStock = item.minimumStock();
  }

  void update(Item item) {
    minimumStock = item.minimumStock();
  }

  Item toDomain() {
    return new Item(new ItemId(id), name, unit, category, minimumStock);
  }
}
