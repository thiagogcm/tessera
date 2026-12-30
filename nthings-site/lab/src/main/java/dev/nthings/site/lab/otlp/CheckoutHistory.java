package dev.nthings.site.lab.otlp;

import dev.nthings.otlp4j.model.Span;
import dev.nthings.tessera.visualization.Bands;
import dev.nthings.tessera.visualization.Distribution;
import dev.nthings.tessera.visualization.TimeSeries;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/// One second of pre-sampling measurements. Keep identifiers and measurements here, never span
/// payloads. An unsampled or evicted trace still contributes to the same filtered population.
record CheckoutHistory(
    List<Order> orders, Distribution latency, int errors, long nanos, Order slowest) {
  static final Bands BANDS = Bands.splitAt(100, Settings.SLOW.toMillis());

  record Order(String id, long nanos, boolean failed, String service) {
    static Order measure(Journey journey) {
      var root = journey.root();
      var dependency =
          journey.sent().spans().stream()
              .filter(s -> s.kind() == Span.Kind.SERVER && !s.parentSpanId().isEmpty())
              .max(Comparator.comparing(Span::duration));
      return new Order(
          journey.id(),
          root.duration().toNanos(),
          journey.failed(),
          dependency.map(span -> Journey.service(journey.sent(), span)).orElse("unknown"));
    }

    long millis() {
      return TimeUnit.NANOSECONDS.toMillis(nanos);
    }

    String label() {
      return millis() + " ms · " + service + (failed ? " · error" : " · success");
    }
  }

  record Filter(String service, String outcome, Optional<Bands.Band> band) {
    static final Filter ALL = new Filter("", "", Optional.empty());

    boolean matches(Order order) {
      return (service.isEmpty() || service.equals(order.service()))
          && (outcome.isEmpty() || outcome.equals(order.failed() ? "error" : "success"))
          && (band.isEmpty() || band.orElseThrow().contains(order.millis()));
    }

    TimeSeries<CheckoutHistory> apply(TimeSeries<CheckoutHistory> source) {
      if (equals(ALL)) return source;
      return source
          .map(report -> report.orders.stream().filter(this::matches).toList())
          .filter(orders -> !orders.isEmpty())
          .map(CheckoutHistory::of);
    }
  }

  static CheckoutHistory of(List<Order> orders) {
    return new CheckoutHistory(
        orders,
        Distribution.of(orders.stream().mapToLong(Order::millis).toArray()),
        (int) orders.stream().filter(Order::failed).count(),
        orders.stream().mapToLong(Order::nanos).sum(),
        orders.stream().max(Comparator.comparingLong(Order::nanos)).orElseThrow());
  }

  CheckoutHistory combine(CheckoutHistory other) {
    return new CheckoutHistory(
        Stream.concat(orders.stream(), other.orders.stream()).toList(),
        latency.merge(other.latency),
        errors + other.errors,
        nanos + other.nanos,
        slowest.nanos() >= other.slowest.nanos() ? slowest : other.slowest);
  }

  int requests() {
    return orders.size();
  }

  double meanMillis() {
    return nanos / (requests() * 1_000_000.0);
  }

  double peakMillis() {
    return slowest.nanos() / 1_000_000.0;
  }
}
