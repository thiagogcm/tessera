package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.components.connector.SpanMetrics;
import dev.nthings.otlp4j.components.routing.Match;
import dev.nthings.otlp4j.components.routing.ResourceFilter;
import dev.nthings.otlp4j.core.consumer.TelemetryInput;
import dev.nthings.otlp4j.core.result.DeliveryResult;
import dev.nthings.otlp4j.core.signal.Signal;
import dev.nthings.otlp4j.model.Metric.AggregationTemporality;
import dev.nthings.otlp4j.model.MetricsData;
import dev.nthings.otlp4j.model.SignalData;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.otlp4j.service.Gateway;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.TimeSeries;
import java.time.Duration;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.concurrent.TimeUnit;
import org.jspecify.annotations.Nullable;

/// A running gateway, and what happened to every trace sent to it.
///
/// The threads of the gateway report here while the page reads, so both take the lock of this
/// object. Nothing waits while it holds the lock.
final class Station {
  private static final int REMEMBERED = 200;

  /// How long a gateway that was replaced waits for the backend.
  private static final Duration PATIENCE = Duration.ofDays(1);

  /// The parts of the gateway that telemetry leaves for the next one.
  enum Wire {
    SHOP,
    FILTER,
    MASK,
    SAMPLER,
    QUEUE,
    RATES,
    RATES_QUEUE
  }

  /// The numbers on the parts of the gateway.
  record Counts(
      int sent,
      long filtered,
      int masked,
      long held,
      long kept,
      long dropped,
      long queuedBytes,
      long rateQueuedBytes,
      int spans,
      int refusals,
      int delivered) {}

  private record Line(Gateway gateway, TelemetryInput<TracesData> traces) {}

  private final Runnable changed;
  private final Meter meter = new Meter(this::counted);
  private final Backend backend;
  private final Rates rates = new Rates();
  private final RollingSeries<CheckoutHistory> history =
      new RollingSeries<>(60, CheckoutHistory::combine);
  private final RollingSeries<Journey> retired =
      new RollingSeries<>(60, (a, b) -> a.duration().compareTo(b.duration()) >= 0 ? a : b);
  private final SequencedMap<String, Journey> journeys = new LinkedHashMap<>();
  private final Map<Wire, Integer> flows = new EnumMap<>(Wire.class);

  /// The trace that the sampler decides about on this thread.
  private final ThreadLocal<String> deciding = new ThreadLocal<>();

  private @Nullable Line line;
  private int sent;
  private int spans;
  private int masked;
  private int requests;
  private int refusals;
  private int delivered;

  /// `changed` runs after every step, on the thread that made it.
  Station(Duration latency, Runnable changed) {
    this.changed = changed;
    this.backend =
        new Backend(
            new Backend.Listener() {
              @Override
              public void refused(Signal<?> signal) {
                update(() -> {
                  refusals++;
                  flow(signal.equals(Signal.TRACES) ? Wire.QUEUE : Wire.RATES_QUEUE);
                });
              }

              @Override
              public void received(SignalData data) {
                update(() -> receive(data));
              }
            },
            latency);
  }

  Backend backend() {
    return backend;
  }

  // --- The gateway --------------------------------------------------------------------------

  /// Starts a gateway with `settings` and sends the next traces there. The one before delivers what
  /// it holds and then stops, on a thread of its own.
  ///
  /// Call it on the thread that sends.
  void open(Settings settings) {
    var next = line(settings);
    var before = line;
    line = next;
    if (before != null) {
      Thread.startVirtualThread(() -> retire(before.gateway()));
    }
  }

  /// Closes a gateway that gets no more traces. A shutdown gives up what the backend refuses, so
  /// the flush before it waits until the backend is there.
  private static void retire(Gateway gateway) {
    gateway.flush(PATIENCE);
    gateway.close();
  }

  private Line line(Settings settings) {
    var gateway = Gateway.builder().reportMetrics(meter);
    var shop = gateway.input(Signal.TRACES);
    var out = gateway.exporter(backend);
    var rates =
        gateway.connector(
            SpanMetrics.defaults()
                .withInterval(Duration.ofSeconds(1))
                .withTemporality(AggregationTemporality.DELTA));
    gateway
        .traces()
        .from(shop)
        .via(ResourceFilter.drop(Match.resourceAttribute("service.name", Shop.MONITOR)))
        .map(this::mask)
        .via(settings.sampler(trace -> deciding.set(Journey.id(trace))))
        .to(out);
    gateway.traces("rates").from(shop).to(rates);
    gateway.metrics().from(rates).map(this::report).to(out);
    var running = gateway.start();
    return new Line(running, running.input(shop));
  }

  /// Sends a trace and waits until the gateway has taken it.
  void send(TracesData trace) throws InterruptedException {
    if (line == null) {
      throw new IllegalStateException("The gateway is not open");
    }
    var sentTrace = Journey.of(trace);
    var id = sentTrace.id();
    var checkout =
        sentTrace.root().name().equals("POST /checkout")
            ? CheckoutHistory.of(List.of(CheckoutHistory.Order.measure(sentTrace)))
            : null;
    update(() -> {
      sent++;
      spans += trace.spanCount();
      journeys.put(id, sentTrace);
      if (checkout != null) history.add(second(sentTrace), checkout);
      if (journeys.size() > REMEMBERED) {
        var evicted = journeys.pollFirstEntry().getValue();
        if (evicted.root().name().equals("POST /checkout")) retired.add(second(evicted), evicted);
      }
      flow(Wire.SHOP);
      flow(Wire.RATES);
    });
    var refused = line.traces().submit(trace) instanceof DeliveryResult.Rejected;
    update(() ->
        journeys.computeIfPresent(
            id,
            (_, journey) ->
                refused
                    ? journey.in(Journey.State.REFUSED)
                    // The gateway accepts what a filter drops, but its next part never saw it.
                    : journey.state() == Journey.State.SENT
                        ? journey.in(Journey.State.FILTERED)
                        : journey));
  }

