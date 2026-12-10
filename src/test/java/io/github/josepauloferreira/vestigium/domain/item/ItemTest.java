package io.github.josepauloferreira.vestigium.domain.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ItemTest {

  @Test
  void createsAnItemWithAFreshIdAndStrippedName() {
    Item item = Item.create("  Luva nitrílica G  ", PhysicalUnit.PAIR);

    assertThat(item.id()).isNotNull();
    assertThat(item.name()).isEqualTo("Luva nitrílica G");
    assertThat(item.unit()).isEqualTo(PhysicalUnit.PAIR);
    assertThat(Item.create("Luva nitrílica G", PhysicalUnit.PAIR).id()).isNotEqualTo(item.id());
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "   ", "\t\n"})
  void rejectsBlankNames(String name) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Item.create(name, PhysicalUnit.UNIT))
        .withMessage("Nome do item não pode ficar em branco");
  }

  @Test
  void rejectsOverlongNamesAndNulCharacters() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Item.create("x".repeat(201), PhysicalUnit.UNIT))
        .withMessageContaining("no máximo 200");
    assertThat(Item.create("x".repeat(200), PhysicalUnit.UNIT).name()).hasSize(200);
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Item.create("a\0b", PhysicalUnit.UNIT))
        .withMessageContaining("inválidos");
  }

  @Test
  void requiresIdNameAndUnit() {
    assertThatNullPointerException().isThrownBy(() -> new Item(null, "x", PhysicalUnit.KG));
    assertThatNullPointerException().isThrownBy(() -> Item.create(null, PhysicalUnit.KG));
    assertThatNullPointerException().isThrownBy(() -> Item.create("x", null));
  }

  @Test
  void identityIsTheIdNotTheAttributes() {
    ItemId id = ItemId.newId();

    assertThat(new Item(id, "A", PhysicalUnit.KG)).isEqualTo(new Item(id, "B", PhysicalUnit.ROLL));
    assertThat(new Item(id, "A", PhysicalUnit.KG).hashCode()).isEqualTo(id.hashCode());
    assertThat(Item.create("A", PhysicalUnit.KG)).isNotEqualTo(Item.create("A", PhysicalUnit.KG));
  }
}
