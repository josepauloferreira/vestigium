package io.github.josepauloferreira.vestigium.domain.movement;

import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

/**
 * An immutable stock fact. Balances are the sum of line deltas; nothing is ever edited or deleted.
 * Use the factory methods: they translate operator quantities into signed deltas.
 *
 * @param occurredAt when the material physically moved (microsecond precision)
 * @param recordedAt when the operator recorded it
 * @param reverses the movement this one cancels; only for {@link MovementType#REVERSAL}
 */
public record Movement(
    MovementId id,
    MovementType type,
    Instant occurredAt,
    Instant recordedAt,
    ForemanId foremanId,
    AdjustmentReason adjustmentReason,
    String note,
    MovementId reverses,
    List<MovementLine> lines) {

  public static final int NOTE_MAX_LENGTH = 500;

  /** Operator input: a non-negative quantity, or a signed one for adjustments. */
  public record Line(ItemId itemId, BigDecimal quantity, BigDecimal unitPrice) {
    public static Line of(ItemId itemId, BigDecimal quantity) {
      return new Line(itemId, quantity, null);
    }
  }

  public Movement {
    Objects.requireNonNull(id, "Movement ID is required");
    Objects.requireNonNull(type, "Tipo de movimento é obrigatório");
    occurredAt =
        Objects.requireNonNull(occurredAt, "Data do movimento é obrigatória")
            .truncatedTo(ChronoUnit.MICROS);
    recordedAt =
        Objects.requireNonNull(recordedAt, "Data de registro é obrigatória")
            .truncatedTo(ChronoUnit.MICROS);
    note = normalizeNote(note);
    lines = List.copyOf(Objects.requireNonNull(lines, "Itens são obrigatórios"));

    if (lines.isEmpty()) {
      throw new IllegalArgumentException("Informe pelo menos um item");
    }
    var items = new HashSet<ItemId>();
    for (MovementLine line : lines) {
      if (!items.add(line.itemId())) {
        throw new IllegalArgumentException("Cada item pode aparecer só uma vez no movimento");
      }
      checkLine(type, line);
    }
    if (type == MovementType.INITIAL_STOCK && lines.size() != 1) {
      throw new IllegalArgumentException("Estoque inicial tem exatamente um item");
    }
    if (type.requiresForeman() != (foremanId != null)) {
      throw new IllegalArgumentException(
          type.requiresForeman()
              ? "Encarregado é obrigatório em saídas e devoluções"
              : "Encarregado só vale para saídas e devoluções");
    }
    if ((type == MovementType.ADJUSTMENT) != (adjustmentReason != null)) {
      throw new IllegalArgumentException(
          type == MovementType.ADJUSTMENT
              ? "Motivo do ajuste é obrigatório"
              : "Motivo só vale para ajustes");
    }
    if ((type == MovementType.REVERSAL) != (reverses != null)) {
      throw new IllegalArgumentException("Só um estorno referencia outro movimento");
    }
    if (type == MovementType.REVERSAL && note == null) {
      throw new IllegalArgumentException("Explique o motivo do estorno");
    }
  }

  public static Movement initialStock(
      Line line, Instant occurredAt, Instant recordedAt, String note) {
    return create(
        MovementType.INITIAL_STOCK, null, null, List.of(line), 1, occurredAt, recordedAt, note);
  }

  public static Movement entry(
      List<Line> lines, Instant occurredAt, Instant recordedAt, String note) {
    return create(MovementType.ENTRY, null, null, lines, 1, occurredAt, recordedAt, note);
  }

  public static Movement exit(
      ForemanId foremanId, List<Line> lines, Instant occurredAt, Instant recordedAt, String note) {
    return create(MovementType.EXIT, foremanId, null, lines, -1, occurredAt, recordedAt, note);
  }

  public static Movement returnOf(
      ForemanId foremanId, List<Line> lines, Instant occurredAt, Instant recordedAt, String note) {
    return create(MovementType.RETURN, foremanId, null, lines, 1, occurredAt, recordedAt, note);
  }

  /** Adjustment lines carry signed quantities: positive adds stock, negative removes it. */
  public static Movement adjustment(
      AdjustmentReason reason,
      List<Line> lines,
      Instant occurredAt,
      Instant recordedAt,
      String note) {
    return create(MovementType.ADJUSTMENT, null, reason, lines, 1, occurredAt, recordedAt, note);
  }

  /** Cancels {@code original} by recording its exact opposite at the time of the correction. */
  public static Movement reversalOf(Movement original, Instant now, String note) {
    Objects.requireNonNull(original, "Movimento original é obrigatório");
    if (original.type() == MovementType.REVERSAL) {
      throw new IllegalArgumentException("Um estorno não pode ser estornado");
    }
    var lines =
        original.lines().stream()
            .map(line -> new MovementLine(line.itemId(), line.delta().negate(), null))
            .toList();
    return new Movement(
        MovementId.newId(),
        MovementType.REVERSAL,
        now,
        now,
        null,
        null,
        note,
        original.id(),
        lines);
  }

  private static Movement create(
      MovementType type,
      ForemanId foremanId,
      AdjustmentReason reason,
      List<Line> input,
      int sign,
      Instant occurredAt,
      Instant recordedAt,
      String note) {
    Objects.requireNonNull(input, "Itens são obrigatórios");
    var lines =
        input.stream()
            .map(
                line -> {
                  Objects.requireNonNull(line, "Item é obrigatório");
                  var quantity =
                      Objects.requireNonNull(line.quantity(), "Quantidade é obrigatória");
                  return new MovementLine(
                      line.itemId(), sign < 0 ? quantity.negate() : quantity, line.unitPrice());
                })
            .toList();
    return new Movement(
        MovementId.newId(), type, occurredAt, recordedAt, foremanId, reason, note, null, lines);
  }

  private static void checkLine(MovementType type, MovementLine line) {
    int signum = line.delta().signum();
    boolean valid =
        switch (type) {
          case INITIAL_STOCK -> signum >= 0;
          case ENTRY, RETURN -> signum > 0;
          case EXIT -> signum < 0;
          case ADJUSTMENT -> signum != 0;
          case REVERSAL -> true;
        };
    if (!valid) {
      throw new IllegalArgumentException(
          switch (type) {
            case INITIAL_STOCK -> "Estoque inicial não pode ser negativo";
            case ADJUSTMENT -> "Ajuste não pode ter quantidade zero";
            default -> "Quantidade deve ser maior que zero";
          });
    }
    if (line.unitPrice() != null && !type.acceptsUnitPrice()) {
      throw new IllegalArgumentException("Preço unitário só vale para entradas e estoque inicial");
    }
  }

  private static String normalizeNote(String note) {
    if (note == null || note.isBlank()) {
      return null;
    }
    String stripped = note.strip();
    if (stripped.length() > NOTE_MAX_LENGTH) {
      throw new IllegalArgumentException(
          "Observação deve ter no máximo " + NOTE_MAX_LENGTH + " caracteres");
    }
    if (stripped.indexOf('\0') >= 0) {
      throw new IllegalArgumentException("Observação contém caracteres inválidos");
    }
    return stripped;
  }
}
