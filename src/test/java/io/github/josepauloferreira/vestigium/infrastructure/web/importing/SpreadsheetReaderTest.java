package io.github.josepauloferreira.vestigium.infrastructure.web.importing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.github.josepauloferreira.vestigium.application.importing.InitialStockImport.Row;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SpreadsheetReaderTest {

  @Test
  void readsTheWarehouseLayoutPreferringDescriptionAsTheName() throws IOException {
    byte[] file =
        Xlsx.of(
            "LISTA DE ESTOQUE",
            new Object[] {
              "ID de estoque", "Nome", "Descrição", "Quantidade em estoque", "Medida", "OBS"
            },
            new Object[] {"BOTA", "BOTA 35", "BOTA DE BORRACHA  Nº 35 ", 12, "UNIDADE"},
            new Object[] {"OLEO", "2 TEMPO", "OLEO 2 TEMPO", 3.5, "LITROS"},
            new Object[] {},
            new Object[] {"EPI", "MACACÃO", "MACACÃO APL", 15, "CONJUNTO"},
            new Object[] {"DIVERSOS", "CABO", "CABO DE AÇO", 0, "metros"},
            new Object[] {"DIVERSOS", "LUVA", "LUVA VAQUETA", "1,5", "Pares"});

    var result = SpreadsheetReader.read(new ByteArrayInputStream(file), "");

    assertThat(result.sheet()).isEqualTo("LISTA DE ESTOQUE");
    assertThat(result.rows())
        .extracting(Row::line, Row::name, Row::unit, Row::category, Row::error)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(
                2, "BOTA DE BORRACHA Nº 35", PhysicalUnit.UNIT, "BOTA", null),
            org.assertj.core.groups.Tuple.tuple(
                3, "OLEO 2 TEMPO", PhysicalUnit.LITRE, "OLEO", null),
            org.assertj.core.groups.Tuple.tuple(5, "MACACÃO APL", PhysicalUnit.UNIT, "EPI", null),
            org.assertj.core.groups.Tuple.tuple(
                6, "CABO DE AÇO", PhysicalUnit.METRE, "DIVERSOS", null),
            org.assertj.core.groups.Tuple.tuple(
                7, "LUVA VAQUETA", PhysicalUnit.PAIR, "DIVERSOS", null));
    assertThat(result.rows())
        .extracting(Row::quantity)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(
            new BigDecimal("12"),
            new BigDecimal("3.5"),
            new BigDecimal("15"),
            BigDecimal.ZERO,
            new BigDecimal("1.5"));
  }

  @Test
  void findsTheHeaderBelowTitlesAndReadsTheChosenSheet() throws IOException {
    byte[] file =
        Xlsx.sheets(
            new Object[][][] {
              {{"outra"}},
              {
                {null, "ESTOQUE DE BAIXO"},
                {null, "ATUALIZAÇÃO", 46364},
                {null, "Item", "Unidade", "Quantidade", "Preço unitário"},
                {null, "REFLETOR", "UN", 29, 35.9}
              }
            },
            "Primeira",
            "Baixo");

    var result = SpreadsheetReader.read(new ByteArrayInputStream(file), " baixo ");

    assertThat(result.sheets()).containsExactly("Primeira", "Baixo");
    assertThat(result.rows())
        .singleElement()
        .satisfies(
            row -> {
              assertThat(row.name()).isEqualTo("REFLETOR");
              assertThat(row.unitPrice()).isEqualByComparingTo("35.9");
            });
  }

  @Test
  void rowProblemsAreReportedPerRow() throws IOException {
    byte[] file =
        Xlsx.of(
            "S",
            new Object[] {"Item", "Unidade", "Quantidade"},
            new Object[] {"CAIXA", "CAIXA", 2},
            new Object[] {"TINTA", "LITROS", "36 L"},
            new Object[] {null, "UNIDADE", 1});

    var rows = SpreadsheetReader.read(new ByteArrayInputStream(file), null).rows();

    assertThat(rows)
        .extracting(Row::error)
        .containsExactly(
            "Unidade desconhecida: CAIXA",
            "Quantidade: número inválido \"36 L\"",
            "Nome do item em branco");
  }

  @Test
  void explainsUnreadableFilesAndMissingColumns() {
    assertThatIllegalArgumentException()
        .isThrownBy(
            () -> SpreadsheetReader.read(new ByteArrayInputStream("not xlsx".getBytes()), null))
        .withMessageContaining(".xlsx");
    byte[] noHeader = Xlsx.of("S", new Object[] {"Coisa", "Outra"}, new Object[] {"a", "b"});
    assertThatIllegalArgumentException()
        .isThrownBy(() -> SpreadsheetReader.read(new ByteArrayInputStream(noHeader), null))
        .withMessageStartingWith("Não achei o cabeçalho");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> SpreadsheetReader.read(new ByteArrayInputStream(noHeader), "Nenhuma"))
        .withMessage("Aba não encontrada: Nenhuma");
  }
}
