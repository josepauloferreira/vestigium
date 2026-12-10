package io.github.josepauloferreira.vestigium.infrastructure.persistence.movement;

import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "movements")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
class MovementEntity {

  @Id private UUID id;

  @Enumerated(EnumType.STRING)
  private MovementType type;

  @Column(name = "occurred_at")
  private Instant occurredAt;

  @Column(name = "recorded_at")
  private Instant recordedAt;

  @Column(name = "foreman_id")
  private UUID foremanId;

  @Enumerated(EnumType.STRING)
  @Column(name = "adjustment_reason")
  private AdjustmentReason adjustmentReason;

  private String note;

  @Column(name = "reverses_id")
  private UUID reversesId;

  @ElementCollection(fetch = FetchType.EAGER)
  @CollectionTable(name = "movement_lines", joinColumns = @JoinColumn(name = "movement_id"))
  @OrderColumn(name = "line_number")
  private List<MovementLineValue> lines = new ArrayList<>();

  MovementEntity(Movement movement) {
    id = movement.id().value();
    type = movement.type();
    occurredAt = movement.occurredAt();
    recordedAt = movement.recordedAt();
    foremanId = movement.foremanId() == null ? null : movement.foremanId().value();
    adjustmentReason = movement.adjustmentReason();
    note = movement.note();
    reversesId = movement.reverses() == null ? null : movement.reverses().value();
    movement.lines().forEach(line -> lines.add(new MovementLineValue(line)));
  }

  Movement toDomain() {
    return new Movement(
        new MovementId(id),
        type,
        occurredAt,
        recordedAt,
        foremanId == null ? null : new ForemanId(foremanId),
        adjustmentReason,
        note,
        reversesId == null ? null : new MovementId(reversesId),
        lines.stream().map(MovementLineValue::toDomain).toList());
  }
}
