package dev.nthings.tessera.visualization;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/// Equal-width categories in display order. An interior boundary belongs to the next band.
public final class BandScale<K> {
  private final List<K> keys;
  private final Map<K, Integer> indices = new HashMap<>();

  public BandScale(List<K> keys) {
    this.keys = List.copyOf(keys);
    if (this.keys.isEmpty()) {
      throw new IllegalArgumentException("A band scale needs at least one category");
    }
    for (int i = 0; i < this.keys.size(); i++) {
      K key = this.keys.get(i);
      if (indices.put(key, i) != null) {
        throw new IllegalArgumentException(
            "Duplicate category '" + key + "'. Give each band a unique key");
      }
    }
  }

  public double width() {
    return 1.0 / keys.size();
  }

  public double start(K key) {
    return (double) index(key) / keys.size();
  }

  int index(K key) {
    var i = indices.get(key);
    if (i == null) {
      throw new IllegalArgumentException("Unknown category '" + key + "'");
    }
    return i;
  }

  public double center(K key) {
    return start(key) + width() / 2;
  }

  /// Picks a category inside the scale. Off-plot positions return empty.
  public Optional<K> keyAt(double position) {
    if (!(position >= 0 && position <= 1)) {
      return Optional.empty();
    }
    int i = Math.min(keys.size() - 1, (int) (position * keys.size()));
    // Correct rounding at a boundary produced by start().
    if (i + 1 < keys.size() && position >= (double) (i + 1) / keys.size()) {
      i++;
    } else if (position < (double) i / keys.size()) {
      i--;
    }
    return Optional.of(keys.get(i));
  }

  public List<Tick<K>> ticks(Function<K, String> label) {
    return keys.stream().map(key -> new Tick<>(key, center(key), label.apply(key))).toList();
  }
}
