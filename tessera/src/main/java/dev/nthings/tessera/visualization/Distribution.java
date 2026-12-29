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
  /// One observation count for a stable measurement interval.
  public record Bucket(Bands.Band band, long count) {
    public Bucket {
      java.util.Objects.requireNonNull(band);
      if (count < 0) {
        throw new IllegalArgumentException("Negative bucket count");
      }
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

  /// Count every band in ascending order, including empty intervals and both tails.
  public List<Bucket> histogram(Bands bands) {
    var result = new ArrayList<Bucket>(bands.intervals().size());
    long previous = 0;
    for (var band : bands.intervals()) {
      int index = Arrays.binarySearch(values, band.last());
      int end = index < 0 ? ~index : index + 1;
      long count = end == 0 ? 0 : cumulative[end - 1];
      result.add(new Bucket(band, count - previous));
      previous = count;
    }
    return List.copyOf(result);
  }
}
