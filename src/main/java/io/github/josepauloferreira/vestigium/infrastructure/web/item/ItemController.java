package io.github.josepauloferreira.vestigium.infrastructure.web.item;

import io.github.josepauloferreira.vestigium.application.count.CountQueries;
import io.github.josepauloferreira.vestigium.application.item.InvalidMinimumException;
import io.github.josepauloferreira.vestigium.application.item.ItemRepository;
import io.github.josepauloferreira.vestigium.application.item.ItemService;
import io.github.josepauloferreira.vestigium.application.movement.JournalQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.report.MinimumSuggestions;
import io.github.josepauloferreira.vestigium.application.report.ReportQueries;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.domain.item.ItemChange;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.DecimalInput;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.Formats;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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
  private static final String MINIMUM_FIELD = "minimo_";

  private final StockQueries queries;
  private final ItemService items;
  private final JournalQueries journal;
  private final ItemRepository catalog;
  private final CountQueries counts;
  private final ReportQueries reports;
  private final Formats fmt;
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
      @RequestParam(name = "repor", required = false) Boolean onlyRestock,
      Model model) {
    boolean zero = onlyZero != null && onlyZero;
    boolean restock = !zero && onlyRestock != null && onlyRestock;
    var shown =
        inCategory(queries.items(search), category).stream()
            .filter(i -> !zero || i.balance().signum() == 0)
            .filter(i -> !restock || i.needsRestock())
            .toList();
    model.addAttribute("q", search == null ? "" : search);
    model.addAttribute("categoria", category == null ? "" : category);
    model.addAttribute("zerados", zero);
    model.addAttribute("repor", restock);
    model.addAttribute("items", shown);
    model.addAttribute("categories", categories());
    var everything = queries.items("");
    model.addAttribute("totalItems", everything.size());
    model.addAttribute(
        "zeroCount", everything.stream().filter(i -> i.balance().signum() == 0).count());
    model.addAttribute(
        "restockCount", everything.stream().filter(StockQueries.ItemBalance::needsRestock).count());
    return "items";
  }

  /** One table to type the minimums of many items at once (the operator's first setup). */
  @GetMapping("/itens/minimos")
  String minimums(
      @RequestParam(name = "q", required = false) String search,
      @RequestParam(name = "categoria", required = false) String category,
      @RequestParam(name = "cobertura", required = false) Integer cover,
      Model model) {
    fillMinimums(model, search, category, cover);
    return "minimums";
  }

  @PostMapping("/itens/minimos")
  String saveMinimums(
      @RequestParam(name = "q", required = false) String search,
      @RequestParam(name = "categoria", required = false) String category,
      @RequestParam(name = "cobertura", required = false) Integer cover,
      @RequestParam Map<String, String> params,
      Authentication user,
      Model model,
      RedirectAttributes redirect) {
    Map<String, String> typed = new LinkedHashMap<>();
    params.forEach(
        (key, value) -> {
          if (key.startsWith(MINIMUM_FIELD)) {
            typed.put(key.substring(MINIMUM_FIELD.length()), value);
          }
        });
    try {
      Map<ItemId, Optional<BigDecimal>> minimums = new LinkedHashMap<>();
      for (var item : queries.items("")) {
        String text = typed.get(item.id().value().toString());
        if (text != null) {
          try {
            minimums.put(item.id(), Optional.ofNullable(DecimalInput.parse(text, item.name())));
          } catch (IllegalArgumentException e) {
            throw new InvalidMinimumException(item.id(), e.getMessage(), e);
          }
        }
      }
      int changed = items.setMinimumStocks(minimums, user.getName());
      redirect.addFlashAttribute(
          "message",
          changed == 0
              ? "Nenhum mínimo mudou"
              : changed == 1 ? "1 mínimo salvo" : changed + " mínimos salvos");
      redirect.addAttribute("q", search == null ? "" : search);
      redirect.addAttribute("categoria", category == null ? "" : category);
      redirect.addAttribute("cobertura", coverDays(cover));
      return "redirect:/itens/minimos";
    } catch (BusinessRuleException | IllegalArgumentException e) {
      model.addAttribute("error", e.getMessage());
      model.addAttribute("typed", typed);
      if (e instanceof InvalidMinimumException invalid) {
        model.addAttribute("invalidKey", invalid.itemId().value().toString());
      }
      fillMinimums(model, search, category, cover);
      return "minimums";
    }
  }

  @PostMapping("/itens/{id}/minimo")
  String saveMinimum(
      @PathVariable String id,
      @RequestParam(name = "minimo", required = false) String minimum,
      Authentication user,
      RedirectAttributes redirect) {
    ItemId itemId = parse(id);
    try {
      var item =
          items.setMinimumStock(
              itemId, DecimalInput.parse(minimum, "Estoque mínimo"), user.getName());
      redirect.addFlashAttribute(
          "message",
          item.minimumStock() == null
              ? "Estoque mínimo removido"
              : "Estoque mínimo: " + fmt.qtyUnit(item.minimumStock(), item.unit()));
    } catch (BusinessRuleException | IllegalArgumentException e) {
      redirect.addFlashAttribute("minimumError", e.getMessage());
      redirect.addFlashAttribute("minimumTyped", minimum);
    }
    return "redirect:/itens/" + id;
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
    model.addAttribute("lastCount", counts.lastCount(itemId).orElse(null));
    model.addAttribute(
        "suggestedMinimum",
        MinimumSuggestions.suggest(
                reports.load(clock.instant()),
                clock.instant(),
                MinimumSuggestions.DEFAULT_COVER_DAYS)
            .get(itemId));
    model.addAttribute("coverDays", MinimumSuggestions.DEFAULT_COVER_DAYS);
    model.addAttribute(
        "changes", catalog.changes(itemId).stream().map(c -> changeRow(c, item.unit())).toList());
    model.addAttribute(
        "activity", journal.itemActivity(itemId, clock.instant().minus(30, ChronoUnit.DAYS)));
    model.addAttribute("reversal", MovementType.REVERSAL);
    model.addAttribute(
        "quickTypes",
        List.of(
            MovementType.EXIT, MovementType.ENTRY, MovementType.RETURN, MovementType.ADJUSTMENT));
    return "item";
  }

  private static int coverDays(Integer cover) {
    return cover != null && MinimumSuggestions.COVER_CHOICES.contains(cover)
        ? cover
        : MinimumSuggestions.DEFAULT_COVER_DAYS;
  }

  /** A catalog change ready to show: "Estoque mínimo: — → 10 pares". */
  record ChangeRow(Instant at, String by, String field, String from, String to) {}

  private ChangeRow changeRow(ItemChange change, PhysicalUnit unit) {
    return new ChangeRow(
        change.changedAt(),
        change.changedBy(),
        switch (change.field()) {
          case MINIMUM_STOCK -> "Estoque mínimo";
        },
        quantityText(change.oldValue(), unit),
        quantityText(change.newValue(), unit));
  }

  private String quantityText(String value, PhysicalUnit unit) {
    return value == null ? "sem mínimo" : fmt.qtyUnit(new BigDecimal(value), unit);
  }

  private void fillMinimums(Model model, String search, String category, Integer cover) {
    int days = coverDays(cover);
    var suggested =
        MinimumSuggestions.suggest(reports.load(clock.instant()), clock.instant(), days);
    Map<String, String> suggestions = new java.util.HashMap<>();
    suggested.forEach((id, value) -> suggestions.put(id.value().toString(), fmt.qty(value)));
    model.addAttribute("suggestions", suggestions);
    model.addAttribute("cobertura", days);
    model.addAttribute("coverChoices", MinimumSuggestions.COVER_CHOICES);
    model.addAttribute("historyDays", MinimumSuggestions.HISTORY_DAYS);
    model.addAttribute("q", search == null ? "" : search);
    model.addAttribute("categoria", category == null ? "" : category);
    model.addAttribute("items", inCategory(queries.items(search), category));
    model.addAttribute("categories", categories());
    model.addAttribute("field", MINIMUM_FIELD);
  }

  private static List<StockQueries.ItemBalance> inCategory(
      List<StockQueries.ItemBalance> items, String category) {
    return items.stream()
        .filter(i -> category == null || category.isBlank() || category.equals(i.category()))
        .toList();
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
