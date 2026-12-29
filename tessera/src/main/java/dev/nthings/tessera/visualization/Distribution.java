package dev.nthings.tessera.visualization;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.TreeMap;

/// An immutable, exact frequency distribution of integer observations. Choose a unit such as
/// microseconds once and use it consistently for measurements, splits and labels. Space grows with
/// the number of distinct values. Bound the retained population for live data.
///
/// Counts and their sum must fit in a signed long. Combining too many observations throws
/// [ArithmeticException] instead of wrapping. Empty populations have no percentiles.
public final class Distribution {
  /// Closed integer interval. Each observation belongs to exactly one bucket.
  public record Bucket(long first, long last, long count) {
    public Bucket {
      if (first > last || count < 0) {
        throw new IllegalArgumentException("Expected an ordered interval and a nonnegative count");
      }
    }

    public boolean contains(long value) {
      return first <= value && value <= last;
    }

    /// A compact label for the integer interval, including open tails.
    public String label() {
      if (first == last) {
        return Long.toString(first);
      }
      if (first == Long.MIN_VALUE) {
        return last == Long.MAX_VALUE ? "All" : "<" + (last + 1);
      }
      return last == Long.MAX_VALUE ? "≥" + first : first + "–" + last;
    }
  }

  private final long[] values;
  private final long[] cumulative;

  private Distribution(TreeMap<Long, Long> counts) {
    values = new long[counts.size()];
    cumulative = new long[values.length];
    int i = 0;
    long total = 0;
    for (var entry : counts.entrySet()) {
      values[i] = entry.getKey();
      total = Math.addExact(total, entry.getValue());
      cumulative[i++] = total;
    }
  }

  public static Distribution of(long... observations) {
    var counts = new TreeMap<Long, Long>();
    for (long value : observations) {
      counts.merge(value, 1L, Math::addExact);
    }
    return new Distribution(counts);
  }

  /// Import exact counts for individual values. A bucket midpoint cannot recover raw observations.
  public static Distribution counted(Map<Long, Long> frequencies) {
    var counts = new TreeMap<Long, Long>();
    frequencies.forEach((value, count) -> {
      if (count < 0) {
        throw new IllegalArgumentException("Negative frequency at " + value);
      }
      if (count > 0) {
        counts.put(value, count);
      }
    });
    return new Distribution(counts);
  }

  /// Fold late reports into the same tick of a [RollingSeries].
  public Distribution merge(Distribution other) {
    return combine(List.of(this, other));
  }

  /// Pool populations before requesting percentiles. Each observation retains its weight.
  public static Distribution combine(Iterable<Distribution> parts) {
    var counts = new TreeMap<Long, Long>();
    for (var part : parts) {
      long previous = 0;
      for (int i = 0; i < part.values.length; i++) {
        long through = part.cumulative[i];
        counts.merge(part.values[i], through - previous, Math::addExact);
        previous = through;
      }
    }
    return new Distribution(counts);
  }

  /// Number of observations, including repetitions.
  public long size() {
    return cumulative.length == 0 ? 0 : cumulative[cumulative.length - 1];
  }

  /// Nearest rank. The 0th percentile is the minimum and the 100th is the maximum.
  public OptionalLong percentile(int percent) {
    return quantile(percent, 100);
  }

  /// Return the smallest observed value whose cumulative share reaches this fraction. Use
  /// `quantile(999, 1000)` for p99.9. No interpolation or floating-point rounding.
  public OptionalLong quantile(int numerator, int denominator) {
    if (denominator < 1 || numerator < 0 || numerator > denominator) {
      throw new IllegalArgumentException("Expected a fraction between 0 and 1");
    }
    long n = size();
    if (n == 0) {
      return OptionalLong.empty();
    }
    // Split before multiplying so even Long.MAX_VALUE observations fit. The remainder and
    // numerator are each at most Integer.MAX_VALUE.
    long rank =
        n / denominator * numerator + Math.ceilDiv(n % denominator * numerator, denominator);
    int index = Arrays.binarySearch(cumulative, Math.max(1, rank));
    return OptionalLong.of(values[index < 0 ? ~index : index]);
  }

  /// Split just before each supplied value. For example, 100 and 400 produce buckets below 100,
  /// from 100 through 399, and from 400 upwards. Always include the tails and any empty buckets.
  public List<Bucket> histogram(long... splits) {
    var result = new ArrayList<Bucket>(splits.length + 1);
    long first = Long.MIN_VALUE;
    long previous = 0;
    for (long split : splits) {
      if (split <= first) {
        throw new IllegalArgumentException("Expected increasing splits above Long.MIN_VALUE");
      }
      int index = Arrays.binarySearch(values, split);
      int below = index < 0 ? ~index : index;
      long count = below == 0 ? 0 : cumulative[below - 1];
      result.add(new Bucket(first, split - 1, count - previous));
      first = split;
      previous = count;
    }
    result.add(new Bucket(first, Long.MAX_VALUE, size() - previous));
    return List.copyOf(result);
  }
}
