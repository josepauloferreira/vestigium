package io.github.josepauloferreira.vestigium.infrastructure.persistence.item;

import io.github.josepauloferreira.vestigium.domain.item.ItemChange;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "item_changes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class ItemChangeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private UUID itemId;

  @Enumerated(EnumType.STRING)
  private ItemChange.Field field;

  private String oldValue;
  private String newValue;
  private Instant changedAt;
  private String changedBy;

  ItemChangeEntity(ItemChange change) {
    itemId = change.itemId().value();
    field = change.field();
    oldValue = change.oldValue();
    newValue = change.newValue();
    changedAt = change.changedAt();
    changedBy = change.changedBy();
  }

  ItemChange toDomain() {
    return new ItemChange(new ItemId(itemId), field, oldValue, newValue, changedAt, changedBy);
  }
}
