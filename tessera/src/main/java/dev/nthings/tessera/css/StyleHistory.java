package dev.nthings.tessera.css;

import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.diagnostic.StyleRule.Declaration;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Histories belong to a single inspection, never to a reusable builder or a deduplicated class.
final class StyleHistory {
  private static final ScopedValue<StyleHistory> ACTIVE = ScopedValue.newInstance();
  private final Map<Declarations, Map<String, Declaration>> writes = new IdentityHashMap<>();

  static <T> T inspect(Supplier<T> work) {
    return ScopedValue.where(ACTIVE, new StyleHistory()).call(work::get);
  }

  static @Nullable StyleHistory current() {
    return ACTIVE.isBound() ? ACTIVE.get() : null;
  }

  Declaration read(Declarations owner, String name, String value) {
    var known = writes.get(owner);
    var write = known == null ? null : known.get(name);
    return write != null && write.value().equals(value)
        ? write
        : new Declaration(name, value, null, List.of());
  }

  private static @Nullable SourceLocation writer() {
    var source = SourceProvenance.capture();
    return source == null ? null : source.declaration();
  }

  /// A merge carries the original write and any history it had at its source. Never attribute a
  /// preset to the line that copies it into a control.
  void record(
      Declarations owner,
      String name,
      String value,
      @Nullable Declarations from,
      @Nullable String previous,
      List<CssProperty> covered,
      Map<CssProperty, String> values) {
    var prior = new ArrayList<Declaration>();
    if (previous != null) {
      prior.add(read(owner, name, previous));
    }
    var history = writes.computeIfAbsent(owner, _ -> new HashMap<>());
    for (var property : covered) {
      var old = values.get(property);
      if (old != null) {
        prior.add(read(owner, property.cssName(), old));
        history.remove(property.cssName());
      }
    }
    var incoming =
        from == null ? new Declaration(name, value, writer(), List.of()) : read(from, name, value);
    if (prior.isEmpty()) {
      history.put(name, incoming);
    } else {
      prior.addAll(incoming.replaced());
      history.put(name, new Declaration(name, value, incoming.source(), prior));
    }
  }
}
