package io.github.josepauloferreira.vestigium.application.movement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.josepauloferreira.vestigium.PostgresTestConfiguration;
import io.github.josepauloferreira.vestigium.application.foreman.ForemanService;
import io.github.josepauloferreira.vestigium.application.item.DuplicateItemNameException;
import io.github.josepauloferreira.vestigium.application.item.ItemService;
import io.github.josepauloferreira.vestigium.application.shared.BusinessRuleException;
import io.github.josepauloferreira.vestigium.application.shared.NotFoundException;
import io.github.josepauloferreira.vestigium.domain.foreman.ForemanId;
import io.github.josepauloferreira.vestigium.domain.item.ItemId;
import io.github.josepauloferreira.vestigium.domain.item.PhysicalUnit;
import io.github.josepauloferreira.vestigium.domain.movement.AdjustmentReason;
import io.github.josepauloferreira.vestigium.domain.movement.Movement;
import io.github.josepauloferreira.vestigium.domain.movement.Movement.Line;
import io.github.josepauloferreira.vestigium.domain.movement.MovementType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import(PostgresTestConfiguration.class)
class StockServiceTest {
  private static final Instant DAY1 = Instant.parse("2026-11-01T12:00:00Z");
  private static final Instant DAY2 = Instant.parse("2026-11-02T12:00:00Z");
  private static final Instant DAY3 = Instant.parse("2026-11-03T12:00:00Z");

  @Autowired private StockService stock;
  @Autowired private StockQueries queries;
  @Autowired private ItemService items;
  @Autowired private ForemanService foremen;

  private ItemId gloves;
  private ItemId helmet;
  private ForemanId joao;

  @BeforeEach
  void setUp() {
    String suffix = UUID.randomUUID().toString();
    gloves = items.create("Luva " + suffix, PhysicalUnit.PAIR).id();
    helmet = items.create("Capacete " + suffix, PhysicalUnit.UNIT).id();
    joao = foremen.create("João").id();
  }

  @Test
  void balanceIsTheSumOfEveryMovementType() {
    stock.record(Movement.initialStock(Line.of(gloves, num("10")), DAY1, DAY1, null));
    stock.record(Movement.entry(List.of(Line.of(gloves, num("5.5"))), DAY2, DAY2, null));
    stock.record(exit(gloves, "6", DAY2));
    stock.record(Movement.returnOf(joao, List.of(Line.of(gloves, num("1"))), DAY3, DAY3, null));
    stock.record(
        Movement.adjustment(
            AdjustmentReason.DAMAGE_OR_LOSS,
            List.of(Line.of(gloves, num("-0.5"))),
            DAY3,
            DAY3,
            "rasgadas"));

    assertThat(balance(gloves)).isEqualByComparingTo("10");
    assertThat(balance(helmet)).isEqualByComparingTo("0");
  }

  @Test
  void exitBeyondTheBalanceIsRejectedUntilAnAdjustmentRecordsTheDifference() {
    stock.record(Movement.entry(List.of(Line.of(gloves, num("3"))), DAY1, DAY1, null));

    assertThatThrownBy(() -> stock.record(exit(gloves, "5", DAY2)))
        .isInstanceOfSatisfying(
            InsufficientStockException.class,
            e -> {
              assertThat(e.shortages())
                  .singleElement()
                  .satisfies(
                      s -> {
                        assertThat(s.itemId()).isEqualTo(gloves);
                        assertThat(s.balance()).isEqualByComparingTo("3");
                        assertThat(s.balanceAfter()).isEqualByComparingTo("-2");
                      });
            });
    assertThat(balance(gloves)).isEqualByComparingTo("3");

    stock.record(
        Movement.adjustment(
            AdjustmentReason.PHYSICAL_COUNT,
            List.of(Line.of(gloves, num("5"))),
            DAY2,
            DAY2,
            "prateleira tinha 8"));
    stock.record(exit(gloves, "5", DAY2));

    assertThat(balance(gloves)).isEqualByComparingTo("3");
  }

