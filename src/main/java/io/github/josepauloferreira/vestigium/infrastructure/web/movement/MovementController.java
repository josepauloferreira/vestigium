package io.github.josepauloferreira.vestigium.infrastructure.web.movement;

import io.github.josepauloferreira.vestigium.application.foreman.ForemanService;
import io.github.josepauloferreira.vestigium.application.movement.InsufficientStockException;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.application.movement.StockService;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.MovementId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.DecimalInput;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.Formats;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;

@Controller
@RequiredArgsConstructor
class MovementController {
  private static final List<MovementType> FORM_TYPES =
      List.of(
          MovementType.EXIT,
          MovementType.ENTRY,
          MovementType.RETURN,
          MovementType.ADJUSTMENT,
          MovementType.INITIAL_STOCK);

  private final StockService stock;
  private final StockQueries queries;
  private final ForemanService foremen;
  private final Formats fmt;
  private final Clock clock;

  /** Shown when a movement would leave an item below zero, with a shortcut to adjust it. */
  record ShortageView(String item, String unit, String balance, String missing, String adjustUrl) {}

  @GetMapping("/movimentos/novo")
  String newMovement(
      @RequestParam(required = false) MovementType type,
      @RequestParam(required = false) String item,
      @RequestParam(required = false) String quantity,
      @RequestParam(required = false) String direction,
      @RequestParam(required = false) AdjustmentReason reason,
      Model model) {
    var form = new MovementForm();
    if (type != null && FORM_TYPES.contains(type)) {
      form.setType(type);
    }
    form.setReason(reason);
    form.setOccurredAt(fmt.inputDateTime(clock.instant()));
    if (item != null) {
      var line = new MovementForm.Line();
      line.setItem(item);
      line.setQuantity(quantity);
      if (direction != null) {
        line.setDirection(direction);
      }
      form.getLines().add(line);
    }
    return showForm(form, model);
  }

  @PostMapping("/movimentos")
  String record(@ModelAttribute MovementForm form, Model model, RedirectAttributes redirect) {
    try {
      Movement movement = stock.record(toMovement(form));
      int lines = movement.lines().size();
      redirect.addFlashAttribute(
          "message",
          fmt.recordedMessage(movement.type()) + " · " + lines + (lines == 1 ? " item" : " itens"));
      redirect.addFlashAttribute("messageLink", "/movimentos/" + movement.id().value());
      redirect.addFlashAttribute("messageLinkText", "Ver movimento");
      return "redirect:/movimentos/novo?type=" + movement.type();
    } catch (InsufficientStockException e) {
      model.addAttribute("error", e.getMessage());
      model.addAttribute("shortages", e.shortages().stream().map(this::view).toList());
    } catch (BusinessRuleException | IllegalArgumentException e) {
      model.addAttribute("error", e.getMessage());
    }
    return showForm(form, model);
  }

  @PostMapping("/movimentos/{id}/estorno")
  String reverse(
      @PathVariable UUID id,
      @RequestParam UUID itemId,
      @RequestParam(required = false) String note,
      @RequestParam(required = false) String voltar,
      RedirectAttributes redirect) {
    try {
      stock.reverse(new MovementId(id), note);
      redirect.addFlashAttribute("message", "Movimento estornado");
    } catch (BusinessRuleException | IllegalArgumentException e) {
      redirect.addFlashAttribute("error", e.getMessage());
    }
    return "movimento".equals(voltar) ? "redirect:/movimentos/" + id : "redirect:/itens/" + itemId;
  }

  private String showForm(MovementForm form, Model model) {
    form.padLines();
    model.addAttribute("form", form);
    model.addAttribute("types", FORM_TYPES);
    model.addAttribute("reasons", AdjustmentReason.values());
    model.addAttribute("foremen", foremen.all());
    var items = queries.items("");
    model.addAttribute("items", items);
    // Balances for the live hint under each item field (read by movement-form.js).
    model.addAttribute(
        "itemData",
        items.stream()
            .map(
                i ->
                    java.util.Map.of(
                        "name", i.name(),
                        "balance", i.balance().toPlainString(),
                        "label", fmt.qtyUnit(i.balance(), i.unit()),
                        "unit", fmt.unit(i.unit()),
                        "units", fmt.units(i.unit())))
            .toList());
    return "movement-new";
  }

