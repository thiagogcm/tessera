package dev.nthings.site.lab.otlp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.otlp4j.model.Span;
import dev.nthings.otlp4j.model.TraceId;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.tessera.visualization.TimeSeries.Sample;
import java.time.Duration;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/// The gateway of the bench on a JVM, where its threads are real.
@DisplayName("Station")
@Timeout(value = 30, unit = TimeUnit.SECONDS)
class StationTest {
  private static final Duration SOON = Duration.ofSeconds(10);

  private final Shop shop = new Shop(new Random(3), () -> 1_800_000_000_000_000_000L);
  private final Station station = new Station(Duration.ZERO);

  @BeforeEach
  void open() {
    station.open(new Settings(true, true, 0));
  }

  @AfterEach
  void close() {
    // A gateway waits at its shutdown for a backend that is down.
    station.backend().set(Backend.Mode.UP);
    station.close();
  }

  private TraceId send(Shop.Event event) throws InterruptedException {
    TracesData trace = shop.trace(event);
    station.send(trace);
    return Journey.id(trace);
  }

  private Journey journey(TraceId id) {
    var journey = station.journey(id);
    assertThat(journey).isNotNull();
    return journey;
  }

  @Test
  void aFilteredCheckoutCannotBeReplacedByASlowerTraceAfterEviction() throws InterruptedException {
    long now = 1_800_000_000;
    var slow = send(Shop.Event.SLOW);
    var pending = journey(slow);
    assertThat(pending.received()).isNull();
    send(Shop.Event.PROBE);
    var declined = send(Shop.Event.DECLINED);
    send(Shop.Event.ORDER);
    station.flush(SOON);
    var first = station.checkouts(now).series();
    var report = first.samples().getFirst().value();
    assertThat(report.requests()).isEqualTo(3);
    assertThat(report.errors()).isOne();
    assertThat(report.peakMillis()).isGreaterThan(report.meanMillis());
    assertThat(report.latency().percentile(50).orElseThrow()).isLessThan(1000);
    assertThat(report.latency().percentile(95)).hasValue(journey(slow).duration().toMillis());
    assertThat(report.slowest().id()).isEqualTo(slow);
    var failures = new CheckoutHistory.Filter("payment", "error", Optional.empty());
    var matches = failures.apply(first).samples().getFirst().value();
    assertThat(matches.requests()).isOne();
    assertThat(matches.slowest().id()).isEqualTo(declined);
    assertThat(matches.latency().percentile(95)).hasValue(journey(declined).duration().toMillis());
    var locks =
        new CheckoutHistory.Filter(
            "stock", "success", Optional.of(CheckoutHistory.BANDS.bandOf(1000)));
    assertThat(locks.apply(first).samples().getFirst().value().orders())
        .extracting(CheckoutHistory.Order::id)
        .containsExactly(slow);
    station.freeze(now);
    assertThat(station.frozen(declined).received()).isNotNull();
    for (int i = 0; i < 200; i++) {
      send(Shop.Event.ORDER);
    }
    assertThat(station.journey(slow)).isNull();
    var later = station.checkouts(now + 59).series();
    assertThat(later.samples()).hasSize(1);
    var retained = later.samples().getFirst().value();
    assertThat(retained.requests()).isEqualTo(203);
    assertThat(retained.errors()).isOne();
    assertThat(retained.latency().percentile(95).orElseThrow()).isLessThan(1000);
    assertThat(retained.slowest().id()).isEqualTo(slow);
    assertThat(failures.apply(later).samples().getFirst().value().orders())
        .extracting(CheckoutHistory.Order::id)
        .containsExactly(declined);
    station.inspect(station.frozen(declined));
    station.resume();
    station.freeze(now + 59);
    assertThat(station.frozen(declined)).isNull();
    assertThat(station.inspected().id()).isEqualTo(declined);
    assertThat(station.frozen(slow).received()).isNotNull();
    assertThat(pending.received()).isNull();
    assertThat(station.checkouts(now + 60).series().samples()).isEmpty();
    station.resume();
    station.freeze(now + 60);
    assertThat(station.frozen(slow)).isNull();
    assertThat(first.samples().getFirst().value().requests()).isEqualTo(3);
  }

