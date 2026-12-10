package io.github.josepauloferreira.vestigium.application.report;

import java.time.Instant;

/** Loads the raw data reports are computed from. */
public interface ReportQueries {

  /** The catalog, the foremen and every line that occurred before {@code until}, oldest first. */
  ReportData load(Instant until);
}
