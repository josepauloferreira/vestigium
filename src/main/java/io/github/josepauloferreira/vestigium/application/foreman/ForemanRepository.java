package io.github.josepauloferreira.vestigium.application.foreman;

import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import java.util.Optional;

public interface ForemanRepository {

  /** Creates a foreman; an existing identity is rejected without changing the stored foreman. */
  void insert(Foreman foreman);

  Optional<Foreman> findById(ForemanId id);
}
