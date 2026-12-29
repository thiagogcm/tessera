package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.visualization.Distribution;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.TimeSeries;
import java.util.Random;

/// Reproducible one-second request batches. The two missing reports in every minute are unknown,
/// not idle periods. Reconstruct at most one minute when a hidden tab becomes visible again.
final class ServiceFeed {
  record Report(Distribution latency, int failed, String cause) {
    long requests() {
      return latency.size();
    }

    long median() {
      return latency.percentile(50).orElseThrow();
    }

    long p95() {
      return latency.percentile(95).orElseThrow();
    }

    long longest() {
      return latency.percentile(100).orElseThrow();
    }
  }

  private final long started = System.nanoTime();
  private final RollingSeries<Report> history = new RollingSeries<>(60, (_, report) -> report);
  private final Random random = new Random(451L);
  private long next;

  TimeSeries<Report> read() {
    return through(59 + (System.nanoTime() - started) / 1_000_000_000L);
  }

  TimeSeries<Report> through(long last) {
    for (next = Math.max(next, last - 59); next <= last; next++) {
      int phase = (int) (next % 60);
      if (phase != 16 && phase != 17) {
        history.add(next, report(next, phase));
      }
    }
    return history.snapshot(last);
  }

  private Report report(long tick, int phase) {
    random.setSeed(7193L * tick + 451);
    int surge = Math.max(0, 6 - Math.abs(phase - 38));
    int count = 88 + (int) (20 * Math.sin(tick * .28)) + random.nextInt(38) + 14 * surge;
    long[] times = new long[count];
    int failures = 0;
    int jitter = random.nextInt(65);
    for (int i = 0; i < count; i++) {
      int normal = 34 + jitter + random.nextInt(80);
      int delay = random.nextInt(100) < 16 ? 75 + random.nextInt(45) + 83 * surge : 0;
      times[i] = normal + delay;
      if (times[i] > 600 || random.nextInt(180) == 0) {
        failures++;
      }
    }
    return new Report(
        Distribution.of(times), failures, surge > 0 ? "Payment authorization" : "Inventory lookup");
  }

  static String clock(long tick) {
    return two(tick / 60) + ":" + two(tick % 60);
  }

  private static String two(long n) {
    return n < 10 ? "0" + n : Long.toString(n);
  }
}
