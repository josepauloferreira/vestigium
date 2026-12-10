package io.github.josepauloferreira.vestigium.domain.movement;

public enum MovementType {
  /** Known stock when tracking of an item begins. At most one active per item. */
  INITIAL_STOCK,
  /** Material received. */
  ENTRY,
  /** Material withdrawn by a foreman. */
  EXIT,
  /** Previously withdrawn material returned by a foreman. */
  RETURN,
  /** A discovered difference between recorded and physical stock, per line up or down. */
  ADJUSTMENT,
  /** Cancels a whole earlier movement by recording its opposite. */
  REVERSAL;

  public boolean requiresForeman() {
    return this == EXIT || this == RETURN;
  }

  public boolean acceptsUnitPrice() {
    return this == ENTRY || this == INITIAL_STOCK;
  }
}