  private Movement toMovement(MovementForm form) {
    MovementType type = form.getType();
    if (type == null || !FORM_TYPES.contains(type)) {
      throw new IllegalArgumentException("Escolha o tipo de movimento");
    }
    Instant occurredAt = occurredAt(form.getOccurredAt());
    Instant now = clock.instant();
    List<Movement.Line> lines = lines(form, type);
    ForemanId foreman = form.getForemanId() == null ? null : new ForemanId(form.getForemanId());
    String note = form.getNote();
    return switch (type) {
      case EXIT -> Movement.exit(foreman, lines, occurredAt, now, note);
      case RETURN -> Movement.returnOf(foreman, lines, occurredAt, now, note);
      case ENTRY -> Movement.entry(lines, occurredAt, now, note);
      case ADJUSTMENT -> Movement.adjustment(form.getReason(), lines, occurredAt, now, note);
      case INITIAL_STOCK -> {
        if (lines.size() != 1) {
          throw new IllegalArgumentException("Estoque inicial tem exatamente um item");
        }
        yield Movement.initialStock(lines.getFirst(), occurredAt, now, note);
      }
      case REVERSAL -> throw new IllegalArgumentException("Escolha o tipo de movimento");
    };
  }

  private Instant occurredAt(String text) {
    if (text == null || text.isBlank()) {
      throw new IllegalArgumentException("Informe a data e a hora do movimento");
    }
    try {
      return fmt.parseInputDateTime(text);
    } catch (DateTimeParseException e) {
      throw new IllegalArgumentException("Data e hora inválidas");
    }
  }

  private List<Movement.Line> lines(MovementForm form, MovementType type) {
    var lines = new ArrayList<Movement.Line>();
    int number = 0;
    for (MovementForm.Line input : form.getLines()) {
      number++;
      if (input == null || input.isBlank()) {
        continue;
      }
      String label = "Linha " + number;
      if (input.getItem() == null || input.getItem().isBlank()) {
        throw new IllegalArgumentException(label + ": informe o item");
      }
      var item =
          queries
              .itemByName(input.getItem())
              .orElseThrow(
                  () ->
                      new IllegalArgumentException(
                          label + ": item não encontrado \"" + input.getItem().strip() + "\""));
      BigDecimal quantity = DecimalInput.parse(input.getQuantity(), label + ", quantidade");
      if (quantity == null) {
        throw new IllegalArgumentException(label + ": informe a quantidade");
      }
      if (type == MovementType.ADJUSTMENT && "-".equals(input.getDirection())) {
        quantity = quantity.negate();
      }
      BigDecimal price =
          type.acceptsUnitPrice()
              ? DecimalInput.parse(input.getUnitPrice(), label + ", preço unitário")
              : null;
      lines.add(new Movement.Line(item.id(), quantity, price));
    }
    return lines;
  }

  private ShortageView view(InsufficientStockException.Shortage shortage) {
    var item = queries.item(shortage.itemId()).orElseThrow();
    BigDecimal missing = shortage.balanceAfter().negate();
    String adjustUrl =
        UriComponentsBuilder.fromPath("/movimentos/novo")
            .queryParam("type", MovementType.ADJUSTMENT)
            .queryParam("reason", AdjustmentReason.PHYSICAL_COUNT)
            .queryParam("item", item.name())
            .queryParam("quantity", missing.stripTrailingZeros().toPlainString().replace('.', ','))
            .queryParam("direction", "+")
            .encode()
            .toUriString();
    return new ShortageView(
        item.name(),
        fmt.unit(item.unit()),
        fmt.qtyUnit(shortage.balance(), item.unit()),
        fmt.qty(missing),
        adjustUrl);
  }
}
