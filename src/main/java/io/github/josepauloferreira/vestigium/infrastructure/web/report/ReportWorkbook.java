package io.github.josepauloferreira.vestigium.infrastructure.web.report;

import io.github.josepauloferreira.vestigium.application.count.CountQueries;
import io.github.josepauloferreira.vestigium.application.report.StockReport;
import io.github.josepauloferreira.vestigium.application.report.StockReport.AdjustmentEntry;
import io.github.josepauloferreira.vestigium.application.report.StockReport.GroupRow;
import io.github.josepauloferreira.vestigium.application.report.StockReport.ItemRow;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.Formats;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.dhatim.fastexcel.Workbook;
import org.dhatim.fastexcel.Worksheet;

/**
 * The report as an .xlsx file: a summary sheet plus one sheet per table, with real numbers (not
 * text), so the boss can sort, filter and chart them in Excel.
 */
final class ReportWorkbook {
  private static final String QTY = "#,##0.###";
  private static final String MONEY = "#,##0.00";
  private static final String PERCENT = "0.0%";
  private static final String DATE = "dd/mm/yyyy hh:mm";

  private ReportWorkbook() {}

  static void write(
      StockReport report,
      ReportPeriod period,
      CountQueries.Accuracy accuracy,
      Formats fmt,
      OutputStream out)
      throws IOException {
    try (Workbook workbook = new Workbook(out, "Vestigium", "1.0")) {
      summary(workbook.newWorksheet("Resumo"), report, period, accuracy, fmt);
      items(workbook.newWorksheet("Itens"), report.items(), fmt);
      groups(workbook.newWorksheet("Encarregados"), "Encarregado", report.foremen());
      groups(workbook.newWorksheet("Categorias"), "Categoria", report.categories());
      abc(workbook.newWorksheet("Curva ABC"), report);
      adjustments(workbook.newWorksheet("Ajustes"), report.adjustments(), fmt);
      idle(workbook.newWorksheet("Estoque parado"), report, fmt);
    }
  }

  private static void summary(
      Worksheet ws,
      StockReport report,
      ReportPeriod period,
      CountQueries.Accuracy accuracy,
      Formats fmt) {
    var t = report.totals();
    ws.value(0, 0, "Vestigium · Relatório de estoque");
    ws.style(0, 0).bold().fontSize(14).set();
    ws.value(1, 0, "Período");
    ws.value(1, 1, fmt.date(period.first()) + " a " + fmt.date(period.last()));
    ws.value(2, 0, "Dados desde");
    ws.value(2, 1, report.dataSince() == null ? "sem movimentos" : fmt.date(report.dataSince()));
    Object[][] rows = {
      {"Retiradas (saídas lançadas)", t.withdrawals(), null},
      {"Linhas de itens retirados", t.withdrawnLines(), null},
      {"Itens diferentes retirados", t.itemsWithdrawn(), null},
      {"Devoluções", t.returns(), null},
      {"Consumo em R$ (itens com preço)", t.consumptionValue(), MONEY},
      {"Itens consumidos", t.itemsConsumed(), null},
      {"Itens consumidos com preço", t.itemsConsumedPriced(), null},
      {"Perdas em ajustes (R$)", t.lossValue(), MONEY},
      {"Linhas de ajuste", t.adjustmentLines(), null},
      {"Itens para repor (hoje)", t.restockItems(), null},
      {"Itens parados (com saldo e sem saída)", report.idle().items(), null},
      {"Valor parado (R$, itens com preço)", report.idle().value(), MONEY},
      {"Itens contados", accuracy.lines(), null},
      {"Contagens que bateram", accuracy.rate(), PERCENT},
    };
    int r = 4;
    for (Object[] row : rows) {
      ws.value(r, 0, (String) row[0]);
      number(ws, r, 1, (Number) row[1], (String) row[2]);
      r++;
    }
    r++;
    String[] notes = {
      "Como ler:",
      "% das retiradas: quantas das retiradas de itens foram deste item, encarregado ou categoria.",
      "Giro: saída líquida ÷ saldo médio no período. 100% = o estoque médio foi usado uma vez.",
      "Saída líquida: saídas menos devoluções. Saídas estornadas não contam.",
      "Custo unitário: média ponderada dos preços de entrada e de estoque inicial.",
      "Curva ABC: A = itens que somam os primeiros 80% do gasto, B = até 95%, C = o resto.",
      "Dias de cobertura: saldo atual ÷ uso médio por dia nos últimos 90 dias.",
    };
    for (String note : notes) {
      ws.value(r++, 0, note);
    }
    ws.width(0, 42);
    ws.width(1, 18);
  }

