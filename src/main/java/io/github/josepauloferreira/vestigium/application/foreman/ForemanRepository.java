package io.github.josepauloferreira.vestigium.application.foreman;

import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import java.util.List;
import java.util.Optional;

public interface ForemanRepository {

  void insert(Foreman foreman);

  Optional<Foreman> findById(ForemanId id);

  /** All foremen ordered by name. */
  List<Foreman> findAll();
}
