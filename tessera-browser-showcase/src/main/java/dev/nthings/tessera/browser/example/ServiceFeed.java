package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.visualization.Distribution;
import dev.nthings.tessera.visualization.RegularSeries;
import dev.nthings.tessera.visualization.RollingSeries;
import dev.nthings.tessera.visualization.TimeWindow;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/// Reproducible one-second request batches. The two missing reports in every minute are unknown,
/// not idle periods. Reconstruct at most one minute when a hidden tab becomes visible again.
final class ServiceFeed {
  private static final int PEAK = 38;
  private static final int RADIUS = 5;

  static TimeWindow spike(long minuteStart) {
    return new TimeWindow(minuteStart + PEAK - RADIUS, minuteStart + PEAK + RADIUS);
  }

  private static final String PAYMENT = "Payment authorization";
  private static final String OK = "No error";
  private static final String TIMEOUT = "Timeout";
  private static final String UNAVAILABLE = "Unavailable";
  static final List<String> SERVICES = List.of(PAYMENT, "Inventory lookup", "Shipping rates");
  static final List<String> RESULTS = List.of(OK, TIMEOUT, UNAVAILABLE);

  /// One responsible service per simulated checkout, even when its trace would have several spans.
  record Checkout(long second, int sequence, String service, String result, long millis) {
    String id() {
      return "C" + second + "-" + sequence;
    }
  }

  record Report(List<Checkout> checkouts, Distribution latency, int failed) {
    static Report summarize(List<Checkout> observations) {
      var rows = List.copyOf(observations);
      var times = new long[rows.size()];
      int failed = 0;
      for (int i = 0; i < times.length; i++) {
        var row = rows.get(i);
        times[i] = row.millis();
        if (!row.result().equals(OK)) {
          failed++;
        }
      }
      return new Report(rows, Distribution.of(times), failed);
    }

    boolean hasMatches() {
      return !checkouts.isEmpty();
    }

    Checkout slowest() {
      return checkouts.stream().max(Comparator.comparingLong(Checkout::millis)).orElseThrow();
    }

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
  private final RollingSeries<Report> history = new RollingSeries<>(60, 1, (_, report) -> report);
  private final Random random = new Random(451L);
  private long next;

  RegularSeries<Report> read() {
    long last = 59 + (System.nanoTime() - started) / 1_000_000_000L;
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
    int surge = Math.max(0, RADIUS + 1 - Math.abs(phase - PEAK));
    int count = 88 + (int) (20 * Math.sin(tick * .28)) + random.nextInt(38) + 14 * surge;
    var checkouts = new ArrayList<Checkout>(count);
    int jitter = random.nextInt(65);
    for (int i = 0; i < count; i++) {
      int normal = 34 + jitter + random.nextInt(80);
      int delay = random.nextInt(100) < 16 ? 75 + random.nextInt(45) + 83 * surge : 0;
      long millis = normal + delay;
      String service = surge > 0 && delay > 0 ? PAYMENT : SERVICES.get(i % SERVICES.size());
      String result = millis > 600 ? TIMEOUT : random.nextInt(180) == 0 ? UNAVAILABLE : OK;
      checkouts.add(new Checkout(tick, i + 1, service, result, millis));
    }
    return Report.summarize(checkouts);
  }

  static String errors(int count) {
    return count + (count == 1 ? " error" : " errors");
  }

  static String clock(long tick) {
    return two(tick / 60) + ":" + two(tick % 60);
  }

  private static String two(long n) {
    return n < 10 ? "0" + n : Long.toString(n);
  }
}
