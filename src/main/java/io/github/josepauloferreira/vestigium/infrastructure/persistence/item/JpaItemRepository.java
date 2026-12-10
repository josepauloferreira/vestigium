package io.github.josepauloferreira.vestigium.infrastructure.persistence.item;

import io.github.josepauloferreira.vestigium.application.item.DuplicateItemNameException;
import io.github.josepauloferreira.vestigium.application.item.ItemRepository;
import io.github.josepauloferreira.vestigium.domain.item.Item;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.infrastructure.persistence.shared.SqlValues;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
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
  @Transactional(readOnly = true)
  public boolean existsByName(String name) {
    return !entityManager
        .createNativeQuery("SELECT 1 FROM items WHERE lower(name) = lower(:name)")
        .setParameter("name", name)
        .getResultList()
        .isEmpty();
  }
}
