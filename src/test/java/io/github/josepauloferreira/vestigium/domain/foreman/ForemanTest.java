package io.github.josepauloferreira.vestigium.domain.foreman;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

class ForemanTest {

  @Test
  void createsAForemanWithAFreshIdAndStrippedName() {
    Foreman foreman = Foreman.create(" João Silva ");

    assertThat(foreman.name()).isEqualTo("João Silva");
    assertThat(foreman.id()).isNotNull();
  }

  @Test
  void peopleMayShareANameButNotAnId() {
    ForemanId id = ForemanId.newId();

    assertThat(Foreman.create("João")).isNotEqualTo(Foreman.create("João"));
    assertThat(new Foreman(id, "João")).isEqualTo(new Foreman(id, "João S."));
  }

  @Test
  void rejectsMissingOrBlankValues() {
    assertThatNullPointerException().isThrownBy(() -> new Foreman(null, "João"));
    assertThatNullPointerException().isThrownBy(() -> Foreman.create(null));
    assertThatIllegalArgumentException()
        .isThrownBy(() -> Foreman.create("  "))
        .withMessage("Nome do encarregado não pode ficar em branco");
  }
}
