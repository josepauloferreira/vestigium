package io.github.josepauloferreira.vestigium.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import io.github.josepauloferreira.vestigium.application.foreman.ForemanService;
import io.github.josepauloferreira.vestigium.application.movement.StockQueries;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import io.github.josepauloferreira.vestigium.infrastructure.web.importing.Xlsx;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class OperatorScreensTest {
  private static final RequestPostProcessor OPERATOR = user("operador").roles("OPERATOR");
  private static final RequestPostProcessor VIEWER = user("consulta").roles("VIEWER");

  @Autowired private WebApplicationContext context;
  @Autowired private StockQueries queries;
  @Autowired private ForemanService foremen;
  @Autowired private io.github.josepauloferreira.vestigium.application.movement.StockService stock;

  private MockMvc mvc;
  private String itemName;
  private UUID foremanId;

  @BeforeEach
  void setUp() throws Exception {
    mvc =
        MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    itemName = "Luva teste " + UUID.randomUUID().toString().substring(0, 8);
    foremanId = foremen.create("Maria").id().value();
    mvc.perform(
            post("/itens")
                .with(OPERATOR)
                .with(csrf())
                .param("name", itemName)
                .param("unit", "PAIR"))
        .andExpect(status().is3xxRedirection());
  }

  @Test
  void visitorsMustLogInButHealthStaysOpen() throws Exception {
    mvc.perform(get("/itens")).andExpect(redirectedUrl("/login"));
    mvc.perform(get("/actuator/env").with(OPERATOR)).andExpect(status().isNotFound());
    mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    mvc.perform(get("/login"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Entrar")));
  }

  @Test
  void configuredUsersCanLogIn() throws Exception {
    mvc.perform(formLogin().user("operador").password("operador-test-pass"))
        .andExpect(authenticated().withRoles("OPERATOR"))
        .andExpect(redirectedUrl("/"));
    mvc.perform(formLogin().user("consulta").password("errada-123"))
        .andExpect(redirectedUrl("/login?error"));
  }

  @Test
  void viewerSeesStockButCannotRecord() throws Exception {
    mvc.perform(get("/itens").with(VIEWER))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(itemName)))
        .andExpect(content().string(not(containsString("Lançar"))));
    mvc.perform(get("/movimentos/novo").with(VIEWER)).andExpect(status().isForbidden());
    mvc.perform(record("ENTRY", "5").with(VIEWER)).andExpect(status().isForbidden());
    mvc.perform(post("/itens").with(VIEWER).with(csrf()).param("name", "x").param("unit", "KG"))
        .andExpect(status().isForbidden());
  }

  @Test
  void eachRoleLandsOnItsHomeScreen() throws Exception {
    mvc.perform(get("/").with(OPERATOR)).andExpect(redirectedUrl("/movimentos/novo"));
    mvc.perform(get("/").with(VIEWER)).andExpect(redirectedUrl("/inicio"));
  }

  @Test
  void writesNeedTheCsrfToken() throws Exception {
    mvc.perform(post("/itens").with(OPERATOR).param("name", "Sem token").param("unit", "KG"))
        .andExpect(status().isForbidden());
  }

  @Test
  void operatorRecordsAnEntryAndAnExitWithCommaDecimals() throws Exception {
    mvc.perform(record("ENTRY", "10").param("lines[0].unitPrice", "12,90"))
        .andExpect(redirectedUrl("/movimentos/novo?type=ENTRY"))
        .andExpect(flash().attribute("message", "Entrada registrada · 1 item"));
    mvc.perform(record("EXIT", "2,5").param("foremanId", foremanId.toString()))
        .andExpect(redirectedUrl("/movimentos/novo?type=EXIT"));

    assertThat(balance()).isEqualByComparingTo("7.5");
    mvc.perform(get("/itens/" + itemId().value()).with(OPERATOR))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(">7,5</span>")))
        .andExpect(content().string(containsString("Maria")))
        .andExpect(content().string(containsString("R$ 12,90")));
  }

  @Test
  void shortExitOffersAnAdjustmentInstead() throws Exception {
    mvc.perform(record("ENTRY", "3")).andExpect(status().is3xxRedirection());

    mvc.perform(record("EXIT", "5").param("foremanId", foremanId.toString()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Saldo insuficiente")))
        .andExpect(content().string(containsString("faltam <span class=\"tnum\">2</span>")))
        .andExpect(content().string(containsString("type=ADJUSTMENT")));
    assertThat(balance()).isEqualByComparingTo("3");

    mvc.perform(
            record("ADJUSTMENT", "2")
                .param("reason", "PHYSICAL_COUNT")
                .param("lines[0].direction", "+"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(record("EXIT", "5").param("foremanId", foremanId.toString()))
        .andExpect(status().is3xxRedirection());
    assertThat(balance()).isEqualByComparingTo("0");
  }

  @Test
  void typingMistakesComeBackAsMessages() throws Exception {
    mvc.perform(record("ENTRY", "1.5"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("use vírgula para decimais")));
    mvc.perform(record("ENTRY", "1").param("lines[0].item", "não existe"))
        .andExpect(content().string(containsString("item não encontrado")));
    mvc.perform(record("EXIT", "1"))
        .andExpect(content().string(containsString("Encarregado é obrigatório")));
    assertThat(balance()).isEqualByComparingTo("0");
  }

  @Test
  void reversalFromTheHistoryPage() throws Exception {
    mvc.perform(record("ENTRY", "50")).andExpect(status().is3xxRedirection());
    var entry = queries.history(itemId()).getFirst();

    mvc.perform(
            post("/movimentos/" + entry.movementId().value() + "/estorno")
                .with(OPERATOR)
                .with(csrf())
                .param("itemId", itemId().value().toString())
                .param("note", "digitei errado"))
        .andExpect(redirectedUrl("/itens/" + itemId().value()))
        .andExpect(flash().attribute("message", "Movimento estornado"));

    assertThat(balance()).isEqualByComparingTo("0");
    assertThat(queries.history(itemId()))
        .extracting(StockQueries.HistoryEntry::type)
        .containsExactly(MovementType.ENTRY, MovementType.REVERSAL);
  }

  @Test
  void operatorSetsMinimumsAndTheItemShowsUpForRestock() throws Exception {
    mvc.perform(record("ENTRY", "3")).andExpect(status().is3xxRedirection());

    mvc.perform(
            post("/itens/" + itemId().value() + "/minimo")
                .with(OPERATOR)
                .with(csrf())
                .param("minimo", "1.5"))
        .andExpect(redirectedUrl("/itens/" + itemId().value()))
        .andExpect(flash().attribute("minimumError", containsString("use vírgula")));
    mvc.perform(
            post("/itens/" + itemId().value() + "/minimo")
                .with(OPERATOR)
                .with(csrf())
                .param("minimo", "3"))
        .andExpect(flash().attribute("message", "Estoque mínimo: 3\u00a0pares"));

    mvc.perform(get("/itens?repor=true").with(VIEWER))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(itemName)));
    mvc.perform(get("/itens/" + itemId().value()).with(VIEWER))
        .andExpect(content().string(containsString("Alterações do cadastro")))
        .andExpect(content().string(containsString("sem mínimo")))
        .andExpect(content().string(containsString("operador")))
        .andExpect(content().string(not(containsString("minimum-form"))));
    mvc.perform(get("/inicio").with(VIEWER))
        .andExpect(content().string(containsString("Para repor")));

    String field = "minimo_" + itemId().value();
    mvc.perform(get("/itens/minimos").with(OPERATOR).param("q", itemName))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(field)));
    mvc.perform(
            post("/itens/minimos")
                .with(OPERATOR)
                .with(csrf())
                .param("q", itemName)
                .param(field, "x"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(itemName + ": número inválido")))
        .andExpect(content().string(containsString("aria-invalid=\"true\"")));
    mvc.perform(
            post("/itens/minimos")
                .with(OPERATOR)
                .with(csrf())
                .param("q", itemName)
                .param(field, "2"))
        .andExpect(flash().attribute("message", "1 mínimo salvo"));
    assertThat(queries.itemByName(itemName).orElseThrow().minimumStock()).isEqualByComparingTo("2");
    assertThat(queries.itemByName(itemName).orElseThrow().needsRestock()).isFalse();

    mvc.perform(get("/itens/minimos").with(VIEWER)).andExpect(status().isForbidden());
    mvc.perform(
            post("/itens/" + itemId().value() + "/minimo")
                .with(VIEWER)
                .with(csrf())
                .param("minimo", "9"))
        .andExpect(status().isForbidden());
  }

  @Test
  void reportsShowTheMonthForBothRolesAndDownloadAsExcel() throws Exception {
    mvc.perform(record("ENTRY", "10").param("lines[0].unitPrice", "4,00"))
        .andExpect(status().is3xxRedirection());
    mvc.perform(record("EXIT", "3").param("foremanId", foremanId.toString()))
        .andExpect(status().is3xxRedirection());

    // record() dates movements on 2026-12-01; a fixed range keeps the test independent of today.
    mvc.perform(
            get("/relatorios")
                .param("periodo", "intervalo")
                .param("de", "2026-12-01")
                .param("ate", "2026-12-31")
                .with(VIEWER))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Consumo por item")))
        .andExpect(content().string(containsString(itemName)))
        .andExpect(content().string(containsString("Maria")))
        .andExpect(content().string(containsString("Curva ABC do gasto")));
    for (String period : new String[] {"mes-anterior", "30d", "90d", "ano"}) {
      mvc.perform(get("/relatorios").param("periodo", period).with(OPERATOR))
          .andExpect(status().isOk());
    }
    mvc.perform(
            get("/relatorios")
                .param("periodo", "intervalo")
                .param("de", "x")
                .param("ate", "2026-12-01")
                .with(OPERATOR))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Data de início inválida")));

    byte[] xlsx =
        mvc.perform(
                get("/relatorios.xlsx")
                    .param("periodo", "intervalo")
                    .param("de", "2026-12-01")
                    .param("ate", "2026-12-31")
                    .with(VIEWER))
            .andExpect(status().isOk())
            .andExpect(
                org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                    .string("Content-Disposition", containsString(".xlsx")))
            .andReturn()
            .getResponse()
            .getContentAsByteArray();
    try (var workbook =
        new org.dhatim.fastexcel.reader.ReadableWorkbook(new java.io.ByteArrayInputStream(xlsx))) {
      assertThat(workbook.getSheets().map(org.dhatim.fastexcel.reader.Sheet::getName))
          .containsExactly(
              "Resumo",
              "Itens",
              "Encarregados",
              "Categorias",
              "Curva ABC",
              "Ajustes",
              "Estoque parado");
      var items = workbook.getSheets().toList().get(1).read();
      var row =
          items.stream().filter(r -> itemName.equals(r.getCellText(0))).findFirst().orElseThrow();
      assertThat(row.getCellAsNumber(3)).contains(java.math.BigDecimal.ONE);
      assertThat(row.getCellAsNumber(14).orElseThrow()).isEqualByComparingTo("12");
    }
  }

  @Test
  void operatorCountsBlindAndTheResultIsAudited() throws Exception {
    mvc.perform(record("ENTRY", "10")).andExpect(status().is3xxRedirection());
    String field = "contado_" + itemId().value();

    mvc.perform(get("/contagem").with(OPERATOR).param("quantos", "20"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Registrar contagem")));
    mvc.perform(post("/contagem").with(OPERATOR).with(csrf()).param(field, "1.5"))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("use vírgula")))
        .andExpect(content().string(containsString("aria-invalid=\"true\"")));
    var result =
        mvc.perform(
                post("/contagem").with(OPERATOR).with(csrf()).param(field, "7").param("note", "B"))
            .andExpect(status().is3xxRedirection())
            .andExpect(
                flash().attribute("message", "Contagem registrada: 1 diferença virou ajuste"))
            .andReturn();
    assertThat(balance()).isEqualByComparingTo("7");
    String location = result.getResponse().getRedirectedUrl();

    mvc.perform(get(location).with(VIEWER))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString(itemName)))
        .andExpect(content().string(containsString("Ver ajuste")));
    mvc.perform(get("/contagem").with(VIEWER))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("Registrar contagem"))))
        .andExpect(content().string(containsString("Contagens anteriores")));
    mvc.perform(get("/itens/" + itemId().value()).with(VIEWER))
        .andExpect(content().string(containsString("diferença −3")));
    mvc.perform(post("/contagem").with(VIEWER).with(csrf()).param(field, "7"))
        .andExpect(status().isForbidden());
    mvc.perform(get("/contagem/" + UUID.randomUUID()).with(VIEWER))
        .andExpect(status().isNotFound());
  }

  @Test
  void minimumsTableSuggestsFromNinetyDaysOfUse() throws Exception {
    var now = java.time.Instant.now();
    var opening = now.minus(java.time.Duration.ofDays(200));
    var used = now.minus(java.time.Duration.ofDays(10));
    stock.record(
        io.github.josepauloferreira.vestigium.domain.movement.Movement.initialStock(
            io.github.josepauloferreira.vestigium.domain.movement.Movement.Line.of(
                itemId(), new BigDecimal("100")),
            opening,
            opening,
            null));
    stock.record(
        io.github.josepauloferreira.vestigium.domain.movement.Movement.exit(
            new io.github.josepauloferreira.vestigium.domain.foreman.ForemanId(foremanId),
            java.util.List.of(
                io.github.josepauloferreira.vestigium.domain.movement.Movement.Line.of(
                    itemId(), new BigDecimal("9"))),
            used,
            used,
            null));

    // 9 used in 90 days = 0.1 per day: 3 for 30 days of cover, 5 for 45 (4.5 rounded up).
    mvc.perform(get("/itens/minimos").param("q", itemName).with(OPERATOR))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("data-suggested=\"3\"")));
    mvc.perform(get("/itens/minimos").param("q", itemName).param("cobertura", "45").with(OPERATOR))
        .andExpect(content().string(containsString("data-suggested=\"5\"")));
    mvc.perform(get("/itens/" + itemId().value()).with(OPERATOR))
        .andExpect(content().string(containsString("sugerido 3 para 30 dias de uso")));
  }

  @Test
  void importPreviewThenConfirm() throws Exception {
    String boots = "BOTA IMPORTADA " + UUID.randomUUID().toString().substring(0, 8);
    byte[] xlsx =
        Xlsx.of(
            "LISTA DE ESTOQUE",
            new Object[] {"ID de estoque", "Nome", "Descrição", "Quantidade em estoque", "Medida"},
            new Object[] {"BOTA", "BOTA", boots, 12, "UNIDADES"});
    var file = new MockMultipartFile("file", "ESTOQUE.xlsx", "application/octet-stream", xlsx);
    var session = new MockHttpSession();

    mvc.perform(
            multipart("/importar")
                .file(file)
                .param("occurredAt", "2026-12-08T08:00")
                .session(session)
                .with(OPERATOR)
                .with(csrf()))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Item novo")))
        .andExpect(content().string(containsString("Confirmar importação")));
    assertThat(queries.itemByName(boots)).isEmpty();

    mvc.perform(post("/importar/confirmar").session(session).with(OPERATOR).with(csrf()))
        .andExpect(redirectedUrl("/itens"))
        .andExpect(
            flash()
                .attribute(
                    "message",
                    "Importação concluída: 1 itens novos e 0 já cadastrados receberam estoque inicial."));
    assertThat(queries.itemByName(boots).orElseThrow().balance()).isEqualByComparingTo("12");
    mvc.perform(get("/importar").with(VIEWER)).andExpect(status().isForbidden());
  }

  @Test
  void everyPageRenders() throws Exception {
    for (String page :
        new String[] {
          "/itens",
          "/itens?q=luva",
          "/itens/novo",
          "/encarregados",
          "/movimentos/novo",
          "/importar",
          "/movimentos/novo?type=ADJUSTMENT&item=x&quantity=2&direction=%2B",
          "/itens/" + itemId().value(),
          "/itens?categoria=x&zerados=true",
          "/itens?repor=true",
          "/itens/minimos",
          "/itens/minimos?categoria=x",
          "/itens/minimos?cobertura=45",
          "/itens/minimos?cobertura=7",
          "/inicio",
          "/relatorios",
          "/relatorios?todos=true",
          "/contagem",
          "/contagem?quantos=5",
          "/contagem?categoria=EPI",
          "/movimentos",
          "/movimentos?tipo=EXIT&de=2026-01-01&ate=2026-12-31&pagina=1",
          "/encarregados/" + foremanId
        }) {
      mvc.perform(get(page).with(OPERATOR)).andExpect(status().isOk());
    }
    mvc.perform(record("ENTRY", "5")).andExpect(status().is3xxRedirection());
    var movement = queries.history(itemId()).getFirst().movementId().value();
    mvc.perform(get("/movimentos/" + movement).with(OPERATOR))
        .andExpect(status().isOk())
        .andExpect(content().string(containsString("Estornar movimento")));
    mvc.perform(get("/movimentos/" + movement).with(VIEWER))
        .andExpect(status().isOk())
        .andExpect(content().string(not(containsString("Estornar movimento"))));
    mvc.perform(get("/inicio").with(VIEWER)).andExpect(status().isOk());
    mvc.perform(get("/movimentos/" + UUID.randomUUID()).with(OPERATOR))
        .andExpect(status().isNotFound());
    mvc.perform(get("/itens/" + UUID.randomUUID()).with(OPERATOR)).andExpect(status().isNotFound());
  }

  private MockHttpServletRequestBuilder record(String type, String quantity) {
    return post("/movimentos")
        .with(OPERATOR)
        .with(csrf())
        .param("type", type)
        .param("occurredAt", "2026-12-01T08:00")
        .param("lines[0].item", itemName)
        .param("lines[0].quantity", quantity);
  }

  private ItemId itemId() {
    return queries.itemByName(itemName).orElseThrow().id();
  }

  private BigDecimal balance() {
    return queries.itemByName(itemName).orElseThrow().balance();
  }
}
