package io.github.josepauloferreira.vestigium.application.movement;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface MovementRepository {

  void insert(Movement movement);

  Optional<Movement> findById(MovementId id);

  boolean isReversed(MovementId id);

  /**
   * Locks the given item rows until the current transaction ends, so balance checks and writes for
   * the same item run one at a time. Returns the IDs that exist.
   */
  Set<ItemId> lockItems(Collection<ItemId> ids);

  /** Current balance per item; items without movements are absent. */
  Map<ItemId, BigDecimal> balances(Collection<ItemId> ids);

  /** Occurrence of the item's initial stock that has not been reversed, if any. */
  Optional<Instant> activeInitialStockAt(ItemId id);

  /** Earliest occurrence among the item's other movements that still count (not reversed). */
  Optional<Instant> earliestOtherMovementAt(ItemId id);
}
