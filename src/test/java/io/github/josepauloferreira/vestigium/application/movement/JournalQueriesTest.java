package io.github.josepauloferreira.vestigium.application.movement;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import io.github.josepauloferreira.vestigium.application.foreman.ForemanService;
import io.github.josepauloferreira.vestigium.application.item.ItemService;
import io.github.josepauloferreira.vestigium.application.movement.JournalQueries.Filter;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.Movement.Line;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class JournalQueriesTest {
  private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.SECONDS);

  @Autowired private JournalQueries journal;
  @Autowired private StockService stock;
  @Autowired private ItemService items;
  @Autowired private ForemanService foremen;

  private ItemId gloves;
  private ItemId boots;
  private ForemanId ana;

  @BeforeEach
  void setUp() {
    String tag = UUID.randomUUID().toString().substring(0, 8);
    gloves = items.create("Luva " + tag, PhysicalUnit.PAIR).id();
    boots = items.create("Bota " + tag, PhysicalUnit.PAIR).id();
    ana = foremen.create("Ana " + tag).id();
    stock.record(
        Movement.entry(
            List.of(Line.of(gloves, n("50")), Line.of(boots, n("20"))),
            NOW.minus(10, ChronoUnit.DAYS),
            NOW,
            "NF 1"));
  }

  @Test
  void journalGroupsLinesPerMovementAndFilters() {
    var exit =
        stock.record(
            Movement.exit(
                ana,
                List.of(Line.of(gloves, n("4")), Line.of(boots, n("1"))),
                NOW.minus(2, ChronoUnit.DAYS),
                NOW,
                "obra A"));

    var page = journal.movements(new Filter(null, null, gloves, null, null), 0, 10);

    assertThat(page.rows())
        .extracting(JournalQueries.MovementSummary::type)
        .containsExactly(MovementType.EXIT, MovementType.ENTRY);
    var first = page.rows().getFirst();
    assertThat(first.id()).isEqualTo(exit.id());
    assertThat(first.lineCount()).isEqualTo(2);
    assertThat(first.firstDelta()).isEqualByComparingTo("-4");
    assertThat(first.foremanName()).startsWith("Ana");
    assertThat(
            journal.movements(new Filter(MovementType.EXIT, ana, null, null, null), 0, 10).rows())
        .singleElement()
        .extracting(JournalQueries.MovementSummary::id)
        .isEqualTo(exit.id());
    assertThat(
            journal
                .movements(
                    new Filter(
                        null,
                        null,
                        gloves,
                        NOW.minus(3, ChronoUnit.DAYS),
                        NOW.minus(1, ChronoUnit.DAYS)),
                    0,
                    10)
                .rows())
        .hasSize(1);
  }

  @Test
  void pagesAreBoundedAndKnowWhenMoreExist() {
    for (int i = 0; i < 3; i++) {
      stock.record(
          Movement.exit(
              ana, List.of(Line.of(gloves, n("1"))), NOW.minus(5 - i, ChronoUnit.DAYS), NOW, null));
    }
    var filter = new Filter(null, null, gloves, null, null);

    var first = journal.movements(filter, 0, 3);
    var second = journal.movements(filter, 1, 3);

    assertThat(first.rows()).hasSize(3);
    assertThat(first.hasNext()).isTrue();
    assertThat(second.rows()).hasSize(1);
    assertThat(second.hasNext()).isFalse();
  }

  @Test
  void detailShowsLinesAndTheReversal() {
    var exit =
        stock.record(
            Movement.exit(
                ana, List.of(Line.of(gloves, n("2")), Line.of(boots, n("3"))), NOW, NOW, null));
    var reversal = stock.reverse(exit.id(), "lançado em dobro");

    var detail = journal.movement(exit.id()).orElseThrow();

    assertThat(detail.summary().reversed()).isTrue();
    assertThat(detail.reversedBy()).isEqualTo(reversal.id());
    assertThat(detail.lines())
        .extracting(JournalQueries.DetailLine::itemId)
        .containsExactly(gloves, boots);
    assertThat(journal.movement(reversal.id()).orElseThrow().summary().reverses())
        .isEqualTo(exit.id());
  }

  @Test
  void consumptionCountsOnlyExitsThatStillStand() {
    stock.record(
        Movement.exit(
            ana, List.of(Line.of(gloves, n("6"))), NOW.minus(1, ChronoUnit.DAYS), NOW, null));
    var mistake =
        stock.record(
            Movement.exit(
                ana, List.of(Line.of(gloves, n("30"))), NOW.minus(1, ChronoUnit.DAYS), NOW, null));
    stock.reverse(mistake.id(), "erro");
    stock.record(
        Movement.exit(
            ana,
            List.of(Line.of(boots, n("2"))),
            NOW.minus(40, ChronoUnit.DAYS).plus(31, ChronoUnit.DAYS),
            NOW,
            null));

    var since = NOW.minus(30, ChronoUnit.DAYS);
    var taken = journal.withdrawnBy(ana, since);

    assertThat(taken).extracting(JournalQueries.Consumption::itemId).containsExactly(gloves, boots);
    assertThat(taken.getFirst().quantity()).isEqualByComparingTo("6");
    assertThat(taken.getFirst().withdrawals()).isEqualTo(1);
    var activity = journal.itemActivity(gloves, since);
    assertThat(activity.exits()).isEqualByComparingTo("6");
    assertThat(activity.entries()).isEqualByComparingTo("50");
    assertThat(activity.withdrawals()).isEqualTo(1);
    assertThat(journal.foremen(since))
        .filteredOn(f -> f.id().equals(ana))
        .singleElement()
        .satisfies(f -> assertThat(f.withdrawals()).isEqualTo(2));
  }

  @Test
  void overviewCountsTodayAndLists() {
    var before =
        journal.overview(
            NOW.minus(1, ChronoUnit.HOURS),
            NOW.minus(7, ChronoUnit.DAYS),
            NOW.minus(30, ChronoUnit.DAYS));
    stock.record(Movement.exit(ana, List.of(Line.of(boots, n("1"))), NOW, Instant.now(), null));

    var after =
        journal.overview(
            NOW.minus(1, ChronoUnit.HOURS),
            NOW.minus(7, ChronoUnit.DAYS),
            NOW.minus(30, ChronoUnit.DAYS));

    assertThat(after.items()).isEqualTo(before.items());
    assertThat(after.movementsToday()).isEqualTo(before.movementsToday() + 1);
    assertThat(after.latest()).isNotEmpty();
    assertThat(after.latest().getFirst().type()).isEqualTo(MovementType.EXIT);
  }

  private static BigDecimal n(String value) {
    return new BigDecimal(value);
  }
}
