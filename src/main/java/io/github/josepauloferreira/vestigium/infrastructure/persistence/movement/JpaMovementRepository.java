package io.github.josepauloferreira.vestigium.infrastructure.persistence.movement;

import io.github.josepauloferreira.vestigium.application.movement.MovementRepository;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.infrastructure.persistence.shared.SqlValues;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional(propagation = Propagation.MANDATORY)
@RequiredArgsConstructor
public class JpaMovementRepository implements MovementRepository {
  /** Movements that still count: not a reversal and not reversed. */
  private static final String EFFECTIVE =
      " m.type <> 'REVERSAL' AND NOT EXISTS (SELECT 1 FROM movements r WHERE r.reverses_id = m.id) ";

  private final EntityManager entityManager;

  @Override
  public void insert(Movement movement) {
    entityManager.persist(new MovementEntity(movement));
    entityManager.flush();
  }

  @Override
  public Optional<Movement> findById(MovementId id) {
    return Optional.ofNullable(entityManager.find(MovementEntity.class, id.value()))
        .map(MovementEntity::toDomain);
  }

  @Override
  public boolean isReversed(MovementId id) {
    return !entityManager
        .createNativeQuery("SELECT 1 FROM movements WHERE reverses_id = :id")
        .setParameter("id", id.value())
        .getResultList()
        .isEmpty();
  }

  @Override
  public Set<ItemId> lockItems(Collection<ItemId> ids) {
    // A stable lock order (by ID) on every write path avoids deadlocks between movements.
    List<?> locked =
        entityManager
            .createNativeQuery("SELECT id FROM items WHERE id IN (:ids) ORDER BY id FOR UPDATE")
            .setParameter("ids", uuids(ids))
            .getResultList();
    return locked.stream().map(id -> new ItemId(SqlValues.uuid(id))).collect(Collectors.toSet());
  }

  @Override
  public Map<ItemId, BigDecimal> balances(Collection<ItemId> ids) {
    List<?> rows =
        entityManager
            .createNativeQuery(
                "SELECT item_id, SUM(delta) FROM movement_lines WHERE item_id IN (:ids)"
                    + " GROUP BY item_id")
            .setParameter("ids", uuids(ids))
            .getResultList();
    var balances = new HashMap<ItemId, BigDecimal>();
    for (Object row : rows) {
      Object[] columns = (Object[]) row;
      balances.put(new ItemId(SqlValues.uuid(columns[0])), (BigDecimal) columns[1]);
    }
    return balances;
  }

  @Override
  public Optional<Instant> activeInitialStockAt(ItemId id) {
    return earliest(id, "m.type = 'INITIAL_STOCK' AND" + EFFECTIVE);
  }

  @Override
  public Optional<Instant> earliestOtherMovementAt(ItemId id) {
    return earliest(id, "m.type <> 'INITIAL_STOCK' AND" + EFFECTIVE);
  }

  private Optional<Instant> earliest(ItemId id, String condition) {
    Object value =
        entityManager
            .createNativeQuery(
                "SELECT min(m.occurred_at) FROM movements m"
                    + " JOIN movement_lines l ON l.movement_id = m.id"
                    + " WHERE l.item_id = :item AND "
                    + condition)
            .setParameter("item", id.value())
            .getSingleResult();
    return Optional.ofNullable(SqlValues.instant(value));
  }

  private static List<UUID> uuids(Collection<ItemId> ids) {
    return ids.stream().map(ItemId::value).toList();
  }
}
