package io.github.josepauloferreira.vestigium.domain.foreman;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ForemanIdTest {
  private static final UUID VALUE = UUID.fromString("00000000-0000-0000-0000-000000000001");

  @Test
  void preservesTheSuppliedIdentifier() {
    ForemanId id = new ForemanId(VALUE);

    assertThat(id.value()).isEqualTo(VALUE);
    assertThat(new ForemanId(id.value())).isEqualTo(id);
  }

  @Test
  void rejectsMissingIdentifiers() {
    assertThatNullPointerException()
        .isThrownBy(() -> new ForemanId(null))
        .withMessage("Foreman ID is required");
  }

  @Test
  void treatsMatchingIdentifiersAsTheSameValue() {
    ForemanId first = new ForemanId(VALUE);
    ForemanId second = new ForemanId(UUID.fromString(VALUE.toString()));

    assertThat(first).isEqualTo(second);
    assertThat(second).isEqualTo(first);
    assertThat(first.hashCode()).isEqualTo(second.hashCode());
    assertThat(Set.of(first).contains(second)).isTrue();
  }

  @Test
  void distinguishesDifferentIdentifiers() {
    ForemanId first = new ForemanId(VALUE);
    ForemanId second = new ForemanId(UUID.fromString("00000000-0000-0000-0000-000000000002"));

    assertThat(first).isNotEqualTo(second);
  }
}
