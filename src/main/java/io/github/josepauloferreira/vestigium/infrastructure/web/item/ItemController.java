package io.github.josepauloferreira.vestigium.infrastructure.web.item;

import io.github.josepauloferreira.vestigium.application.item.ItemService;
import io.github.josepauloferreira.vestigium.application.movement.JournalQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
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
class ItemController {
  private final StockQueries queries;
  private final ItemService items;
  private final JournalQueries journal;
  private final Clock clock;

  /** The operator lands at the counter (entry screen); the viewer on the overview. */
  @GetMapping("/")
  String home(Authentication user) {
    boolean operator =
        user != null
            && user.getAuthorities().stream()
                .anyMatch(a -> "ROLE_OPERATOR".equals(a.getAuthority()));
    return operator ? "redirect:/movimentos/novo" : "redirect:/inicio";
  }

  @GetMapping("/itens")
  String list(
      @RequestParam(name = "q", required = false) String search,
      @RequestParam(name = "categoria", required = false) String category,
      @RequestParam(name = "zerados", required = false) Boolean onlyZero,
      Model model) {
    var all = queries.items(search);
    var shown =
        all.stream()
            .filter(i -> category == null || category.isBlank() || category.equals(i.category()))
            .filter(i -> onlyZero == null || !onlyZero || i.balance().signum() == 0)
            .toList();
    model.addAttribute("q", search == null ? "" : search);
    model.addAttribute("categoria", category == null ? "" : category);
    model.addAttribute("zerados", onlyZero != null && onlyZero);
    model.addAttribute("items", shown);
    model.addAttribute("categories", categories());
    var everything = queries.items("");
    model.addAttribute("totalItems", everything.size());
    model.addAttribute(
        "zeroCount", everything.stream().filter(i -> i.balance().signum() == 0).count());
    return "items";
  }

  @GetMapping("/itens/novo")
  String newItem(Model model) {
    model.addAttribute("units", PhysicalUnit.values());
    model.addAttribute("categories", categories());
    return "item-new";
  }

  @PostMapping("/itens")
  String create(
      @RequestParam String name,
      @RequestParam(required = false) PhysicalUnit unit,
      @RequestParam(required = false) String category,
      Model model,
      RedirectAttributes redirect) {
    try {
      if (unit == null) {
        throw new IllegalArgumentException("Escolha a unidade");
      }
      var item = items.create(name, unit, category);
      redirect.addFlashAttribute("message", "Item cadastrado: " + item.name());
      return "redirect:/itens/" + item.id().value();
    } catch (BusinessRuleException | IllegalArgumentException | NullPointerException e) {
      model.addAttribute("error", e.getMessage());
      model.addAttribute("name", name);
      model.addAttribute("unit", unit);
      model.addAttribute("category", category);
      model.addAttribute("units", PhysicalUnit.values());
      model.addAttribute("categories", categories());
      return "item-new";
    }
  }

  @GetMapping("/itens/{id}")
  String detail(@PathVariable String id, Model model) {
    ItemId itemId = parse(id);
    var item = queries.item(itemId).orElseThrow(() -> notFound());
    model.addAttribute("item", item);
    model.addAttribute("history", queries.history(itemId).reversed());
    model.addAttribute(
        "activity", journal.itemActivity(itemId, clock.instant().minus(30, ChronoUnit.DAYS)));
    model.addAttribute("reversal", MovementType.REVERSAL);
    model.addAttribute(
        "quickTypes",
        List.of(
            MovementType.EXIT, MovementType.ENTRY, MovementType.RETURN, MovementType.ADJUSTMENT));
    return "item";
  }

  private List<String> categories() {
    return queries.items("").stream()
        .map(StockQueries.ItemBalance::category)
        .filter(Objects::nonNull)
        .distinct()
        .sorted()
        .toList();
  }

  private static ItemId parse(String id) {
    try {
      return new ItemId(UUID.fromString(id));
    } catch (IllegalArgumentException e) {
      throw notFound();
    }
  }

  private static ResponseStatusException notFound() {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, "Item não encontrado");
  }
}
