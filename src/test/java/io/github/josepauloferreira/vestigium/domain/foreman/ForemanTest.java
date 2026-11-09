package io.github.josepauloferreira.vestigium.domain.foreman;

import static org.assertj.core.api.Assertions.*;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ForemanTest {
  private static final ForemanId ID = new ForemanId(new UUID(0, 401));

  @ParameterizedTest
  @ValueSource(
      strings = {"Alex Example", "  Alex EXAMPLE  ", "José Example 🛠", "\tAlex\nExample\t"})
  void preservesTheSuppliedIdentityAndName(String name) {
    var foreman = new Foreman(ID, name);
    assertThat(foreman.id()).isEqualTo(ID);
    assertThat(foreman.name()).isEqualTo(name);
  }

  @Test
  void rejectsMissingIdentity() {
    assertThatNullPointerException()
        .isThrownBy(() -> new Foreman(null, "Alex Example"))
        .withMessage("Foreman ID is required");
  }

  @Test
  void rejectsMissingName() {
    assertThatNullPointerException()
        .isThrownBy(() -> new Foreman(ID, null))
        .withMessage("Foreman name is required");
  }

  @ParameterizedTest
  @ValueSource(strings = {"", " ", "\t\n", "\u2003"})
  void rejectsBlankNames(String name) {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new Foreman(ID, name))
        .withMessage("Foreman name must not be blank");
  }

  @Test
  void identifiesTheSamePersonByIdRatherThanName() {
    var first = new Foreman(ID, "Alex Example");
    var sameIdentity = new Foreman(new ForemanId(new UUID(0, 401)), "Another name");
    assertThat(first).isEqualTo(sameIdentity).hasSameHashCodeAs(sameIdentity);
    assertThat(sameIdentity).isEqualTo(first);
    assertThat(Set.of(first)).contains(sameIdentity);
  }

  @Test
  void distinguishesPeopleWithTheSameNameAndDifferentIds() {
    var first = new Foreman(ID, "Alex Example");
    var second = new Foreman(new ForemanId(new UUID(0, 402)), "Alex Example");
    assertThat(first).isNotEqualTo(second).isNotEqualTo(null).isNotEqualTo(ID);
    assertThat(Set.of(first, second)).hasSize(2);
  }
}
