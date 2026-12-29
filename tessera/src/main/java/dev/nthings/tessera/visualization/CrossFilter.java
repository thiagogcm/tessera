package dev.nthings.tessera.visualization;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/// Immutable choices shared by charts, totals and a table. An observation must match every active
/// facet. Several choices in one facet are alternatives. Keep one [Facet] instance per control and
/// replace the filter in input handlers. Earlier filters stay valid for pinned views.
///
/// ```java
/// var service = CrossFilter.by(Checkout::service);
/// var result = CrossFilter.by(Checkout::result);
/// var failed = new CrossFilter<Checkout>().where(result, "failed");
/// var paymentFailures = failed.where(service, "payment");
/// var rows = paymentFailures.matches(checkouts);
/// var availableServices = paymentFailures.counts(service, checkouts);
/// ```
public final class CrossFilter<T> implements Predicate<T> {
  /// One typed classification such as service, outcome or duration band. Identity distinguishes
  /// controls even when their key type or extraction function is the same.
  public static final class Facet<T, V> {
    private final Function<T, V> classify;

    private Facet(Function<T, V> classify) {
      this.classify = Objects.requireNonNull(classify);
    }
  }

  private final Map<Facet<T, ?>, Set<?>> choices;

  /// Start with every observation included.
  public CrossFilter() {
    choices = Map.of();
  }

  private CrossFilter(Map<Facet<T, ?>, Set<?>> choices) {
    this.choices = Map.copyOf(choices);
  }

  /// Classify each observation by a stable, non-null key. For numeric bands use the band key,
  /// independent of the current counts.
  public static <T, V> Facet<T, V> by(Function<T, V> classify) {
    return new Facet<>(classify);
  }

  /// Restoring the same choices on the same facets restores a pinned filter, in any order.
  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof CrossFilter<?> filter && choices.equals(filter.choices);
  }

  @Override
  public int hashCode() {
    return choices.hashCode();
  }

  public boolean isFiltered() {
    return !choices.isEmpty();
  }

  /// Number of explicit choices on one facet. Zero leaves the facet unrestricted, even when the
  /// other facets happen to exclude all observations.
  public int selectionSize(Facet<T, ?> facet) {
    return choices.getOrDefault(facet, Set.of()).size();
  }

  public <V> boolean selected(Facet<T, V> facet, V key) {
    return choices.getOrDefault(facet, Set.of()).contains(key);
  }

  /// Replace the choices for just this facet.
  public <V> CrossFilter<T> where(Facet<T, V> facet, V key) {
    return replace(facet, Set.of(key));
  }

  /// Add or remove one alternative. Removing the last choice clears this facet.
  public <V> CrossFilter<T> toggle(Facet<T, V> facet, V key) {
    var values = new HashSet<Object>(choices.getOrDefault(facet, Set.of()));
    if (!values.remove(key)) {
      values.add(key);
    }
    return replace(facet, Set.copyOf(values));
  }

  /// Keep the remaining facets intact.
  public CrossFilter<T> without(Facet<T, ?> facet) {
    return replace(facet, Set.of());
  }

  private CrossFilter<T> replace(Facet<T, ?> facet, Set<?> values) {
    if (choices.getOrDefault(facet, Set.of()).equals(values)) {
      return this;
    }
    var next = new HashMap<>(choices);
    if (values.isEmpty()) {
      next.remove(facet);
    } else {
      next.put(facet, values);
    }
    return new CrossFilter<>(next);
  }

  @Override
  public boolean test(T observation) {
    for (var entry : choices.entrySet()) {
      if (!entry.getValue().contains(entry.getKey().classify.apply(observation))) {
        return false;
      }
    }
    return true;
  }

  /// Snapshot matching observations in input order, preserving multiplicity.
  public List<T> matches(Iterable<? extends T> observations) {
    var matches = new ArrayList<T>();
    for (T observation : observations) {
      if (test(observation)) {
        matches.add(observation);
      }
    }
    return List.copyOf(matches);
  }

  /// Count options under the other active facets. A selected service still shows the number
  /// available for each alternative service. Supply all observations in the current time window.
  /// For a fixed menu use `getOrDefault(key, 0L)` for absent options.
  public <V> Map<V, Long> counts(Facet<T, V> facet, Iterable<? extends T> observations) {
    var remaining = without(facet);
    var counts = new LinkedHashMap<V, Long>();
    for (T observation : observations) {
      if (remaining.test(observation)) {
        counts.merge(Objects.requireNonNull(facet.classify.apply(observation)), 1L, Math::addExact);
      }
    }
    return java.util.Collections.unmodifiableMap(counts);
  }
}