  @Test
  void aMovementWithOneShortItemWritesNothing() {
    stock.record(Movement.entry(List.of(Line.of(gloves, num("10"))), DAY1, DAY1, null));

    assertThatThrownBy(
            () ->
                stock.record(
                    Movement.exit(
                        joao,
                        List.of(Line.of(gloves, num("1")), Line.of(helmet, num("1"))),
                        DAY2,
                        DAY2,
                        null)))
        .isInstanceOf(InsufficientStockException.class);

    assertThat(balance(gloves)).isEqualByComparingTo("10");
    assertThat(queries.history(gloves)).hasSize(1);
  }

  @Test
  void reversalCancelsAMistakeOnceAndKeepsBothInTheHistory() {
    stock.record(Movement.entry(List.of(Line.of(gloves, num("100"))), DAY1, DAY1, null));
    Movement typo = stock.record(exit(gloves, "50", DAY2));

    Movement reversal = stock.reverse(typo.id(), "digitei 50 em vez de 5");
    stock.record(exit(gloves, "5", DAY3));

    assertThat(balance(gloves)).isEqualByComparingTo("95");
    assertThat(queries.history(gloves))
        .extracting(StockQueries.HistoryEntry::type, StockQueries.HistoryEntry::reversed)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(MovementType.ENTRY, false),
            org.assertj.core.groups.Tuple.tuple(MovementType.EXIT, true),
            org.assertj.core.groups.Tuple.tuple(MovementType.EXIT, false),
            org.assertj.core.groups.Tuple.tuple(MovementType.REVERSAL, false));
    assertThatThrownBy(() -> stock.reverse(typo.id(), "de novo"))
        .isInstanceOf(BusinessRuleException.class)
        .hasMessage("Este movimento já foi estornado");
    assertThatThrownBy(() -> stock.reverse(reversal.id(), "x"))
        .hasMessage("Um estorno não pode ser estornado");
  }

  @Test
  void reversingAnEntryThatWasAlreadyConsumedIsRejected() {
    Movement entry =
        stock.record(Movement.entry(List.of(Line.of(gloves, num("10"))), DAY1, DAY1, null));
    stock.record(exit(gloves, "8", DAY2));

    assertThatThrownBy(() -> stock.reverse(entry.id(), "entrada duplicada"))
        .isInstanceOf(InsufficientStockException.class);
  }

  @Test
  void initialStockComesFirstAndOnlyOnce() {
    stock.record(Movement.initialStock(Line.of(gloves, num("4")), DAY2, DAY2, null));

    assertThatThrownBy(
            () -> stock.record(Movement.initialStock(Line.of(gloves, num("4")), DAY2, DAY2, null)))
        .hasMessageStartingWith("Este item já tem estoque inicial");
    assertThatThrownBy(
            () ->
                stock.record(Movement.entry(List.of(Line.of(gloves, num("1"))), DAY1, DAY1, null)))
        .hasMessageStartingWith("Data anterior ao estoque inicial");

    stock.record(Movement.entry(List.of(Line.of(gloves, num("1"))), DAY2, DAY2, null));
    stock.record(Movement.entry(List.of(Line.of(helmet, num("1"))), DAY2, DAY2, null));
    assertThatThrownBy(
            () -> stock.record(Movement.initialStock(Line.of(helmet, num("2")), DAY3, DAY3, null)))
        .hasMessageStartingWith("O estoque inicial precisa ser anterior");
    stock.record(Movement.initialStock(Line.of(helmet, num("2")), DAY2, DAY3, null));

    assertThat(queries.history(helmet).getFirst().type()).isEqualTo(MovementType.INITIAL_STOCK);
    assertThat(balance(helmet)).isEqualByComparingTo("3");
  }

  @Test
  void aReversedInitialStockCanBeReplaced() {
    Movement wrong =
        stock.record(Movement.initialStock(Line.of(gloves, num("40")), DAY1, DAY1, null));
    stock.reverse(wrong.id(), "contagem errada");

    stock.record(Movement.initialStock(Line.of(gloves, num("4")), DAY1, DAY2, null));

    assertThat(balance(gloves)).isEqualByComparingTo("4");
  }

  @Test
  void unknownReferencesAreRejected() {
    assertThatThrownBy(
            () ->
                stock.record(
                    Movement.entry(List.of(Line.of(ItemId.newId(), num("1"))), DAY1, DAY1, null)))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Item não encontrado");
    assertThatThrownBy(
            () ->
                stock.record(
                    Movement.returnOf(
                        ForemanId.newId(), List.of(Line.of(gloves, num("1"))), DAY1, DAY1, null)))
        .isInstanceOf(NotFoundException.class)
        .hasMessage("Encarregado não encontrado");
    assertThatThrownBy(
            () ->
                stock.reverse(
                    new io.github.josepauloferreira.vestigium.domain.movement.MovementId(
                        UUID.randomUUID()),
                    "x"))
        .isInstanceOf(NotFoundException.class);
  }

  @Test
  void historyShowsTheRunningBalanceAndDetails() {
    stock.record(
        Movement.entry(List.of(new Line(gloves, num("10"), num("12.90"))), DAY1, DAY1, "NF 55"));
    stock.record(exit(gloves, "4", DAY2));

    var history = queries.history(gloves);

    assertThat(history)
        .extracting(StockQueries.HistoryEntry::balanceAfter)
        .usingElementComparator(BigDecimal::compareTo)
        .containsExactly(num("10"), num("6"));
    assertThat(history.getFirst().unitPrice()).isEqualByComparingTo("12.90");
    assertThat(history.getFirst().note()).isEqualTo("NF 55");
    assertThat(history.get(1).foremanName()).isEqualTo("João");
    assertThat(history.get(1).delta()).isEqualByComparingTo("-4");
    assertThat(history.get(1).occurredAt()).isEqualTo(DAY2);
  }

  @Test
  void itemSearchIgnoresCaseAndAccentsAndNamesAreUnique() {
    String token = UUID.randomUUID().toString().substring(0, 8);
    var oil = items.create("Óleo hidráulico " + token, PhysicalUnit.LITRE);
    items.create("Graxa " + token, PhysicalUnit.KG);
    stock.record(Movement.entry(List.of(Line.of(oil.id(), num("20"))), DAY1, DAY1, null));

    assertThat(queries.items("oleo HIDRAULICO " + token))
        .singleElement()
        .satisfies(
            found -> {
              assertThat(found.name()).isEqualTo("Óleo hidráulico " + token);
              assertThat(found.unit()).isEqualTo(PhysicalUnit.LITRE);
              assertThat(found.balance()).isEqualByComparingTo("20");
            });
    assertThat(queries.items(token)).hasSize(2);
    assertThat(queries.items("100%_" + token)).isEmpty();
    assertThatThrownBy(
            () ->
                items.create("  óLEO hidráulico " + token.toUpperCase() + " ", PhysicalUnit.LITRE))
        .isInstanceOf(DuplicateItemNameException.class);
  }

  @Test
  void concurrentExitsCannotOverdrawAnItem() throws Exception {
    stock.record(Movement.entry(List.of(Line.of(gloves, num("10"))), DAY1, DAY1, null));
    var start = new CountDownLatch(1);
    Callable<Boolean> withdrawSix =
        () -> {
          start.await();
          try {
            stock.record(exit(gloves, "6", DAY2));
            return true;
          } catch (InsufficientStockException e) {
            return false;
          }
        };

    try (var executor = Executors.newFixedThreadPool(2)) {
      var first = executor.submit(withdrawSix);
      var second = executor.submit(withdrawSix);
      start.countDown();
      assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
    }
    assertThat(balance(gloves)).isEqualByComparingTo("4");
  }

  private Movement exit(ItemId item, String quantity, Instant at) {
    return Movement.exit(joao, List.of(Line.of(item, num(quantity))), at, at, null);
  }

  private BigDecimal balance(ItemId item) {
    return queries.item(item).orElseThrow().balance();
  }

  private static BigDecimal num(String value) {
    return new BigDecimal(value);
  }
}
