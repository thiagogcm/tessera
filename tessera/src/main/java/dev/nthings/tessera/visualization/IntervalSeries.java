package dev.nthings.tessera.visualization;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/// A snapshot in display order with a unique key for each row. Payloads are shared.
public final class IntervalSeries<T> {
  private final List<Interval<T>> rows;
  private final Map<String, Interval<T>> index;

  public IntervalSeries(List<Interval<T>> rows) {
    this.rows = List.copyOf(rows);
    index = new HashMap<>();
    for (var row : this.rows) {
      if (index.put(row.key(), row) != null) {
        throw new IllegalArgumentException(
            "Duplicate interval key '" + row.key() + "'. Use a unique key for each row");
      }
    }
  }

  public List<Interval<T>> rows() {
    return rows;
  }

  public Optional<Interval<T>> find(String key) {
    return Optional.ofNullable(index.get(key));
  }
}
