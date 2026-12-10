package io.github.josepauloferreira.vestigium.infrastructure.persistence.foreman;

import io.github.josepauloferreira.vestigium.application.foreman.ForemanRepository;
import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
@RequiredArgsConstructor
public class JpaForemanRepository implements ForemanRepository {
  private final EntityManager entityManager;

  @Override
  public void insert(Foreman foreman) {
    entityManager.persist(new ForemanEntity(foreman));
    entityManager.flush();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Foreman> findById(ForemanId id) {
    return Optional.ofNullable(entityManager.find(ForemanEntity.class, id.value()))
        .map(ForemanEntity::toDomain);
  }

  @Override
  @Transactional(readOnly = true)
  public List<Foreman> findAll() {
    return entityManager
        .createQuery("from ForemanEntity f order by lower(f.name), f.id", ForemanEntity.class)
        .getResultStream()
        .map(ForemanEntity::toDomain)
        .toList();
  }
}
