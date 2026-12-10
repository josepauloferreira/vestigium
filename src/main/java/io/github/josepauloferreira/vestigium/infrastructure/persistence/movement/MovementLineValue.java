package io.github.josepauloferreira.vestigium.infrastructure.persistence.movement;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementLine;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Embeddable
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class MovementLineValue {

  @Column(name = "item_id")
  private UUID itemId;

  private BigDecimal delta;

  @Column(name = "unit_price")
  private BigDecimal unitPrice;

  MovementLineValue(MovementLine line) {
    itemId = line.itemId().value();
    delta = line.delta();
    unitPrice = line.unitPrice();
  }

  MovementLine toDomain() {
    return new MovementLine(new ItemId(itemId), delta, unitPrice);
  }
}
