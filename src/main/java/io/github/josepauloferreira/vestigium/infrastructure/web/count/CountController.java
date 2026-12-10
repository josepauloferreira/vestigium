package io.github.josepauloferreira.vestigium.infrastructure.web.count;

import io.github.josepauloferreira.vestigium.application.count.CountQueries;
import io.github.josepauloferreira.vestigium.application.count.CountService;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.DecimalInput;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

/**
 * "Contagem": a blind count sheet (the system balance is not shown, so it cannot bias the count),
 * the past counts, and the result of each count.
 */
@Controller
@RequiredArgsConstructor
class CountController {
  static final String FIELD = "contado_";
  static final List<Integer> SIZES = List.of(5, 10, 20);
  private static final int DEFAULT_SIZE = 10;

  private final CountQueries counts;
  private final CountService service;
  private final StockQueries stock;
  private final Clock clock;

  @GetMapping("/contagem")
  String sheet(
      @RequestParam(name = "quantos", required = false) Integer size,
      @RequestParam(name = "categoria", required = false) String category,
      Model model) {
    fill(model, size, category);
    return "count";
  }

  @PostMapping("/contagem")
  String record(
      @RequestParam(name = "quantos", required = false) Integer size,
      @RequestParam(name = "categoria", required = false) String category,
      @RequestParam(name = "note", required = false) String note,
      @RequestParam Map<String, String> params,
      Authentication user,
      Model model,
      RedirectAttributes redirect) {
    Map<String, String> typed = new LinkedHashMap<>();
    params.forEach(
        (key, value) -> {
          if (key.startsWith(FIELD)) {
            typed.put(key.substring(FIELD.length()), value);
          }
        });
    String invalid = null;
    try {
      Map<ItemId, BigDecimal> counted = new LinkedHashMap<>();
      for (var entry : typed.entrySet()) {
        invalid = entry.getKey();
        var item = stock.item(new ItemId(UUID.fromString(entry.getKey())));
        String label = item.map(StockQueries.ItemBalance::name).orElse("Item");
        BigDecimal quantity = DecimalInput.parse(entry.getValue(), label);
        if (quantity != null) {
          if (quantity.signum() < 0) {
            throw new IllegalArgumentException(
                label + ": a quantidade contada não pode ser negativa");
          }
          counted.put(new ItemId(UUID.fromString(entry.getKey())), quantity);
        }
      }
      invalid = null;
      var count = service.record(counted, user.getName(), note);
      long differences = count.lines().size() - count.matched();
      redirect.addFlashAttribute(
          "message",
          differences == 0
              ? "Contagem registrada: tudo bateu"
              : "Contagem registrada: "
                  + differences
                  + (differences == 1 ? " diferença virou ajuste" : " diferenças viraram ajuste"));
      return "redirect:/contagem/" + count.id();
    } catch (BusinessRuleException | IllegalArgumentException e) {
      model.addAttribute("error", e.getMessage());
      model.addAttribute("typed", typed);
      model.addAttribute("invalidKey", invalid);
      model.addAttribute("note", note);
      fill(model, size, category);
      keepTyped(model, typed);
      return "count";
    }
  }

  @GetMapping("/contagem/{id}")
  String result(@PathVariable String id, Model model) {
    UUID countId;
    try {
      countId = UUID.fromString(id);
    } catch (IllegalArgumentException e) {
      throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    var detail =
        counts.count(countId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    model.addAttribute("detail", detail);
    model.addAttribute(
        "rate",
        new CountQueries.Accuracy(detail.summary().items(), detail.summary().matched()).rate());
    return "count-result";
  }

  /** Typed items that the sheet would no longer list stay on it, so no typed value is lost. */
  @SuppressWarnings("unchecked")
  private void keepTyped(Model model, Map<String, String> typed) {
    var shown =
        new java.util.ArrayList<>((List<CountQueries.CountItem>) model.getAttribute("items"));
    var listed =
        shown.stream()
            .map(i -> i.id().value().toString())
            .collect(java.util.stream.Collectors.toSet());
    counts.category("").stream()
        .filter(i -> typed.containsKey(i.id().value().toString()))
        .filter(i -> !listed.contains(i.id().value().toString()))
        .forEach(shown::add);
    model.addAttribute("items", shown);
  }

  private void fill(Model model, Integer size, String category) {
    boolean byCategory = category != null && !category.isBlank();
    int chosen = size != null && SIZES.contains(size) ? size : DEFAULT_SIZE;
    model.addAttribute(
        "items",
        byCategory
            ? counts.category(category)
            : counts.suggestions(chosen, clock.instant().minus(Duration.ofDays(90))));
    model.addAttribute("quantos", chosen);
    model.addAttribute("sizes", SIZES);
    model.addAttribute("categoria", byCategory ? category : "");
    model.addAttribute(
        "categories",
        stock.items("").stream()
            .map(StockQueries.ItemBalance::category)
            .filter(Objects::nonNull)
            .distinct()
            .sorted()
            .toList());
    model.addAttribute("recent", counts.recent(20));
    model.addAttribute("field", FIELD);
  }
}
