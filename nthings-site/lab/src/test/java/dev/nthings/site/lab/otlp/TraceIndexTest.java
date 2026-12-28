package dev.nthings.site.lab.otlp;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.otlp4j.model.InstrumentationScope;
import dev.nthings.otlp4j.model.Span;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class TraceIndexTest {
  private static final long EPOCH = 1_800_000_000_000_000_000L;

  @Test
  void followsServiceBoundariesAndKeepsTheFullClockWhenClipped() {
    var sent = new Shop(new Random(3), () -> EPOCH).trace(Shop.Event.ORDER);
    var index = new TraceIndex(sent);
    var rows = index.series.rows();
    assertThat(rows).extracting(item -> item.value().depth()).containsExactly(0, 1, 2, 3, 1, 2, 3);
    assertThat(index.calls)
        .extracting(TraceIndex.Call::edge)
        .containsExactly(
            new TraceIndex.Edge("", "checkout"),
            new TraceIndex.Edge("checkout", "stock"),
            new TraceIndex.Edge("checkout", "payment"));
    var payment = index.series.find(index.calls.getLast().first()).orElseThrow();
    assertThat(index.parent(rows.getLast())).contains(payment);
    var zoom = new TimeWindow(payment.start(), payment.end());
    assertThat(zoom.clip(rows.get(2))).isEmpty();
    assertThat(zoom.clip(rows.getFirst())).contains(new TimeWindow.Mark(0, 1));
    assertThat(index.full.end()).isEqualTo(rows.getFirst().duration());
  }

  @Test
  void preservesNanosecondsAndOrdersRootsBeforeOrphansAndCycles() {
    var first = point(1, 0, 1);
    var index = index(point(4, 5, 3), point(5, 4, 4), point(3, 6, 0), point(2, 1, 2), first, first);
    assertThat(index.duplicates).isOne();
    assertThat(index.series.rows())
        .extracting(item -> item.start())
        .containsExactly(1L, 2L, 0L, 3L, 4L);
    assertThat(index.series.rows())
        .extracting(item -> item.value().depth())
        .containsExactly(0, 1, 0, 0, 1);
    assertThat(index.parent(index.series.rows().get(3))).isEmpty();
    assertThat(index(point(7, 0, 0)).full).isEqualTo(new TimeWindow(0, 1));
  }

  @Test
  void onlyRebuildsTheInspectorWhenItsInputChanges() {
    var sent = new Shop(new Random(2), () -> EPOCH).trace(Shop.Event.ORDER);
    var plot = new TracePlot(new TraceIndex(sent));
    var started = Journey.of(sent);
    var partial =
        started.arrived(
            Shop.traces(
                Map.of("checkout", List.of(sent.spans().getFirst())),
                InstrumentationScope.of("test", "1")),
            1);
    var bytes = plot.inspect(started, true, () -> dev.nthings.tessera.core.Elements.p("pending"));
    assertThat(
            plot.inspect(
                started.in(Journey.State.QUEUED),
                true,
                () -> {
                  throw new AssertionError("unchanged bytes");
                }))
        .isSameAs(bytes);
    var delivered =
        plot.inspect(partial, true, () -> dev.nthings.tessera.core.Elements.p("received"));
    assertThat(delivered).isNotSameAs(bytes);
    assertThat(
            plot.inspect(partial, false, () -> dev.nthings.tessera.core.Elements.p("attributes")))
        .isNotSameAs(delivered);
  }

  private static TraceIndex index(Span... spans) {
    return new TraceIndex(
        Shop.traces(Map.of("app", List.of(spans)), InstrumentationScope.of("test", "1")));
  }

  private static Span point(int id, int parent, long delta) {
    return Span.builder()
        .name("point")
        .traceId("00000000000000000000000000000001")
        .spanId("%016x".formatted(id))
        .parentSpanId(parent == 0 ? "" : "%016x".formatted(parent))
        .kind(Span.Kind.CLIENT)
        .startEpochNanos(EPOCH + delta)
        .endEpochNanos(EPOCH + delta)
        .build();
  }
}
