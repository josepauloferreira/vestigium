package io.github.josepauloferreira.vestigium.application.shared;

/** A request that breaks a stock rule. The message is shown to the operator as is. */
public class BusinessRuleException extends RuntimeException {
  public BusinessRuleException(String message) {
    super(message);
  }
}
