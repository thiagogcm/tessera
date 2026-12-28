package dev.nthings.tessera.diagnostic;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// One group of declarations in emission order. The path lists enclosing selectors and conditions
/// from outside in, relative to the utility class, component scope or document. An empty path is
/// the rule itself. Trusted stylesheet fragments are opaque and have only `rawCss`.
public record StyleRule(
    List<String> path, List<Declaration> declarations, @Nullable String rawCss) {
  public StyleRule {
    path = List.copyOf(path);
    declarations = List.copyOf(declarations);
  }

  /// A property write. Each entry in `replaced` was removed by this write, either because the
  /// property was written again or because this write covers it. Each retains its own history. The
  /// source is absent for built-in defaults and styles authored outside the inspection.
  public record Declaration(
      String property, String value, @Nullable SourceLocation source, List<Declaration> replaced) {
    public Declaration {
      replaced = List.copyOf(replaced);
    }
  }
}
