package io.github.josepauloferreira.vestigium.infrastructure.web.foreman;

import io.github.josepauloferreira.vestigium.application.foreman.ForemanService;
import io.github.josepauloferreira.vestigium.application.movement.JournalQueries;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
class ForemanController {
  static final int DAYS = 30;

  private final ForemanService foremen;
  private final JournalQueries journal;
  private final Clock clock;

  @GetMapping("/encarregados")
  String list(Model model) {
    model.addAttribute("foremen", journal.foremen(since()));
    model.addAttribute("days", DAYS);
    return "foremen";
  }

  @GetMapping("/encarregados/{id}")
  String detail(@PathVariable UUID id, Model model) {
    var foremanId = new ForemanId(id);
    var foreman =
        foremen
            .find(foremanId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    model.addAttribute("foreman", foreman);
    model.addAttribute("days", DAYS);
    model.addAttribute("taken", journal.withdrawnBy(foremanId, since()));
    model.addAttribute(
        "movements",
        journal
            .movements(new JournalQueries.Filter(null, foremanId, null, null, null), 0, 20)
            .rows());
    return "foreman";
  }

  private Instant since() {
    return clock.instant().minus(DAYS, ChronoUnit.DAYS);
  }

  @PostMapping("/encarregados")
  String create(@RequestParam String name, Model model, RedirectAttributes redirect) {
    try {
      var foreman = foremen.create(name);
      redirect.addFlashAttribute("message", "Encarregado cadastrado: " + foreman.name());
      return "redirect:/encarregados";
    } catch (IllegalArgumentException | NullPointerException e) {
      model.addAttribute("error", e.getMessage());
      model.addAttribute("name", name);
      model.addAttribute("foremen", journal.foremen(since()));
      model.addAttribute("days", DAYS);
      return "foremen";
    }
  }
}
