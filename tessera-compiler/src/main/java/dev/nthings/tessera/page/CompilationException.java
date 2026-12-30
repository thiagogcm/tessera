package dev.nthings.tessera.page;

import dev.nthings.tessera.diagnostic.Diagnostic;
import java.util.List;
import java.util.stream.Collectors;

/// Authoring errors found while compiling a page or site. Compilation collects every independent
/// error and warning in the failing stage before throwing, and no HTML is emitted. The message
/// lists each [Diagnostic#format()].
public final class CompilationException extends RuntimeException {

  private static final long serialVersionUID = 1L;
  private final Diagnostic[] diagnostics;

  public CompilationException(List<Diagnostic> diagnostics) {
    super(format(diagnostics));
    this.diagnostics = diagnostics.toArray(Diagnostic[]::new);
  }

  /// Includes warnings from completed stages. Site compilation stops at the first failing stage and
  /// orders page diagnostics by route declaration.
  public List<Diagnostic> diagnostics() {
    return List.of(diagnostics);
  }

  private static String format(List<Diagnostic> diagnostics) {
    long errors =
        diagnostics.stream().filter(d -> d.severity() == Diagnostic.Severity.ERROR).count();
    long warnings = diagnostics.size() - errors;
    return "Compilation failed with "
        + errors
        + (errors == 1 ? " error" : " errors")
        + (warnings == 0 ? "" : " and " + warnings + (warnings == 1 ? " warning" : " warnings"))
        + ":\n"
        + diagnostics.stream().map(Diagnostic::format).collect(Collectors.joining("\n"));
  }
}
