package io.github.josepauloferreira.vestigium.application.item;

import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ItemService {
  private final ItemRepository items;

  @Transactional
  public Item create(String name, PhysicalUnit unit) {
    var item = Item.create(name, unit);
    if (items.existsByName(item.name())) {
      throw new DuplicateItemNameException(item.name());
    }
    items.insert(item);
    return item;
  }
}
