package dev.nthings.site.lab.otlp;

import dev.nthings.tessera.visualization.Distribution;
import dev.nthings.tessera.visualization.RollingSeries;
import java.util.concurrent.TimeUnit;

/// The shop's checkout traffic before sampling. A second retains one example, even after the trace
/// list has moved on. Keep the first example on ties.
record CheckoutHistory(Distribution latency, int errors, long nanos, Journey slowest) {
  static RollingSeries<CheckoutHistory> minute() {
    return new RollingSeries<>(60, CheckoutHistory::combine);
  }

  static void record(RollingSeries<CheckoutHistory> history, Journey journey) {
    var root = journey.root();
    if (root.name().equals("POST /checkout")) {
      history.add(
          TimeUnit.NANOSECONDS.toSeconds(root.endEpochNanos()),
          new CheckoutHistory(
              Distribution.of(root.duration().toMillis()),
              journey.failed() ? 1 : 0,
              root.duration().toNanos(),
              journey));
    }
  }

  private CheckoutHistory combine(CheckoutHistory other) {
    return new CheckoutHistory(
        latency.merge(other.latency),
        errors + other.errors,
        nanos + other.nanos,
        slowest.duration().compareTo(other.slowest.duration()) >= 0 ? slowest : other.slowest);
  }

  int requests() {
    return Math.toIntExact(latency.size());
  }

  double meanMillis() {
    return nanos / (requests() * 1_000_000.0);
  }

  double peakMillis() {
    return slowest.duration().toNanos() / 1_000_000.0;
  }
}
