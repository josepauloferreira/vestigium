package io.github.josepauloferreira.vestigium.infrastructure.web.importing;

import io.github.josepauloferreira.vestigium.application.importing.InitialStockImport;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.infrastructure.web.shared.DecimalInput;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.dhatim.fastexcel.reader.Cell;
import org.dhatim.fastexcel.reader.CellType;
import org.dhatim.fastexcel.reader.ReadableWorkbook;
import org.dhatim.fastexcel.reader.Row;
import org.dhatim.fastexcel.reader.Sheet;

/**
 * Reads counted stock from an .xlsx sheet. Columns are found by their header, in any order: item
 * (Item / Descrição / Nome / Produto), unit (Unidade / Medida), quantity (Quantidade / Quantidade
 * em estoque / Saldo), and optionally category (Categoria / ID de estoque) and unit price (Preço
 * unitário / Preço / Valor unitário).
 */
public final class SpreadsheetReader {
  private static final int HEADER_SEARCH_ROWS = 15;

  private static final List<String> NAME =
      List.of("ITEM", "DESCRICAO", "NOME", "PRODUTO", "MATERIAL");
  private static final List<String> UNIT = List.of("UNIDADE", "MEDIDA", "UN", "UND");
  private static final List<String> QUANTITY =
      List.of("QUANTIDADE", "QUANTIDADE EM ESTOQUE", "QTD", "QTDE", "SALDO", "ESTOQUE");
  private static final List<String> CATEGORY =
      List.of("CATEGORIA", "ID DE ESTOQUE", "GRUPO", "TIPO");
  private static final List<String> PRICE =
      List.of("PRECO UNITARIO", "PRECO", "VALOR UNITARIO", "VALOR");

  /** How people write units in the warehouse spreadsheets. */
  private static final Map<String, PhysicalUnit> UNITS = new HashMap<>();

  static {
    for (String alias :
        List.of(
            "UNIDADE",
            "UNIDADES",
            "UN",
            "UND",
            "UNID",
            "PECA",
            "PECAS",
            "CONJUNTO",
            "CONJUNTOS",
            "PACOTE",
            "PACOTES",
            "POTE",
            "POTES",
            "UNIT")) {
      UNITS.put(alias, PhysicalUnit.UNIT);
    }
    for (String alias : List.of("PAR", "PARES", "PAIR")) UNITS.put(alias, PhysicalUnit.PAIR);
    for (String alias : List.of("LITRO", "LITROS", "L", "LT", "LITRE"))
      UNITS.put(alias, PhysicalUnit.LITRE);
    for (String alias : List.of("ROLO", "ROLOS", "ROLL")) UNITS.put(alias, PhysicalUnit.ROLL);
    for (String alias : List.of("KG", "QUILO", "QUILOS", "KILO", "KILOS"))
      UNITS.put(alias, PhysicalUnit.KG);
    for (String alias : List.of("METRO", "METROS", "M", "METRE"))
      UNITS.put(alias, PhysicalUnit.METRE);
  }

  public record Result(List<String> sheets, String sheet, List<InitialStockImport.Row> rows) {}

  private SpreadsheetReader() {}

  /** Reads {@code sheetName}, or the first sheet when it is blank. */
  public static Result read(InputStream input, String sheetName) throws IOException {
    try (var workbook = new ReadableWorkbook(input)) {
      List<String> names = workbook.getSheets().map(Sheet::getName).toList();
      Sheet sheet =
          sheetName == null || sheetName.isBlank()
              ? workbook.getFirstSheet()
              : workbook
                  .getSheets()
                  .filter(s -> s.getName().strip().equalsIgnoreCase(sheetName.strip()))
                  .findFirst()
                  .orElseThrow(
                      () -> new IllegalArgumentException("Aba não encontrada: " + sheetName));
      return new Result(names, sheet.getName(), rows(sheet.read()));
    } catch (IOException | RuntimeException e) {
      if (e instanceof IllegalArgumentException) {
        throw e;
      }
      throw new IllegalArgumentException("Não consegui ler o arquivo. Ele é uma planilha .xlsx?");
    }
  }

