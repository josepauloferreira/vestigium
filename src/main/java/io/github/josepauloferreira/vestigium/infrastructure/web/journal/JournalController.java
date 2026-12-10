package io.github.josepauloferreira.vestigium.infrastructure.web.journal;

import io.github.josepauloferreira.vestigium.application.foreman.ForemanService;
import io.github.josepauloferreira.vestigium.application.movement.JournalQueries;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.Formats;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/** The journal of every movement, and one movement in detail. */
@Controller
@RequiredArgsConstructor
class JournalController {
  static final int PAGE_SIZE = 50;

  private final JournalQueries journal;
  private final ForemanService foremen;
  private final Formats fmt;

  @GetMapping("/movimentos")
  String list(
      @RequestParam(required = false) MovementType tipo,
      @RequestParam(required = false) UUID encarregado,
      @RequestParam(required = false) String de,
      @RequestParam(required = false) String ate,
      @RequestParam(defaultValue = "0") int pagina,
      Model model) {
    var filter =
        new JournalQueries.Filter(
            tipo,
            encarregado == null ? null : new ForemanId(encarregado),
            null,
            start(de),
            end(ate));
    var page = journal.movements(filter, Math.max(pagina, 0), PAGE_SIZE);
    model.addAttribute("page", page);
    model.addAttribute("isFirst", page.page() == 0);
    model.addAttribute("isLast", !page.hasNext());
    model.addAttribute("tipo", tipo);
    model.addAttribute("encarregado", encarregado);
    model.addAttribute("de", de);
    model.addAttribute("ate", ate);
    model.addAttribute("types", MovementType.values());
    model.addAttribute("foremen", foremen.all());
    return "journal";
  }

  @GetMapping("/movimentos/{id}")
  String detail(@PathVariable String id, Model model) {
    MovementId movementId;
    try {
      movementId = new MovementId(UUID.fromString(id));
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    var detail =
        journal
            .movement(movementId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    model.addAttribute("detail", detail);
    // Thymeleaf forbids bean calls in fragment parameters, so the page title is prepared here.
    model.addAttribute("title", fmt.type(detail.summary().type()));
    model.addAttribute("reversal", MovementType.REVERSAL);
    return "movement";
  }

  private Instant start(String date) {
    LocalDate day = date(date);
    return day == null ? null : day.atStartOfDay(fmt.zone()).toInstant();
  }

  private Instant end(String date) {
    LocalDate day = date(date);
    return day == null ? null : day.plusDays(1).atStartOfDay(fmt.zone()).toInstant();
  }

  private static LocalDate date(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(text);
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}
