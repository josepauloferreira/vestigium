package io.github.josepauloferreira.vestigium.infrastructure.web.movement;

import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** What the operator typed in the movement form, kept as text until it is validated. */
@Getter
@Setter
public class MovementForm {
  static final int MIN_LINES = 5;

  private MovementType type = MovementType.EXIT;
  private String occurredAt;
  private UUID foremanId;
  private AdjustmentReason reason;
  private String note;
  private List<Line> lines = new ArrayList<>();

  @Getter
  @Setter
  public static class Line {
    private String item;
    private String quantity;
    private String unitPrice;
    private String direction = "+";

    boolean isBlank() {
      return blank(item) && blank(quantity) && blank(unitPrice);
    }

    private static boolean blank(String text) {
      return text == null || text.isBlank();
    }
  }

  /** Keeps a few empty rows so the operator can add items without extra clicks. */
  void padLines() {
    lines.removeIf(line -> line == null);
    int blanks = (int) lines.stream().filter(Line::isBlank).count();
    while (lines.size() < MIN_LINES || blanks < 2) {
      lines.add(new Line());
      blanks++;
    }
  }
}
