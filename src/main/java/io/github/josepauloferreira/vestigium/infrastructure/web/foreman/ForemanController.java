package io.github.josepauloferreira.vestigium.infrastructure.web.foreman;

import io.github.josepauloferreira.vestigium.application.foreman.ForemanService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
class ForemanController {
  private final ForemanService foremen;

  @GetMapping("/encarregados")
  String list(Model model) {
    model.addAttribute("foremen", foremen.all());
    return "foremen";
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
      model.addAttribute("foremen", foremen.all());
      return "foremen";
    }
  }
}
