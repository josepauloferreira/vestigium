package io.github.josepauloferreira.vestigium.application.movement;

import io.github.josepauloferreira.vestigium.application.foreman.ForemanRepository;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.application.shared.NotFoundException;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementLine;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records movements while enforcing the stock rules: referenced items and foremen exist, an item's
 * initial stock comes before its other movements, and no balance ever goes below zero.
 */
@Service
@RequiredArgsConstructor
public class StockService {
  private static final DateTimeFormatter DISPLAY =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm").withZone(ZoneId.of("America/Sao_Paulo"));

  private final MovementRepository movements;
  private final ForemanRepository foremen;
  private final Clock clock;

  @Transactional
  public Movement record(Movement movement) {
    if (movement.type() == MovementType.REVERSAL) {
      throw new IllegalArgumentException("Use reverse() to record a reversal");
    }
    if (movement.foremanId() != null && foremen.findById(movement.foremanId()).isEmpty()) {
      throw new NotFoundException("Encarregado não encontrado");
    }
    lockItems(movement);
    if (movement.type() == MovementType.INITIAL_STOCK) {
      checkOpening(movement);
    } else {
      checkAfterOpenings(movement);
    }
    checkBalances(movement);
    movements.insert(movement);
    return movement;
  }

  @Transactional
  public Movement reverse(MovementId id, String note) {
    var original =
        movements.findById(id).orElseThrow(() -> new NotFoundException("Movimento não encontrado"));
    if (original.type() == MovementType.REVERSAL) {
      throw new BusinessRuleException("Um estorno não pode ser estornado");
    }
    var reversal = Movement.reversalOf(original, clock.instant(), note);
    lockItems(reversal);
    if (movements.isReversed(id)) {
      throw new BusinessRuleException("Este movimento já foi estornado");
    }
    checkBalances(reversal);
    movements.insert(reversal);
    return reversal;
  }

  private void lockItems(Movement movement) {
    var ids = movement.lines().stream().map(MovementLine::itemId).toList();
    if (movements.lockItems(ids).size() != ids.size()) {
      throw new NotFoundException("Item não encontrado");
    }
  }

  private void checkOpening(Movement opening) {
    ItemId itemId = opening.lines().getFirst().itemId();
    if (movements.activeInitialStockAt(itemId).isPresent()) {
      throw new BusinessRuleException(
          "Este item já tem estoque inicial. Estorne o atual para registrar outro.");
    }
    movements
        .earliestOtherMovementAt(itemId)
        .filter(earliest -> earliest.isBefore(opening.occurredAt()))
        .ifPresent(
            earliest -> {
              throw new BusinessRuleException(
                  "O estoque inicial precisa ser anterior ao primeiro movimento do item ("
                      + DISPLAY.format(earliest)
                      + ")");
            });
  }

  private void checkAfterOpenings(Movement movement) {
    for (MovementLine line : movement.lines()) {
      movements
          .activeInitialStockAt(line.itemId())
          .filter(opening -> opening.isAfter(movement.occurredAt()))
          .ifPresent(
              opening -> {
                throw new BusinessRuleException(
                    "Data anterior ao estoque inicial do item (" + DISPLAY.format(opening) + ")");
              });
    }
  }

  private void checkBalances(Movement movement) {
    var ids = movement.lines().stream().map(MovementLine::itemId).toList();
    var balances = movements.balances(ids);
    var shortages = new ArrayList<InsufficientStockException.Shortage>();
    for (MovementLine line : movement.lines()) {
      BigDecimal balance = balances.getOrDefault(line.itemId(), BigDecimal.ZERO);
      BigDecimal after = balance.add(line.delta());
      if (after.signum() < 0) {
        shortages.add(new InsufficientStockException.Shortage(line.itemId(), balance, after));
      }
    }
    if (!shortages.isEmpty()) {
      throw new InsufficientStockException(shortages);
    }
  }
}
