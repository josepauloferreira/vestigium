package io.github.josepauloferreira.vestigium.application.item;

import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import lombok.Getter;
import lombok.experimental.Accessors;

/** A minimum stock that cannot be saved, with the item it belongs to so a form can mark it. */
@Getter
@Accessors(fluent = true)
public class InvalidMinimumException extends IllegalArgumentException {
  private final ItemId itemId;

  public InvalidMinimumException(ItemId itemId, String message, Throwable cause) {
    super(message, cause);
    this.itemId = itemId;
  }
}
