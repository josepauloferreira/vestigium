package io.github.josepauloferreira.vestigium.infrastructure.web.importing;

import io.github.josepauloferreira.vestigium.application.importing.InitialStockImport;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.Formats;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.io.Serializable;
import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Upload, preview and confirm a spreadsheet of counted stock. */
@Controller
@RequiredArgsConstructor
class ImportController {
  private static final String PENDING = "pendingImport";

  private final InitialStockImport importer;
  private final Formats fmt;
  private final Clock clock;

  /** What was read and previewed, kept until the operator confirms. */
  record Pending(String file, String sheet, Instant occurredAt, List<InitialStockImport.Row> rows)
      implements Serializable {}

  @GetMapping("/importar")
  String form(Model model) {
    model.addAttribute("occurredAt", fmt.inputDateTime(clock.instant()));
    return "import";
  }

  @PostMapping("/importar")
  String preview(
      @RequestParam("file") MultipartFile file,
      @RequestParam(required = false) String sheet,
      @RequestParam String occurredAt,
      HttpSession session,
      Model model) {
    model.addAttribute("occurredAt", occurredAt);
    model.addAttribute("sheet", sheet);
    try {
      if (file.isEmpty()) {
        throw new IllegalArgumentException("Escolha o arquivo da planilha");
      }
      Instant when = parse(occurredAt);
      SpreadsheetReader.Result read;
      try (var input = file.getInputStream()) {
        read = SpreadsheetReader.read(input, sheet);
      }
      var plan = importer.plan(read.rows(), when);
      session.setAttribute(
          PENDING, new Pending(file.getOriginalFilename(), read.sheet(), when, read.rows()));
      model.addAttribute("sheets", read.sheets());
      model.addAttribute("sheet", read.sheet());
      model.addAttribute("file", file.getOriginalFilename());
      model.addAttribute("plan", plan);
      model.addAttribute("statuses", InitialStockImport.Status.values());
    } catch (IllegalArgumentException | IOException e) {
      model.addAttribute("error", e.getMessage());
    }
    return "import";
  }

  @PostMapping("/importar/confirmar")
  String confirm(HttpSession session, RedirectAttributes redirect) {
    if (!(session.getAttribute(PENDING) instanceof Pending pending)) {
      redirect.addFlashAttribute("error", "Nada para importar. Envie a planilha de novo.");
      return "redirect:/importar";
    }
    try {
      var result = importer.apply(pending.rows(), pending.occurredAt());
      session.removeAttribute(PENDING);
      redirect.addFlashAttribute(
          "message",
          "Importação concluída: "
              + result.created()
              + " itens novos e "
              + result.existing()
              + " já cadastrados receberam estoque inicial.");
      return "redirect:/itens";
    } catch (BusinessRuleException | IllegalArgumentException e) {
      redirect.addFlashAttribute("error", e.getMessage());
      return "redirect:/importar";
    }
  }

  private Instant parse(String text) {
    try {
      return fmt.parseInputDateTime(text);
    } catch (DateTimeParseException | NullPointerException e) {
      throw new IllegalArgumentException("Informe a data e a hora da contagem");
    }
  }
}
