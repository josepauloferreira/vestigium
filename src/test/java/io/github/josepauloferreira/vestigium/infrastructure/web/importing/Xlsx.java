package io.github.josepauloferreira.vestigium.infrastructure.web.importing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import org.dhatim.fastexcel.Workbook;

/**
 * Builds small .xlsx files for tests: each sheet is rows of cells (String or Number, null = empty).
 */
public final class Xlsx {
  private Xlsx() {}

  public static byte[] of(String sheet, Object[]... rows) {
    return sheets(new Object[][][] {rows}, sheet);
  }

  public static byte[] sheets(Object[][][] sheets, String... names) {
    try (var out = new ByteArrayOutputStream()) {
      var workbook = new Workbook(out, "test", "1.0");
      for (int s = 0; s < names.length; s++) {
        var sheet = workbook.newWorksheet(names[s]);
        for (int r = 0; r < sheets[s].length; r++) {
          for (int c = 0; c < sheets[s][r].length; c++) {
            Object value = sheets[s][r][c];
            if (value instanceof Number number) {
              sheet.value(r, c, number);
            } else if (value != null) {
              sheet.value(r, c, value.toString());
            }
          }
        }
      }
      workbook.finish();
      return out.toByteArray();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
