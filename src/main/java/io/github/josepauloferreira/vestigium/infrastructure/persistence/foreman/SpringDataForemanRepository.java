package io.github.josepauloferreira.vestigium.infrastructure.persistence.foreman;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

interface SpringDataForemanRepository extends Repository<ForemanEntity, UUID> {

  <S extends ForemanEntity> S saveAndFlush(S entity);

  Optional<ForemanEntity> findById(UUID id);
}
