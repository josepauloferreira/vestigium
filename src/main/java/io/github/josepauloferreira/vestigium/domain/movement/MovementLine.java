package io.github.josepauloferreira.vestigium.domain.movement;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * One item in a movement. {@code delta} is the signed effect on the item's balance: positive adds
 * stock, negative removes it. Quantities keep at most 3 decimals and prices at most 4; values with
 * more precision are rejected, never rounded.
 */
public record MovementLine(ItemId itemId, BigDecimal delta, BigDecimal unitPrice) {
  public static final int QUANTITY_SCALE = 3;
  public static final int PRICE_SCALE = 4;
  private static final BigDecimal QUANTITY_LIMIT = new BigDecimal("1000000000000");
  private static final BigDecimal PRICE_LIMIT = new BigDecimal("100000000000");

  public MovementLine {
    Objects.requireNonNull(itemId, "Item é obrigatório");
    delta =
        exact(
            Objects.requireNonNull(delta, "Quantidade é obrigatória"),
            QUANTITY_SCALE,
            QUANTITY_LIMIT,
            "Quantidade");
    if (unitPrice != null) {
      if (unitPrice.signum() < 0) {
        throw new IllegalArgumentException("Preço unitário não pode ser negativo");
      }
      unitPrice = exact(unitPrice, PRICE_SCALE, PRICE_LIMIT, "Preço unitário");
    }
  }

  public BigDecimal quantity() {
    return delta.abs();
  }

  private static BigDecimal exact(BigDecimal value, int scale, BigDecimal limit, String label) {
    if (value.stripTrailingZeros().scale() > scale) {
      throw new IllegalArgumentException(label + " aceita no máximo " + scale + " casas decimais");
    }
    if (value.abs().compareTo(limit) >= 0) {
      throw new IllegalArgumentException(label + " é grande demais");
    }
    return value.setScale(scale);
  }
}
