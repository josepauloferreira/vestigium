package io.github.josepauloferreira.vestigium.application.item;

import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import java.util.Optional;

public interface ItemRepository {

  /** Stores a new item; a name already used (ignoring case) is rejected. */
  void insert(Item item);

  Optional<Item> findById(ItemId id);

  boolean existsByName(String name);
}