  private static List<InitialStockImport.Row> rows(List<Row> sheet) {
    Map<String, Integer> columns = null;
    int headerIndex = -1;
    for (int i = 0; i < Math.min(HEADER_SEARCH_ROWS, sheet.size()) && columns == null; i++) {
      columns = header(sheet.get(i));
      headerIndex = i;
    }
    if (columns == null) {
      throw new IllegalArgumentException(
          "Não achei o cabeçalho. A aba precisa de colunas Item (ou Descrição), Unidade e"
              + " Quantidade.");
    }
    var rows = new ArrayList<InitialStockImport.Row>();
    for (Row row : sheet.subList(headerIndex + 1, sheet.size())) {
      String name = text(row, columns.get("name"));
      String unitText = text(row, columns.get("unit"));
      String quantityText = text(row, columns.get("quantity"));
      if (name == null && unitText == null && quantityText == null) {
        continue;
      }
      rows.add(toRow(row, columns, name, unitText));
    }
    return rows;
  }

  private static InitialStockImport.Row toRow(
      Row row, Map<String, Integer> columns, String name, String unitText) {
    int line = row.getRowNum();
    String category = text(row, columns.get("category"));
    try {
      if (name == null) {
        throw new IllegalArgumentException("Nome do item em branco");
      }
      PhysicalUnit unit = unit(unitText);
      BigDecimal quantity = number(row, columns.get("quantity"), "Quantidade");
      BigDecimal price = number(row, columns.get("price"), "Preço unitário");
      return new InitialStockImport.Row(line, clean(name), unit, category, quantity, price, null);
    } catch (IllegalArgumentException e) {
      return new InitialStockImport.Row(
          line, name == null ? null : clean(name), null, category, null, null, e.getMessage());
    }
  }

  private static Map<String, Integer> header(Row row) {
    var found = new HashMap<String, Integer>();
    var byName = new HashMap<String, Integer>();
    for (int i = 0; i < row.getCellCount(); i++) {
      String text = text(row, i);
      if (text != null) {
        byName.putIfAbsent(normalize(text), i);
      }
    }
    first(byName, NAME).ifPresent(i -> found.put("name", i));
    first(byName, UNIT).ifPresent(i -> found.put("unit", i));
    first(byName, QUANTITY).ifPresent(i -> found.put("quantity", i));
    first(byName, CATEGORY).ifPresent(i -> found.put("category", i));
    first(byName, PRICE).ifPresent(i -> found.put("price", i));
    boolean complete =
        found.containsKey("name") && found.containsKey("unit") && found.containsKey("quantity");
    return complete ? found : null;
  }

  /** The first header of {@code candidates} present, in their order of preference. */
  private static Optional<Integer> first(Map<String, Integer> byName, List<String> candidates) {
    return candidates.stream().filter(byName::containsKey).map(byName::get).findFirst();
  }

  private static PhysicalUnit unit(String text) {
    if (text == null) {
      throw new IllegalArgumentException("Unidade em branco");
    }
    PhysicalUnit unit = UNITS.get(normalize(text).replace(".", ""));
    if (unit == null) {
      throw new IllegalArgumentException("Unidade desconhecida: " + text.strip());
    }
    return unit;
  }

  private static BigDecimal number(Row row, Integer column, String label) {
    if (column == null) {
      return null;
    }
    Optional<Cell> cell = row.getOptionalCell(column);
    if (cell.isEmpty() || cell.get().getType() == CellType.EMPTY) {
      return null;
    }
    if (cell.get().getType() == CellType.NUMBER) {
      return cell.get().asNumber();
    }
    String raw = cell.get().getRawValue();
    if (cell.get().getType() == CellType.FORMULA
        && raw != null
        && raw.matches("-?\\d+(\\.\\d+)?")) {
      return new BigDecimal(raw);
    }
    return DecimalInput.parse(cell.get().getText(), label);
  }

  private static String text(Row row, Integer column) {
    if (column == null) {
      return null;
    }
    return row.getOptionalCell(column)
        .filter(cell -> cell.getType() != CellType.EMPTY)
        .map(
            cell ->
                cell.getType() == CellType.NUMBER
                    ? cell.asNumber().toPlainString()
                    : cell.getText())
        .map(String::strip)
        .filter(text -> !text.isEmpty())
        .orElse(null);
  }

  /** Collapses repeated spaces, which spreadsheets accumulate. */
  private static String clean(String text) {
    return text.strip().replaceAll("\\s+", " ");
  }

  private static String normalize(String text) {
    String noAccents = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    return noAccents.strip().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
  }
}
