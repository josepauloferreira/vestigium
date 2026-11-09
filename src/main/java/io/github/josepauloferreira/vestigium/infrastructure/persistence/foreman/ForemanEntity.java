package io.github.josepauloferreira.vestigium.infrastructure.persistence.foreman;

import io.github.josepauloferreira.vestigium.domain.foreman.Foreman;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "foremen")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ForemanEntity implements Persistable<UUID> {

  @Id @Getter private UUID id;

  private String name;

  @Transient private boolean newEntity = true;

  ForemanEntity(Foreman foreman) {
    id = foreman.id().value();
    name = foreman.name();
  }

  @Override
  public boolean isNew() {
    return newEntity;
  }

  @PostLoad
  @PostPersist
  void markPersisted() {
    newEntity = false;
  }

  Foreman toDomain() {
    return new Foreman(new ForemanId(id), name);
  }
}
