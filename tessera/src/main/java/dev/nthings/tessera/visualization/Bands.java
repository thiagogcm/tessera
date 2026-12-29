package dev.nthings.tessera.visualization;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/// A partition of integer measurements. Reuse the same bands for histograms, heatmaps and filter
/// keys. Labels and population counts never participate in the identity of a band.
public final class Bands {
  /// Closed integer interval. Each observation belongs to exactly one bucket.
  public record Band(long first, long last) {
    public Band {
      if (first > last) {
        throw new IllegalArgumentException("Expected an ordered interval");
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

  private final long[] splits;
  private final List<Band> bands;

  private Bands(long[] splits) {
    this.splits = splits;
    var ranges = new ArrayList<Band>(splits.length + 1);
    long first = Long.MIN_VALUE;
    for (long split : splits) {
      if (split <= first) {
        throw new IllegalArgumentException("Expected increasing splits above Long.MIN_VALUE");
      }
      ranges.add(new Band(first, split - 1));
      first = split;
    }
    ranges.add(new Band(first, Long.MAX_VALUE));
    bands = List.copyOf(ranges);
  }

  /// Each split starts a new band. Both tails are included.
  public static Bands splitAt(long... splits) {
    return new Bands(splits.clone());
  }

  public List<Band> intervals() {
    return bands;
  }

  public Band bandOf(long value) {
    int index = Arrays.binarySearch(splits, value);
    return bands.get(index < 0 ? ~index : index + 1);
  }
}
