package io.github.josepauloferreira.vestigium.infrastructure.web.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** The two people who use the app, configured in {@code .env}. */
@ConfigurationProperties("vestigium")
public record UsersProperties(List<User> users) {
  public enum Role {
    /** Records movements and manages the catalog. */
    OPERATOR,
    /** Only reads stock, history and reports. */
    VIEWER
  }

  public record User(String username, String password, Role role) {}
}