  @Test
  void keepsTheOriginalTimeAndIdentityOfAPreviousOnlyFailure() throws InterruptedException {
    long start = 1_800_000_000;
    var declined = send(Shop.Event.DECLINED);
    send(Shop.Event.SLOW);
    var next = new Shop(new Random(4), () -> TimeUnit.SECONDS.toNanos(start + 15));
    station.send(next.trace(Shop.Event.ORDER));
    var view = station.checkouts(start + 29).view();
    view.navigate(view.viewport().brush(start + 15, start + 29));

    var plots =
        new CheckoutPlots(view, new CheckoutHistory.Filter("payment", "error", Optional.empty()));
    assertThat(plots.peak).isEmpty();
    var reading = plots.readings.at(start + 15).orElseThrow().value();
    assertThat(reading.current()).isEmpty();
    var previous = reading.reference().orElseThrow();
    assertThat(previous.time()).isEqualTo(start);
    assertThat(previous.value().orders())
        .extracting(CheckoutHistory.Order::id)
        .containsExactly(declined);
    var pin = new Sample<>(previous.time(), previous.value().slowest());
    assertThat(plots.position(pin)).contains(start + 15);
    view.navigate(view.viewport().reset());
    assertThat(new CheckoutPlots(view, plots.filter).position(pin)).contains(start);
    var later = station.checkouts(start + 60).view();
    assertThat(new CheckoutPlots(later, CheckoutHistory.Filter.ALL).position(pin)).isEmpty();
  }

  @Test
  void followsEveryTraceToItsEnd() throws InterruptedException {
    var order = send(Shop.Event.ORDER);
    var probe = send(Shop.Event.PROBE);
    var slow = send(Shop.Event.SLOW);
    var declined = send(Shop.Event.DECLINED);
    assertThat(journey(order).state()).isEqualTo(Journey.State.HELD);
    station.flush(SOON);

    assertThat(journey(probe).state()).isEqualTo(Journey.State.FILTERED);
    assertThat(journey(order).state()).isEqualTo(Journey.State.DROPPED);
    assertThat(journey(slow).state()).isEqualTo(Journey.State.DELIVERED);
    assertThat(journey(slow).rule()).isEqualTo(Settings.SLOW_RULE);
    assertThat(journey(declined).rule()).isEqualTo(Settings.ERRORS_RULE);

    var counts = station.counts();
    assertThat(counts.sent()).isEqualTo(4);
    assertThat(counts.filtered()).isEqualTo(1);
    assertThat(counts.kept()).isEqualTo(2);
    assertThat(counts.dropped()).isEqualTo(1);
    assertThat(counts.delivered()).isEqualTo(2);
    assertThat(counts.queuedBytes()).isZero();
  }

  @Test
  void finishesAnInspectedTraceAfterItLeavesBothHistories() throws InterruptedException {
    long now = 1_800_000_000;
    station.backend().set(Backend.Mode.DELAY_PAYMENT);
    var declined = send(Shop.Event.DECLINED);
    station.freeze(now);
    await(() -> station.frozen(declined).state() == Journey.State.PARTIAL);
    var first = station.frozen(declined);
    assertThat(first.received().spans())
        .extracting(span -> Journey.service(first.received(), span))
        .containsExactlyInAnyOrder("checkout", "checkout", "checkout", "stock", "stock");
    assertThat(station.counts().delivered()).isZero();
    station.inspect(first);
    // A slower checkout wins the retired second. The inspector alone retains the decline.
    var slow = send(Shop.Event.SLOW);
    for (int i = 0; i < 200; i++) send(Shop.Event.PROBE);
    station.resume();
    station.freeze(now);
    assertThat(station.frozen(declined)).isNull();
    assertThat(station.journey(declined)).isNull();

    station.backend().set(Backend.Mode.UP);
    station.flush(SOON);
    var completed = station.inspected();
    assertThat(completed.id()).isEqualTo(declined);
    assertThat(completed.requests()).hasSize(2).doesNotHaveDuplicates();
    assertThat(completed.received().spans())
        .extracting(Span::spanId)
        .containsExactlyInAnyOrderElementsOf(
            first.sent().spans().stream().map(Span::spanId).toList());
    assertThat(station.frozen(slow).state()).isEqualTo(Journey.State.DELIVERED);
    assertThat(station.counts().delivered()).isEqualTo(2);
  }

