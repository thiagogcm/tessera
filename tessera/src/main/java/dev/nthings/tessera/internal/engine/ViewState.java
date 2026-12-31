package dev.nthings.tessera.internal.engine;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.StateKey;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.internal.authoring.AuthoringAccess;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// The identities, transitions, diagnostics and
/// [dev.nthings.tessera.core.ViewContext#state(StateKey)] values of one expansion: a page or one
/// attempted live render. Expansion, linking and validation share it, and a rejected render
/// discards it.
public final class ViewState implements DiagnosticSink {
  private final Map<StateKey<?>, Object> values = new HashMap<>();
  private final Map<ElementRef, String> references = new IdentityHashMap<>();
  private final Map<IdCounter, Integer> counters = new HashMap<>();
  private final Map<String, Location> ids = new LinkedHashMap<>();
  private final Set<String> ambiguousIds = new HashSet<>();
  private final Map<TransitionKey, Location> transitions = new LinkedHashMap<>();
  private final Map<String, Location> transitionNames = new HashMap<>();
  private final List<Diagnostic> diagnostics = new ArrayList<>();

  /// Generated ids are numbered per scope id and stem, so an explicit scope id and a generated one
  /// in the same namespace share a counter.
  private record IdCounter(String domId, String stem) {}

  public <T> T value(StateKey<T> key) {
    return AuthoringAccess.get().state(key, values);
  }

  public void report(Diagnostic issue) {
    diagnostics.add(issue);
  }

  @Override
  public void report(Location location, String rule, String message, String fix) {
    report(location, rule, message, fix, null);
  }

  void report(
      Location location, String rule, String message, String fix, @Nullable Location first) {
    report(Diagnostic.error(rule, message, fix, location, first));
  }

  /// Binds every ref of one element in `scope` to a single DOM id and registers it. The id comes
  /// from the first named ref, or is generated from the tag; a named ref asking for another id
  /// reports `conflicting-element-id`. A ref already bound in this expansion reports
  /// `duplicate-reference-binding`, and the element keeps that earlier id.
  Location bind(List<ElementRef> refs, ViewScope scope, Location location) {
    String earlier = null;
    for (var ref : refs) {
      var existing = references.get(ref);
      if (existing != null) {
        var first = ambiguousIds.add(existing) ? ids.get(existing) : null;
        report(
            location,
            "duplicate-reference-binding",
            ref + " is bound to more than one element on the same page",
            "Bind this ElementRef once; use a separate reference for the other element.",
            first);
        if (earlier == null) {
          earlier = existing;
        }
      }
    }
    if (earlier != null) {
      for (var ref : refs) {
        references.putIfAbsent(ref, earlier);
      }
      return withDomId(location, earlier);
    }
    String id = null;
    ElementRef named = null;
    for (var ref : refs) {
      var data = AuthoringAccess.get().reference(ref);
      var name = data.name();
      if (name == null) {
        continue;
      }
      var candidate = data.pageLevel() ? name : scope.qualify(name);
      if (id == null) {
        named = ref;
        id = candidate;
      } else if (!candidate.equals(id)) {
        report(
            withDomId(location, id),
            "conflicting-element-id",
            "<"
                + location.tag()
                + "> is bound to "
                + named
                + " and "
                + ref
                + ", which ask for different ids ('"
                + id
                + "' and '"
                + candidate
                + "')",
            "Bind one named ElementRef per element and pass that ref around; extra handles can"
                + " use element.ref() or ElementRef.anonymous().");
      }
    }
    if (id == null) {
      id = scope.qualify(nextId(location.tag(), scope));
    }
    for (var ref : refs) {
      references.put(ref, id);
    }
    var bound = withDomId(location, id);
    var first = ids.putIfAbsent(id, bound);
    if (first != null) {
      ambiguousIds.add(id);
      report(
          bound,
          "duplicate-id",
          "Duplicate DOM id '" + id + "' on the same page",
          "Give each element a distinct ID within its id scope. Keyed lists in one id scope that"
              + " reuse a key share ids: bind a named ElementRef (ElementRef.scoped or"
              + " ElementRef.page) on each list's parent.",
          first);
    }
    return bound;
  }

  private static Location withDomId(Location location, String domId) {
    return new Location(
        location.route(),
        location.page(),
        location.components(),
        location.tag(),
        domId,
        location.source());
  }

  /// The DOM id bound to `ref`, or `null` when it is ambiguous or unbound; an unbound ref is
  /// reported as `unbound-reference`, naming `usage`.
  public @Nullable String boundId(ElementRef ref, Supplier<String> usage, Location location) {
    var id = references.get(ref);
    if (ambiguousIds.contains(id)) {
      return null;
    }
    if (id == null) {
      report(
          location,
          "unbound-reference",
          usage.get() + " references " + ref + ", which is not bound to any element on this page",
          "Bind this reference with .id(ref) on the intended target.");
    }
    return id;
  }

  /// The local id `<prefix>-<n>`, numbered within `scope` so other scopes never shift it.
  String nextId(String prefix, ViewScope scope) {
    // Counted by the sanitized form, since prefixes that sanitize alike give the same ids.
    var stem = Identifiers.sanitizeLocalId(prefix + "-");
    return stem + counters.merge(new IdCounter(scope.domId(), stem), 1, Integer::sum);
  }

  /// Records `key` at `location`, reporting a name another key already uses.
  void registerTransition(TransitionKey key, Location location) {
    var first = transitionNames.putIfAbsent(key.name(), location);
    if (first != null) {
      report(
          location,
          "duplicate-transition-key",
          "Duplicate TransitionKey name '"
              + key.name()
              + "' found on the same page. TransitionKey names must be unique per document.",
          "Give each transitioning element a distinct TransitionKey name.",
          first);
    }
    transitions.putIfAbsent(key, location);
  }

  /// The diagnostics reported so far, in order.
  public List<Diagnostic> diagnostics() {
    return List.copyOf(diagnostics);
  }

  /// Every DOM id bound so far, in order.
  public Set<String> ids() {
    return Collections.unmodifiableSet(ids.keySet());
  }

  /// Each transition key and where it was first used.
  public Map<TransitionKey, Location> transitions() {
    return Collections.unmodifiableMap(transitions);
  }

  /// The bound refs and their DOM ids.
  public Map<ElementRef, String> references() {
    return Collections.unmodifiableMap(references);
  }
}
