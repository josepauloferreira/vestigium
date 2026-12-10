package io.github.josepauloferreira.vestigium.application.count;

import io.github.josepauloferreira.vestigium.application.movement.MovementRepository;
import io.github.josepauloferreira.vestigium.application.movement.StockService;
import io.github.josepauloferreira.vestigium.application.shared.NotFoundException;
import io.github.josepauloferreira.vestigium.domain.count.StockCount;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records a physical count: compares each counted quantity with the current balance, records the
 * differences as one ADJUSTMENT with reason PHYSICAL_COUNT, and keeps every counted line (matched
 * or not) for audit.
 */
@Service
@RequiredArgsConstructor
public class CountService {
  static final String ADJUSTMENT_NOTE = "Contagem rotativa";

  private final MovementRepository movements;
  private final StockService stock;
  private final CountRepository counts;
  private final Clock clock;

  @Transactional
  public StockCount record(Map<ItemId, BigDecimal> counted, String user, String note) {
    if (counted.isEmpty()) {
      throw new IllegalArgumentException("Digite a quantidade contada de pelo menos um item");
    }
    var ids = List.copyOf(counted.keySet());
    // Lock first, so no movement can change a balance between reading it and adjusting it.
    if (movements.lockItems(ids).size() != ids.size()) {
      throw new NotFoundException("Item não encontrado");
    }
    var balances = movements.balances(ids);
    var lines = new ArrayList<StockCount.Line>();
    Map<ItemId, BigDecimal> differences = new LinkedHashMap<>();
    for (var entry : counted.entrySet()) {
      var line =
          new StockCount.Line(
              entry.getKey(),
              balances.getOrDefault(entry.getKey(), BigDecimal.ZERO),
              entry.getValue());
      lines.add(line);
      if (!line.matches()) {
        differences.put(line.itemId(), line.difference());
      }
    }
    var now = clock.instant();
    Movement adjustment = null;
    if (!differences.isEmpty()) {
      String text =
          note == null || note.isBlank() ? ADJUSTMENT_NOTE : ADJUSTMENT_NOTE + ": " + note.strip();
      adjustment =
          stock.record(
              Movement.adjustment(
                  AdjustmentReason.PHYSICAL_COUNT,
                  differences.entrySet().stream()
                      .map(d -> Movement.Line.of(d.getKey(), d.getValue()))
                      .toList(),
                  now,
                  now,
                  text.length() > Movement.NOTE_MAX_LENGTH
                      ? text.substring(0, Movement.NOTE_MAX_LENGTH)
                      : text));
    }
    var count =
        new StockCount(
            UUID.randomUUID(), now, user, note, adjustment == null ? null : adjustment.id(), lines);
    counts.insert(count);
    return count;
  }
}
