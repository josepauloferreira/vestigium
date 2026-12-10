package io.github.josepauloferreira.vestigium.application.movement;

import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import java.math.BigDecimal;
import java.util.List;

/** The movement would leave at least one item below zero. Record an adjustment first. */
public class InsufficientStockException extends BusinessRuleException {
  private final transient List<Shortage> shortages;

  public InsufficientStockException(List<Shortage> shortages) {
    super("Saldo insuficiente. Se a quantidade física é maior, registre um ajuste antes.");
    this.shortages = List.copyOf(shortages);
  }

  public List<Shortage> shortages() {
    return shortages;
  }

  public record Shortage(ItemId itemId, BigDecimal balance, BigDecimal balanceAfter) {}
}