  @Test
  void deliversTheSameSpansWithoutTheUser() throws InterruptedException {
    var declined = send(Shop.Event.DECLINED);
    station.flush(SOON);
    var journey = journey(declined);
    var received = journey.received();
    assertThat(received).isNotNull();
    assertThat(received.spanCount()).isEqualTo(journey.sent().spanCount());
    assertThat(journey.root().attributes().getString(Shop.USER)).contains("@");
    assertThat(received.spans())
        .filteredOn(span -> span.attributes().contains(Shop.USER))
        .hasSize(2)
        .allSatisfy(span -> assertThat(span.attributes().getString(Shop.USER)).isEqualTo("***"));
  }

  @Test
  void countsSpansThatAreNotSampled() throws InterruptedException {
    for (var i = 0; i < 5; i++) {
      send(Shop.Event.ORDER);
    }
    send(Shop.Event.DECLINED);
    station.flush(SOON);
    assertThat(station.operations())
        .extracting(Rates.Operation::name, Rates.Operation::calls, Rates.Operation::errors)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("POST /checkout", 6L, 1L),
            org.assertj.core.groups.Tuple.tuple("POST /charge", 6L, 1L),
            org.assertj.core.groups.Tuple.tuple("POST /reserve", 6L, 0L));
  }

  @Test
  void losesNothingWhileTheBackendIsDown() throws InterruptedException {
    station.backend().set(Backend.Mode.DOWN);
    var declined = send(Shop.Event.DECLINED);
    // The next gateway takes over while the first one still holds the trace.
    station.open(new Settings(true, false, 0));
    var slow = send(Shop.Event.SLOW);
    await(() -> station.counts().refusals() > 0 && station.counts().queuedBytes() > 0);
    assertThat(journey(declined).state()).isEqualTo(Journey.State.QUEUED);

    station.backend().set(Backend.Mode.UP);
    await(() -> journey(declined).state() == Journey.State.DELIVERED);
    station.flush(SOON);
    assertThat(journey(slow).state()).isEqualTo(Journey.State.DROPPED);
    assertThat(station.counts().queuedBytes()).isZero();
  }

  @Test
  void deliversMoreThanTheQueueHolds() throws InterruptedException {
    station.open(new Settings(true, true, 100));
    station.backend().set(Backend.Mode.DOWN);
    var traces = 1_000;
    for (var i = 0; i < traces; i++) {
      send(Shop.Event.ORDER);
    }
    await(() -> station.counts().kept() == traces && station.counts().queuedBytes() > 0);
    // All of them are several times as much as the queue holds, so the others wait in the sampler.
    assertThat(station.counts().queuedBytes()).isLessThanOrEqualTo(Backend.CAPACITY);

    station.backend().set(Backend.Mode.UP);
    await(() ->
        station.counts().delivered() == traces
            && station.latest(traces).stream()
                .allMatch(journey -> journey.state() == Journey.State.DELIVERED));
    assertThat(station.latest(traces))
        .allSatisfy(journey -> {
          assertThat(journey.received()).isNotNull();
          assertThat(journey.received().spans())
              .extracting(Span::spanId)
              .containsExactlyInAnyOrderElementsOf(
                  journey.sent().spans().stream().map(Span::spanId).toList());
        });
    // The queue divided a batch between two services of the same trace.
    assertThat(station.latest(traces)).anyMatch(journey -> journey.requests().size() > 1);
  }

  private static void await(java.util.function.BooleanSupplier condition)
      throws InterruptedException {
    while (!condition.getAsBoolean()) {
      Thread.sleep(20);
    }
  }
}
