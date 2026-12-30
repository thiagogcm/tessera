package dev.nthings.tessera.browser.visualization;

import static dev.nthings.tessera.core.Elements.option;

import dev.nthings.tessera.browser.LiveElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.visualization.CrossFilter;
import dev.nthings.tessera.visualization.CrossFilter.Facet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// A native single-select for one [CrossFilter] facet. Keep the menu with the facet, outside the
/// render loop. Bind a fresh select on each render. The application owns the label, styles, filter
/// and any side effects such as pausing a live feed.
///
/// ```java
/// var services = FacetMenu.of(CrossFilter.by(Request::service), List.of("Stock", "Payment"));
/// // During rendering
/// var counts = filter.counts(services.facet(), requests);
/// panel.child(services.bind(select().ariaLabel("Service"), "All", counts,
///     () -> filter, next -> filter = next));
/// ```
public final class FacetMenu<T, K> {
  private record Choice<K>(K key, String label) {}

  private final Facet<T, K> facet;
  private final Map<String, Choice<K>> choices = new LinkedHashMap<>();

  /// Use the same strings for the keys, option values and visible labels.
  public static <T> FacetMenu<T, String> of(Facet<T, String> facet, List<String> keys) {
    return new FacetMenu<>(facet, keys, Function.identity(), Function.identity());
  }

  /// Assign each key a stable, unique HTML value and a display label. The empty value clears this
  /// facet. Keys and labels need not be strings in the underlying observations.
  public FacetMenu(
      Facet<T, K> facet, List<K> keys, Function<K, String> value, Function<K, String> label) {
    this.facet = Objects.requireNonNull(facet);
    var seen = new HashSet<K>();
    for (K key : keys) {
      String id = value.apply(Objects.requireNonNull(key));
      if (id.isEmpty() || choices.containsKey(id) || !seen.add(key)) {
        throw new IllegalArgumentException(
            "Use unique facet keys and distinct nonempty option values");
      }
      choices.put(id, new Choice<>(key, Objects.requireNonNull(label.apply(key))));
    }
  }

  /// Use this same facet for counts, external selections and clearing.
  public Facet<T, K> facet() {
    return facet;
  }

  /// Bind an empty, labelled select. Read the current filter again on input so that consecutive
  /// edits to different facets compose even when both arrive before the next render.
  public LiveElement bind(
      TagElement select,
      String all,
      Supplier<CrossFilter<T>> current,
      Consumer<CrossFilter<T>> change) {
    return field(select, all, null, current, change);
  }

  /// Append alternative counts from [CrossFilter#counts] to each option. Keep absent keys available
  /// with zero matches. The first option shows the total with this facet cleared.
  public LiveElement bind(
      TagElement select,
      String all,
      Map<K, Long> counts,
      Supplier<CrossFilter<T>> current,
      Consumer<CrossFilter<T>> change) {
    return field(
        select,
        all + " · " + counts.values().stream().mapToLong(Long::longValue).sum(),
        counts,
        current,
        change);
  }

  private LiveElement field(
      TagElement select,
      String all,
      @Nullable Map<K, Long> counts,
      Supplier<CrossFilter<T>> current,
      Consumer<CrossFilter<T>> change) {
    var filter = current.get();
    var host = select.toTagElement().child(option("", all));
    String selected = "";
    for (var entry : choices.entrySet()) {
      var item = entry.getValue();
      var label = item.label();
      if (counts != null) {
        label += " · " + counts.getOrDefault(item.key(), 0L);
      }
      host.child(option(entry.getKey(), label));
      if (filter.selected(facet, item.key())) {
        selected = entry.getKey();
      }
    }
    if (filter.selectionSize(facet) != (selected.isEmpty() ? 0 : 1)) {
      throw new IllegalArgumentException(
          "A single select needs at most one selection from its options");
    }
    return LiveElement.of(host)
        .bindValue(selected)
        .onValueChange(value -> {
          if (value.isEmpty()) {
            change.accept(current.get().without(facet));
          } else {
            var item = choices.get(value);
            if (item != null) {
              change.accept(current.get().where(facet, item.key()));
            }
          }
        });
  }
}
