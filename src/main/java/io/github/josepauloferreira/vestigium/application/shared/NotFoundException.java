package io.github.josepauloferreira.vestigium.application.shared;

public class NotFoundException extends BusinessRuleException {
  public NotFoundException(String message) {
    super(message);
  }
}
