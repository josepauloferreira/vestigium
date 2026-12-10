package io.github.josepauloferreira.vestigium.infrastructure.persistence.item;

import io.github.josepauloferreira.vestigium.application.item.DuplicateItemNameException;
import io.github.josepauloferreira.vestigium.application.item.ItemRepository;
import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemChange;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.infrastructure.persistence.shared.SqlValues;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceException;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
@RequiredArgsConstructor
public class JpaItemRepository implements ItemRepository {
  private final EntityManager entityManager;

  @Override
  public void insert(Item item) {
    try {
      entityManager.persist(new ItemEntity(item));
      entityManager.flush();
    } catch (PersistenceException exception) {
      if (SqlValues.violates(exception, "items_name_unique_idx")) {
        throw new DuplicateItemNameException(item.name());
      }
      throw exception;
    }
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<Item> findById(ItemId id) {
    return Optional.ofNullable(entityManager.find(ItemEntity.class, id.value()))
        .map(ItemEntity::toDomain);
  }

  @Override
  public Optional<Item> findByIdForUpdate(ItemId id) {
    return Optional.ofNullable(
            entityManager.find(ItemEntity.class, id.value(), LockModeType.PESSIMISTIC_WRITE))
        .map(ItemEntity::toDomain);
  }

  @Override
  public void update(Item item) {
    var entity = entityManager.find(ItemEntity.class, item.id().value());
    if (entity == null) {
      throw new IllegalStateException("Item not found: " + item.id().value());
    }
    entity.update(item);
    entityManager.flush();
  }

  @Override
  public void recordChange(ItemChange change) {
    entityManager.persist(new ItemChangeEntity(change));
  }

  @Override
  @Transactional(readOnly = true)
  public List<ItemChange> changes(ItemId id) {
    return entityManager
        .createQuery(
            "SELECT c FROM ItemChangeEntity c WHERE c.itemId = :item"
                + " ORDER BY c.changedAt DESC, c.id DESC",
            ItemChangeEntity.class)
        .setParameter("item", id.value())
        .getResultStream()
        .map(ItemChangeEntity::toDomain)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public boolean existsByName(String name) {
    return !entityManager
        .createNativeQuery("SELECT 1 FROM items WHERE lower(name) = lower(:name)")
        .setParameter("name", name)
        .getResultList()
        .isEmpty();
  }
}
