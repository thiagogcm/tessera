package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Diagnostic.Severity;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.internal.diagnostic.DiagnosticSink;
import dev.nthings.tessera.internal.engine.ViewState;
import dev.nthings.tessera.page.CompilationException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/// The compiler grants exceptions by handle, never by filename or by Java tracking information.
public final class WarningPolicy {
  public static final WarningPolicy STRICT = new WarningPolicy(Map.of());

  private final Map<ContentOrigin, Set<String>> grants;

  private WarningPolicy(Map<ContentOrigin, Set<String>> grants) {
    this.grants = grants;
  }

  public WarningPolicy with(ContentOrigin origin, EditorialRule rule) {
    var updated = new HashMap<>(grants);
    var rules = new HashSet<>(grants.getOrDefault(Objects.requireNonNull(origin), Set.of()));
    rules.add(rule.code());
    updated.put(origin, Set.copyOf(rules));
    return new WarningPolicy(Map.copyOf(updated));
  }

  /// Only the built-in document validator can issue an editorial warning. For example, a component
  /// reporting an application error with the same code stays strict.
  DiagnosticSink documentValidator(ViewState state) {
    if (grants.isEmpty()) {
      return state;
    }
    return (location, rule, message, fix) -> {
      var source = location.source();
      var origin = source == null ? null : source.contentOrigin();
      if (origin != null && grants.getOrDefault(origin, Set.of()).contains(rule)) {
        state.report(new Diagnostic(rule, message, fix, location, null, Severity.WARNING));
      } else {
        state.report(location, rule, message, fix);
      }
    };
  }

  public static void requireNoErrors(List<Diagnostic> diagnostics) {
    for (var issue : diagnostics) {
      if (issue.severity() == Severity.ERROR) {
        throw new CompilationException(diagnostics);
      }
    }
  }
}