  private static void items(Worksheet ws, List<ItemRow> rows, Formats fmt) {
    header(
        ws,
        "Item",
        "Categoria",
        "Unidade",
        "Retiradas",
        "% das retiradas",
        "Saídas",
        "Devoluções",
        "Saída líquida",
        "Saldo médio",
        "Giro",
        "Saldo atual",
        "Mínimo",
        "Repor",
        "Custo unitário (R$)",
        "Valor consumido (R$)",
        "Classe ABC",
        "Uso por dia",
        "Dias de cobertura");
    int r = 1;
    for (ItemRow row : rows) {
      ws.value(r, 0, row.name());
      ws.value(r, 1, row.category());
      ws.value(r, 2, fmt.units(row.unit()));
      number(ws, r, 3, row.withdrawals(), null);
      number(ws, r, 4, row.withdrawalShare(), PERCENT);
      number(ws, r, 5, row.exits(), QTY);
      number(ws, r, 6, row.returns(), QTY);
      number(ws, r, 7, row.netOut(), QTY);
      number(ws, r, 8, row.averageBalance(), QTY);
      number(ws, r, 9, row.turnover(), PERCENT);
      number(ws, r, 10, row.balance(), QTY);
      number(ws, r, 11, row.minimumStock(), QTY);
      ws.value(r, 12, row.needsRestock() ? "sim" : "");
      number(ws, r, 13, row.unitCost(), "#,##0.00##");
      number(ws, r, 14, row.value(), MONEY);
      ws.value(r, 15, row.abcClass() == null ? "" : row.abcClass().name());
      number(ws, r, 16, row.dailyUse(), "#,##0.0###");
      number(ws, r, 17, row.daysOfCover(), null);
      r++;
    }
    ws.width(0, 44);
    ws.width(1, 16);
    ws.freezePane(1, 1);
  }

  private static void groups(Worksheet ws, String label, List<GroupRow> rows) {
    header(ws, label, "Retiradas", "% das retiradas", "Itens diferentes", "Valor (R$)", "Obs.");
    int r = 1;
    for (GroupRow row : rows) {
      ws.value(r, 0, row.name());
      number(ws, r, 1, row.withdrawals(), null);
      number(ws, r, 2, row.share(), PERCENT);
      number(ws, r, 3, row.items(), null);
      number(ws, r, 4, row.value(), MONEY);
      ws.value(r, 5, row.partlyUnpriced() ? "há itens sem preço" : "");
      r++;
    }
    ws.width(0, 32);
    ws.freezePane(0, 1);
  }

  private static void abc(Worksheet ws, StockReport report) {
    header(ws, "Posição", "Item", "Classe", "Valor consumido (R$)", "% do valor", "% acumulado");
    BigDecimal total = report.abc().value();
    BigDecimal cumulative = BigDecimal.ZERO;
    int r = 1;
    for (ItemRow row : report.abc().ranked()) {
      cumulative = cumulative.add(row.value());
      number(ws, r, 0, r, null);
      ws.value(r, 1, row.name());
      ws.value(r, 2, row.abcClass().name());
      number(ws, r, 3, row.value(), MONEY);
      number(ws, r, 4, row.value().divide(total, java.math.MathContext.DECIMAL64), PERCENT);
      number(ws, r, 5, cumulative.divide(total, java.math.MathContext.DECIMAL64), PERCENT);
      r++;
    }
    if (report.abc().unpricedItems() > 0) {
      ws.value(
          r + 1,
          1,
          report.abc().unpricedItems() + " itens consumidos sem preço ficaram de fora da curva.");
    }
    ws.width(1, 44);
    ws.freezePane(0, 1);
  }

  private static void adjustments(Worksheet ws, List<AdjustmentEntry> rows, Formats fmt) {
    header(ws, "Data", "Item", "Quantidade", "Unidade", "Motivo", "Observação", "Valor (R$)");
    int r = 1;
    for (AdjustmentEntry row : rows) {
      ws.value(r, 0, LocalDateTime.ofInstant(row.occurredAt(), fmt.zone()));
      ws.style(r, 0).format(DATE).set();
      ws.value(r, 1, row.itemName());
      number(ws, r, 2, row.delta(), QTY);
      ws.value(r, 3, row.unit() == null ? "" : fmt.units(row.unit()));
      ws.value(r, 4, fmt.reason(row.reason()));
      ws.value(r, 5, row.note());
      number(ws, r, 6, row.value(), MONEY);
      r++;
    }
    ws.width(0, 17);
    ws.width(1, 44);
    ws.width(5, 40);
    ws.freezePane(0, 1);
  }

  private static void idle(Worksheet ws, StockReport report, Formats fmt) {
    header(ws, "Item", "Categoria", "Saldo", "Unidade", "Custo unitário (R$)", "Valor (R$)");
    int r = 1;
    for (ItemRow row : report.items()) {
      if (row.balance().signum() <= 0 || row.withdrawals() > 0) {
        continue;
      }
      ws.value(r, 0, row.name());
      ws.value(r, 1, row.category());
      number(ws, r, 2, row.balance(), QTY);
      ws.value(r, 3, fmt.units(row.unit()));
      number(ws, r, 4, row.unitCost(), "#,##0.00##");
      number(
          ws, r, 5, row.unitCost() == null ? null : row.balance().multiply(row.unitCost()), MONEY);
      r++;
    }
    ws.width(0, 44);
    ws.freezePane(0, 1);
  }

  private static void header(Worksheet ws, String... titles) {
    for (int c = 0; c < titles.length; c++) {
      ws.value(0, c, titles[c]);
      ws.style(0, c).bold().set();
      if (c > 0) {
        ws.width(c, Math.max(12, titles[c].length() + 2));
      }
    }
  }

  private static void number(Worksheet ws, int row, int col, Number value, String format) {
    if (value == null) {
      return;
    }
    ws.value(row, col, value);
    if (format != null) {
      ws.style(row, col).format(format).set();
    }
  }
}
