package dev.nthings.tessera.visualization;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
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

  /// Takes ownership of ascending values and their positive counts.
  private Distribution(long[] values, long[] counts) {
    this.values = values;
    for (int i = 1; i < counts.length; i++) {
      counts[i] = Math.addExact(counts[i - 1], counts[i]);
    }
    cumulative = counts;
  }

  public static Distribution of(long... observations) {
    var values = distinct(observations.clone());
    var counts = new long[values.length];
    for (long value : observations) {
      counts[Arrays.binarySearch(values, value)]++;
    }
    return new Distribution(values, counts);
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
    return new Distribution(unboxed(counts.keySet()), unboxed(counts.values()));
  }

  private static long[] unboxed(Collection<Long> numbers) {
    return numbers.stream().mapToLong(Long::longValue).toArray();
  }

  /// Sorts in place. A stream would box every value to compare them.
  private static long[] distinct(long[] values) {
    Arrays.sort(values);
    int size = 0;
    for (long value : values) {
      if (size == 0 || values[size - 1] != value) {
        values[size++] = value;
      }
    }
    return Arrays.copyOf(values, size);
  }

  /// Fold late reports into the same tick of a [RollingSeries].
  public Distribution merge(Distribution other) {
    return combine(List.of(this, other));
  }

  /// Pool populations before requesting percentiles. Each observation retains its weight.
  public static Distribution combine(Iterable<Distribution> parts) {
    var populations = new ArrayList<Distribution>();
    parts.forEach(populations::add);
    var values =
        distinct(populations.stream().flatMapToLong(p -> Arrays.stream(p.values)).toArray());
    var counts = new long[values.length];
    for (var part : populations) {
      long previous = 0;
      for (int i = 0; i < part.values.length; i++) {
        long through = part.cumulative[i];
        int at = Arrays.binarySearch(values, part.values[i]);
        counts[at] = Math.addExact(counts[at], through - previous);
        previous = through;
      }
    }
    return new Distribution(values, counts);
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
