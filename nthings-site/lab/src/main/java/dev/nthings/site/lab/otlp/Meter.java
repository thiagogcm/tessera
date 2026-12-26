package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.core.telemetry.GatewayMetrics;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/// The instruments of the gateway, whose values the bench shows. An instrument keeps its value when
/// another gateway takes over and creates it again.
final class Meter implements GatewayMetrics {
  private record Series(String name, Map<String, String> attributes) {
    boolean matches(String name, String component) {
      return this.name.equals(name) && component.equals(attributes.get(COMPONENT));
    }
  }

  /// Hears about each step of a counter, on the thread that counts.
  interface Listener {
    void counted(String name, Map<String, String> attributes);
  }

  private final Map<Series, AtomicLong> counters = new ConcurrentHashMap<>();
  private final Map<Series, List<LongSupplier>> gauges = new ConcurrentHashMap<>();
  private final Listener listener;

  Meter(Listener listener) {
    this.listener = listener;
  }

  @Override
  public LongCounter counter(
      String name, String unit, String description, Map<String, String> attributes) {
    var value = counters.computeIfAbsent(new Series(name, attributes), _ -> new AtomicLong());
    return delta -> {
      value.addAndGet(delta);
      listener.counted(name, attributes);
    };
  }

  @Override
  public DurationHistogram durationHistogram(
      String name, String description, Map<String, String> attributes) {
    return _ -> {};
  }

  @Override
  public Registration gauge(
      String name,
      String unit,
      String description,
      Map<String, String> attributes,
      LongSupplier value) {
    var values =
        gauges.computeIfAbsent(new Series(name, attributes), _ -> new CopyOnWriteArrayList<>());
    values.add(value);
    return () -> values.remove(value);
  }

  /// The sum of the counters called `name` of `component` that have `value` for `attribute`.
  long count(String name, String component, String attribute, String value) {
    return counters.entrySet().stream()
        .filter(entry ->
            entry.getKey().matches(name, component)
                && value.equals(entry.getKey().attributes().get(attribute)))
        .mapToLong(entry -> entry.getValue().get())
        .sum();
  }

  /// What the gauges called `name` of `component` read now for `signal`.
  long read(String name, String component, String signal) {
    return gauges.entrySet().stream()
        .filter(entry ->
            entry.getKey().matches(name, component)
                && signal.equals(entry.getKey().attributes().get(SIGNAL)))
        .flatMap(entry -> entry.getValue().stream())
        .mapToLong(LongSupplier::getAsLong)
        .sum();
  }
}
