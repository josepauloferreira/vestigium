package io.github.josepauloferreira.vestigium.infrastructure.web.shared;

import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Brazilian Portuguese labels and number/date formats, used by templates as {@code @fmt}. */
@Component("fmt")
public class Formats {
  private static final Locale PT_BR = Locale.of("pt", "BR");
  private static final DateTimeFormatter DATE_TIME =
      DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
  private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
  private static final DateTimeFormatter DAY_MONTH = DateTimeFormatter.ofPattern("dd/MM");
  private static final DateTimeFormatter DAY_MONTH_YEAR = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private static final DateTimeFormatter LONG_DATE =
      DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", PT_BR);

  private final ZoneId zone;

  public Formats(@Value("${vestigium.zone:America/Sao_Paulo}") String zone) {
    this.zone = ZoneId.of(zone);
  }

  public ZoneId zone() {
    return zone;
  }

  /** 1234.500 becomes "1.234,5". */
  public String qty(BigDecimal value) {
    if (value == null) {
      return "";
    }
    var format = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(PT_BR));
    return format.format(value);
  }

  /** Signed quantity for history rows: "+5" or "−2,5". */
  public String signed(BigDecimal value) {
    return value.signum() > 0
        ? "+" + qty(value)
        : value.signum() < 0 ? "−" + qty(value.abs()) : "0";
  }

  public String money(BigDecimal value) {
    if (value == null) {
      return "";
    }
    var format = new DecimalFormat("#,##0.00##", DecimalFormatSymbols.getInstance(PT_BR));
    return "R$ " + format.format(value);
  }

  public String dateTime(Instant instant) {
    return instant == null ? "" : DATE_TIME.format(instant.atZone(zone));
  }

  /** Value for an HTML datetime-local input. */
  public String inputDateTime(Instant instant) {
    return INPUT.format(instant.atZone(zone));
  }

  public Instant parseInputDateTime(String text) {
    return LocalDateTime.parse(text, INPUT).atZone(zone).toInstant();
  }

  public String type(MovementType type) {
    return switch (type) {
      case INITIAL_STOCK -> "Estoque inicial";
      case ENTRY -> "Entrada";
      case EXIT -> "Saída";
      case RETURN -> "Devolução";
      case ADJUSTMENT -> "Ajuste";
      case REVERSAL -> "Estorno";
    };
  }

  public String reason(AdjustmentReason reason) {
    if (reason == null) {
      return "";
    }
    return switch (reason) {
      case PHYSICAL_COUNT -> "Contagem física";
      case DAMAGE_OR_LOSS -> "Perda ou avaria";
      case UNRECORDED_EXIT -> "Saída não lançada";
      case UNRECORDED_ENTRY -> "Entrada não lançada";
      case OTHER -> "Outro";
    };
  }

  /** Quantity with its unit in the right number: "1 par", "13 pares", "7,5 litros". */
  public String qtyUnit(BigDecimal value, PhysicalUnit unit) {
    if (value == null) {
      return "";
    }
    return qty(value) + "\u00a0" + unitFor(value, unit);
  }

  /** Unit name in the number that matches the quantity. */
  public String unitFor(BigDecimal value, PhysicalUnit unit) {
    boolean singular = value != null && value.abs().compareTo(BigDecimal.ONE) == 0;
    return singular ? unit(unit) : units(unit);
  }

  public String units(PhysicalUnit unit) {
    return switch (unit) {
      case PAIR -> "pares";
      case UNIT -> "unidades";
      case LITRE -> "litros";
      case ROLL -> "rolos";
      case KG -> "kg";
      case METRE -> "metros";
    };
  }

  /** Ledger tone of a movement type: in, out, adjust or neutral (opening balance, reversal). */
  public String tone(MovementType type, BigDecimal delta) {
    return switch (type) {
      case ENTRY, RETURN -> "in";
      case EXIT -> "out";
      case ADJUSTMENT -> "adjust";
      case INITIAL_STOCK, REVERSAL -> "neutral";
    };
  }

  public String tone(MovementType type) {
    return tone(type, null);
  }

  /** Lucide icon id of a movement type. */
  public String icon(MovementType type) {
    return switch (type) {
      case ENTRY -> "arrow-down-left";
      case EXIT -> "arrow-up-right";
      case RETURN -> "undo-2";
      case ADJUSTMENT -> "sliders-horizontal";
      case REVERSAL -> "rotate-ccw";
      case INITIAL_STOCK -> "flag";
    };
  }

  /** Short date for tables: "hoje 14:32", "ontem 09:10", "09/12 14:32", or with the year. */
  public String when(Instant instant) {
    if (instant == null) {
      return "";
    }
    var at = instant.atZone(zone);
    var today = LocalDateTime.now(zone).toLocalDate();
    var day = at.toLocalDate();
    String time = TIME.format(at);
    if (day.equals(today)) {
      return "hoje " + time;
    }
    if (day.equals(today.minusDays(1))) {
      return "ontem " + time;
    }
    return (day.getYear() == today.getYear() ? DAY_MONTH : DAY_MONTH_YEAR).format(at) + " " + time;
  }

  /** A fraction as a percentage: 0.6667 becomes "66,7%", 1.2 becomes "120%". */
  public String pct(BigDecimal fraction) {
    if (fraction == null) {
      return "—";
    }
    var format = new DecimalFormat("#,##0.#", DecimalFormatSymbols.getInstance(PT_BR));
    return format.format(fraction.movePointRight(2)) + "%";
  }

  /** Money rounded to cents for summaries: "R$ 1.234,50". */
  public String money2(BigDecimal value) {
    if (value == null) {
      return "—";
    }
    var format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(PT_BR));
    return (value.signum() < 0 ? "−R$ " : "R$ ") + format.format(value.abs());
  }

  /** "10/12/2026". */
  public String date(java.time.LocalDate date) {
    return date == null ? "" : DAY_MONTH_YEAR.format(date);
  }

  /** "10/12/2026" for an instant in the local zone. */
  public String date(Instant instant) {
    return instant == null ? "" : DAY_MONTH_YEAR.format(instant.atZone(zone));
  }

  /** "quarta-feira, 10 de dezembro de 2026". */
  public String longDate(java.time.LocalDate date) {
    return LONG_DATE.format(date);
  }

  /** Confirmation after recording: "Saída registrada", "Ajuste registrado". */
  public String recordedMessage(MovementType type) {
    return switch (type) {
      case EXIT -> "Saída registrada";
      case ENTRY -> "Entrada registrada";
      case RETURN -> "Devolução registrada";
      case ADJUSTMENT -> "Ajuste registrado";
      case INITIAL_STOCK -> "Estoque inicial registrado";
      case REVERSAL -> "Estorno registrado";
    };
  }

  /** Label of the button that records a movement of this type. */
  public String recordLabel(MovementType type) {
    return switch (type) {
      case EXIT -> "Registrar saída";
      case ENTRY -> "Registrar entrada";
      case RETURN -> "Registrar devolução";
      case ADJUSTMENT -> "Registrar ajuste";
      case INITIAL_STOCK -> "Registrar estoque inicial";
      case REVERSAL -> "Estornar";
    };
  }

  public String unit(PhysicalUnit unit) {
    return switch (unit) {
      case PAIR -> "par";
      case UNIT -> "unidade";
      case LITRE -> "litro";
      case ROLL -> "rolo";
      case KG -> "kg";
      case METRE -> "metro";
    };
  }
}
