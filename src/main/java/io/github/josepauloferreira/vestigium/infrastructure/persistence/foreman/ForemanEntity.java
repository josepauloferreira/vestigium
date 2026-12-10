package io.github.josepauloferreira.vestigium.infrastructure.persistence.foreman;

import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "foremen")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class ForemanEntity {

  @Id private UUID id;

  private String name;

  ForemanEntity(Foreman foreman) {
    id = foreman.id().value();
    name = foreman.name();
  }

  Foreman toDomain() {
    return new Foreman(new ForemanId(id), name);
  }
}
