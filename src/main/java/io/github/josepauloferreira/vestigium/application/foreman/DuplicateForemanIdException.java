package io.github.josepauloferreira.vestigium.application.foreman;

import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;

public class DuplicateForemanIdException extends RuntimeException {

  public DuplicateForemanIdException(ForemanId id, Throwable cause) {
    super("A foreman with ID " + id.value() + " already exists", cause);
  }
}
