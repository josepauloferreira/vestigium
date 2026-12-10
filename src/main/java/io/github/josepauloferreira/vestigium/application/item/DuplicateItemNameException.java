package io.github.josepauloferreira.vestigium.application.item;

import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;

public class DuplicateItemNameException extends BusinessRuleException {
  public DuplicateItemNameException(String name) {
    super("Já existe um item chamado \"" + name + "\"");
  }
}
