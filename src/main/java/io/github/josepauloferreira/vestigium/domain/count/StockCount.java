package io.github.josepauloferreira.vestigium.domain.count;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * A physical count of some items: for each, the balance the system expected and the quantity found
 * on the shelf. Differences were recorded as {@code adjustmentId} (null when everything matched).
 */
public record StockCount(
    UUID id,
    Instant countedAt,
    String countedBy,
    String note,
    MovementId adjustmentId,
    List<Line> lines) {

  /** One counted item. {@code counted} keeps at most 3 decimals and is never negative. */
  public record Line(ItemId itemId, BigDecimal expected, BigDecimal counted) {
    public Line {
      Objects.requireNonNull(itemId, "Item é obrigatório");
      Objects.requireNonNull(expected, "Saldo esperado é obrigatório");
      Objects.requireNonNull(counted, "Quantidade contada é obrigatória");
      if (counted.signum() < 0) {
        throw new IllegalArgumentException("A quantidade contada não pode ser negativa");
      }
      if (counted.stripTrailingZeros().scale() > 3) {
        throw new IllegalArgumentException(
            "A quantidade contada aceita no máximo 3 casas decimais");
      }
      counted = counted.setScale(3);
      expected = expected.setScale(3);
    }

    /** Shelf minus system: positive means more on the shelf than recorded. */
    public BigDecimal difference() {
      return counted.subtract(expected);
    }

    public boolean matches() {
      return difference().signum() == 0;
    }
  }

  public StockCount {
    Objects.requireNonNull(id, "Count ID is required");
    Objects.requireNonNull(countedAt, "Data da contagem é obrigatória");
    if (countedBy == null || countedBy.isBlank()) {
      throw new IllegalArgumentException("Quem contou é obrigatório");
    }
    if (note != null && note.isBlank()) {
      note = null;
    }
    if (note != null && note.strip().length() > Movement.NOTE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Observação deve ter no máximo " + Movement.NOTE_MAX_LENGTH + " caracteres");
    }
    note = note == null ? null : note.strip();
    lines = List.copyOf(lines);
    if (lines.isEmpty()) {
      throw new IllegalArgumentException("Digite a quantidade contada de pelo menos um item");
    }
    var seen = new HashSet<ItemId>();
    for (Line line : lines) {
      if (!seen.add(line.itemId())) {
        throw new IllegalArgumentException("Um item aparece duas vezes na contagem");
      }
    }
    boolean differs = lines.stream().anyMatch(l -> !l.matches());
    if (differs != (adjustmentId != null)) {
      throw new IllegalArgumentException("Differences and the adjustment must go together");
    }
  }

  public long matched() {
    return lines.stream().filter(Line::matches).count();
  }
}
