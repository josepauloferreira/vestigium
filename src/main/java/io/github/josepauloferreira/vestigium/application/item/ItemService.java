package io.github.josepauloferreira.vestigium.application.item;

import io.github.josepauloferreira.vestigium.application.shared.NotFoundException;
import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemChange;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ItemService {
  private final ItemRepository items;
  private final Clock clock;

  @Transactional
  public Item create(String name, PhysicalUnit unit, String category) {
    var item = Item.create(name, unit, category);
    if (items.existsByName(item.name())) {
      throw new DuplicateItemNameException(item.name());
    }
    items.insert(item);
    return item;
  }

  @Transactional
  public Item create(String name, PhysicalUnit unit) {
    return create(name, unit, null);
  }

  /**
   * Sets ({@code null}: removes) the item's minimum stock and records who changed it. Setting the
   * value it already has changes and records nothing.
   */
  @Transactional
  public Item setMinimumStock(ItemId id, BigDecimal minimum, String user) {
    var item =
        items.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Item não encontrado"));
    return change(item, minimum, user, clock.instant());
  }

  /**
   * Sets several minimums at once, all or nothing ({@code Optional.empty()} removes one). An
   * invalid value fails the whole call with the item's name in the message. Returns how many
   * changed.
   */
  @Transactional
  public int setMinimumStocks(Map<ItemId, Optional<BigDecimal>> minimums, String user) {
    var now = clock.instant();
    int changed = 0;
    // Lock rows in a fixed order so two bulk saves cannot deadlock each other.
    for (var id : minimums.keySet().stream().sorted(Comparator.comparing(ItemId::value)).toList()) {
      var item =
          items
              .findByIdForUpdate(id)
              .orElseThrow(() -> new NotFoundException("Item não encontrado"));
      try {
        if (change(item, minimums.get(id).orElse(null), user, now) != item) {
          changed++;
        }
      } catch (IllegalArgumentException e) {
        throw new InvalidMinimumException(id, item.name() + ": " + e.getMessage(), e);
      }
    }
    return changed;
  }

  /** Returns {@code item} itself when nothing changed. */
  private Item change(Item item, BigDecimal minimum, String user, Instant now) {
    var updated = item.withMinimumStock(minimum);
    if (Objects.equals(item.minimumStock(), updated.minimumStock())) {
      return item;
    }
    items.update(updated);
    items.recordChange(
        new ItemChange(
            item.id(),
            ItemChange.Field.MINIMUM_STOCK,
            text(item.minimumStock()),
            text(updated.minimumStock()),
            now,
            user));
    return updated;
  }

  private static String text(BigDecimal value) {
    return value == null ? null : value.stripTrailingZeros().toPlainString();
  }
}
