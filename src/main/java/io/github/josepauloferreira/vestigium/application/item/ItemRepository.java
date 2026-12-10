package io.github.josepauloferreira.vestigium.application.item;

import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemChange;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import java.util.List;
import java.util.Optional;

public interface ItemRepository {

  /** Stores a new item; a name already used (ignoring case) is rejected. */
  void insert(Item item);

  Optional<Item> findById(ItemId id);

  /** Locks the item row until the transaction ends, so concurrent edits run one at a time. */
  Optional<Item> findByIdForUpdate(ItemId id);

  /** Saves the item's editable fields (today: the minimum stock). */
  void update(Item item);

  void recordChange(ItemChange change);

  /** Catalog changes of the item, newest first. */
  List<ItemChange> changes(ItemId id);

  boolean existsByName(String name);
}
