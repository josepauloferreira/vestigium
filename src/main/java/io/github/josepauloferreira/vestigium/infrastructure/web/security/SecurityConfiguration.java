package io.github.josepauloferreira.vestigium.infrastructure.web.security;

import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(UsersProperties.class)
class SecurityConfiguration {
  static final int MIN_PASSWORD_LENGTH = 8;

  /** Pages that change data; viewers may not even open them. */
  private static final String[] OPERATOR_PAGES = {
    "/movimentos/novo", "/itens/novo", "/itens/minimos", "/importar"
  };

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.authorizeHttpRequests(
            requests ->
                requests
                    .requestMatchers(
                        "/login", "/css/**", "/js/**", "/favicon.svg", "/actuator/health")
                    .permitAll()
                    .requestMatchers(OPERATOR_PAGES)
                    .hasRole("OPERATOR")
                    .requestMatchers(HttpMethod.GET, "/**")
                    .hasAnyRole("OPERATOR", "VIEWER")
                    .anyRequest()
                    .hasRole("OPERATOR"))
        .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/", true))
        .logout(logout -> logout.logoutSuccessUrl("/login?saiu"));
    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  UserDetailsService userDetailsService(UsersProperties properties, PasswordEncoder encoder) {
    List<UsersProperties.User> users = properties.users() == null ? List.of() : properties.users();
    if (users.isEmpty()) {
      throw new IllegalStateException("Configure at least one user under vestigium.users");
    }
    List<UserDetails> details =
        users.stream()
            .map(
                user -> {
                  if (user.username() == null || user.username().isBlank()) {
                    throw new IllegalStateException("Every user needs a username");
                  }
                  if (user.password() == null || user.password().length() < MIN_PASSWORD_LENGTH) {
                    throw new IllegalStateException(
                        "Password for "
                            + user.username()
                            + " must have at least "
                            + MIN_PASSWORD_LENGTH
                            + " characters (set it in .env)");
                  }
                  return User.withUsername(user.username())
                      .password(encoder.encode(user.password()))
                      .roles(user.role().name())
                      .build();
                })
            .toList();
    return new InMemoryUserDetailsManager(details);
  }
}