  /// Decides about every trace that is held, and waits until the backend has what is kept.
  void flush(Duration timeout) {
    if (line != null) {
      line.gateway().flush(timeout);
    }
  }

  /// Stops the gateway once it has delivered what it holds.
  void close() {
    if (line != null) {
      line.gateway().close();
    }
  }

  // --- What the parts report ----------------------------------------------------------------

  private TracesData mask(TracesData traces) {
    update(() -> {
      flow(Wire.FILTER);
      flow(Wire.MASK);
      for (var span : traces.spans()) {
        masked += span.attributes().contains(Shop.USER) ? 1 : 0;
        journeys.computeIfPresent(span.traceId(), (_, journey) -> journey.in(Journey.State.HELD));
      }
    });
    return traces.mapSpans(
        span -> span.mapAttributes(attributes -> attributes.replace(Shop.USER, "***")));
  }

  private MetricsData report(MetricsData metrics) {
    update(() -> flow(Wire.RATES_QUEUE));
    return metrics;
  }

  private void counted(String name, Map<String, String> attributes) {
    var id = deciding.get();
    if (name.equals("otlp4j.sampler.traces") && id != null) {
      var kept = "kept".equals(attributes.get("otlp4j.decision"));
      var rule = attributes.getOrDefault("otlp4j.rule", "");
      update(() -> {
        journeys.computeIfPresent(id, (_, journey) -> journey.decided(kept, rule));
        if (kept) {
          flow(Wire.SAMPLER);
        }
      });
    }
  }

  private void receive(SignalData data) {
    requests++;
    switch (data) {
      case TracesData traces -> {
        flow(Wire.QUEUE);
        // A request holds the spans of many traces under the services they share.
        var ids = new LinkedHashSet<String>();
        traces.forEachSpan(span -> {
          ids.add(span.traceId());
          // The spans of a trace may come in several requests, but only one has no parent.
          delivered += span.parentSpanId().isEmpty() ? 1 : 0;
        });
        ids.forEach(id ->
            journeys.computeIfPresent(
                id, (_, journey) -> journey.arrived(only(traces, id), requests)));
      }
      case MetricsData metrics -> {
        flow(Wire.RATES_QUEUE);
        rates.add(metrics);
      }
      default -> {}
    }
  }

  private static TracesData only(TracesData traces, String id) {
    return traces.filterSpans(span -> span.traceId().equals(id));
  }

  private void flow(Wire wire) {
    flows.merge(wire, 1, Integer::sum);
  }

  private void update(Runnable change) {
    synchronized (this) {
      change.run();
    }
    changed.run();
  }

  // --- What the page reads ------------------------------------------------------------------

  private static long second(Journey journey) {
    return TimeUnit.NANOSECONDS.toSeconds(journey.root().endEpochNanos());
  }

  synchronized TimeSeries<CheckoutHistory> checkouts(long now) {
    return history.snapshot(now);
  }

  /// Freeze only the traces still available at pause, including the slowest retired example of each
  /// second. New delivery information can still be looked up by exact id when opening it.
  synchronized Map<String, Journey> retained(long now) {
    var result = new LinkedHashMap<String, Journey>();
    retired.snapshot(now).samples().forEach(s -> result.put(s.value().id(), s.value()));
    result.putAll(journeys);
    return result;
  }

  synchronized Journey lastKnown(Journey example) {
    var current = journeys.get(example.id());
    if (current != null) return current;
    return retired
        .at(second(example))
        .map(TimeSeries.Sample::value)
        .filter(journey -> journey.id().equals(example.id()))
        .orElse(example);
  }

  /// The latest traces, newest first.
  synchronized List<Journey> latest(int count) {
    return journeys.sequencedValues().reversed().stream().limit(count).toList();
  }

  synchronized @Nullable Journey journey(String id) {
    return journeys.get(id);
  }

  /// How often each wire carried something.
  synchronized Map<Wire, Integer> flows() {
    return Map.copyOf(flows);
  }

  synchronized List<Rates.Operation> operations() {
    return rates.operations();
  }

  synchronized Counts counts() {
    var held =
        journeys.values().stream().filter(journey -> journey.state() == Journey.State.HELD).count();
    return new Counts(
        sent,
        meter.count("otlp4j.processor.dropped.items", "filter/traces", "otlp4j.signal", "traces"),
        masked,
        held,
        meter.count("otlp4j.sampler.traces", "tail_sampler/traces", "otlp4j.decision", "kept"),
        meter.count("otlp4j.sampler.traces", "tail_sampler/traces", "otlp4j.decision", "dropped"),
        meter.read("otlp4j.exporter.queue.bytes", "backend", "traces"),
        meter.read("otlp4j.exporter.queue.bytes", "backend", "metrics"),
        spans,
        refusals,
        delivered);
  }
}
