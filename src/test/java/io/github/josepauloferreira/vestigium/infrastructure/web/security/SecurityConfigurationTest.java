package io.github.josepauloferreira.vestigium.infrastructure.web.security;

import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;

class SecurityConfigurationTest {
  private final SecurityConfiguration configuration = new SecurityConfiguration();

  @Test
  void refusesToStartWithoutAProperPassword() {
    var weak =
        new UsersProperties(
            List.of(new UsersProperties.User("operador", "short", UsersProperties.Role.OPERATOR)));

    assertThatIllegalStateException()
        .isThrownBy(() -> configuration.userDetailsService(weak, encoder()))
        .withMessageContaining("at least 8 characters");
    assertThatIllegalStateException()
        .isThrownBy(
            () -> configuration.userDetailsService(new UsersProperties(List.of()), encoder()));
  }

  private static org.springframework.security.crypto.password.PasswordEncoder encoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }
}
