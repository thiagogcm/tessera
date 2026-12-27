package dev.nthings.tessera.markdown;

import dev.nthings.tessera.diagnostic.Diagnostic;

/// A parse failure before a page is available for compilation.
public final class MarkdownParseException extends IllegalArgumentException {
  private static final long serialVersionUID = 1L;
  private final Diagnostic diagnostic;

  MarkdownParseException(Diagnostic diagnostic, Throwable cause) {
    super(diagnostic.format(), cause);
    this.diagnostic = diagnostic;
  }

  public Diagnostic diagnostic() {
    return diagnostic;
  }
}
