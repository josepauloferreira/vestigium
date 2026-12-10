package io.github.josepauloferreira.vestigium.infrastructure.web.overview;

import io.github.josepauloferreira.vestigium.application.movement.JournalQueries;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.Formats;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** "Início": today's activity, what is out of stock and what is consumed most. */
@Controller
@RequiredArgsConstructor
class OverviewController {
  static final int CONSUMPTION_DAYS = 30;

  private final JournalQueries journal;
  private final Formats fmt;
  private final Clock clock;

  @GetMapping("/inicio")
  String overview(Model model) {
    var today = clock.instant().atZone(fmt.zone()).toLocalDate();
    var startOfToday = today.atStartOfDay(fmt.zone()).toInstant();
    var startOfWeek =
        today
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            .atStartOfDay(fmt.zone())
            .toInstant();
    var since = startOfToday.minus(CONSUMPTION_DAYS, ChronoUnit.DAYS);
    model.addAttribute("today", today);
    model.addAttribute("overview", journal.overview(startOfToday, startOfWeek, since));
    model.addAttribute("days", CONSUMPTION_DAYS);
    return "overview";
  }
}
