package io.github.josepauloferreira.vestigium.infrastructure.persistence.foreman;

import io.github.josepauloferreira.vestigium.application.foreman.DuplicateForemanIdException;
import io.github.josepauloferreira.vestigium.application.foreman.ForemanRepository;
import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import jakarta.persistence.EntityExistsException;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.hibernate.NonUniqueObjectException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class JpaForemanRepository implements ForemanRepository {

  private final SpringDataForemanRepository repository;

  private static boolean isDuplicateIdentity(Throwable exception) {
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof EntityExistsException) {
        return true;
      }

      if (cause instanceof NonUniqueObjectException duplicate
          && ForemanEntity.class.getName().equals(duplicate.getEntityName())) {
        return true;
      }

      if (cause instanceof ConstraintViolationException violation
          && "23505".equals(violation.getSQLState())
          && "foremen_pkey".equals(violation.getConstraintName())) {
        return true;
      }
    }
    return false;
  }

  @Override
  public void insert(Foreman foreman) {
    Objects.requireNonNull(foreman, "Foreman is required");

    try {
      repository.saveAndFlush(new ForemanEntity(foreman));
    } catch (DataIntegrityViolationException exception) {
      if (isDuplicateIdentity(exception)) {
        throw new DuplicateForemanIdException(foreman.id(), exception);
      }

      throw exception;
    }
  }

  @Override
  public Optional<Foreman> findById(ForemanId id) {
    Objects.requireNonNull(id, "Foreman ID is required");
    return repository.findById(id.value()).map(ForemanEntity::toDomain);
  }
}
