package io.github.josepauloferreira.vestigium.infrastructure.persistence.shared;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.UUID;

/** Converts raw native-query values, whose Java types depend on the JDBC driver and Hibernate. */
public final class SqlValues {
  private SqlValues() {}

  public static Instant instant(Object value) {
    return switch (value) {
      case null -> null;
      case Instant instant -> instant;
      case OffsetDateTime offset -> offset.toInstant();
      case ZonedDateTime zoned -> zoned.toInstant();
      case Timestamp timestamp -> timestamp.toInstant();
      default -> throw new IllegalStateException("Unexpected time value: " + value.getClass());
    };
  }

  public static UUID uuid(Object value) {
    return switch (value) {
      case null -> null;
      case UUID uuid -> uuid;
      case String text -> UUID.fromString(text);
      default -> throw new IllegalStateException("Unexpected UUID value: " + value.getClass());
    };
  }

  /** True when {@code exception} or a cause reports a violation of the named constraint. */
  public static boolean violates(Throwable exception, String constraint) {
    for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
      if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
          && constraint.equals(violation.getConstraintName())) {
        return true;
      }
    }
    return false;
  }
}
