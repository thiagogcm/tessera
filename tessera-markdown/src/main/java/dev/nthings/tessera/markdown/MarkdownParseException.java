package dev.nthings.tessera.markdown;

import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Location;
import dev.nthings.tessera.diagnostic.SourceLocation;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Front matter that cannot be read, found before a page is available for compilation.
public final class MarkdownParseException extends IllegalArgumentException {
  private static final long serialVersionUID = 1L;
  private final Diagnostic diagnostic;

  MarkdownParseException(
      String message, String fix, SourceLocation source, @Nullable Throwable cause) {
    this(
        Diagnostic.error(
            "markdown-front-matter",
            message,
            fix,
            new Location(null, null, List.of(), "", null, source),
            null),
        cause);
  }

  private MarkdownParseException(Diagnostic diagnostic, @Nullable Throwable cause) {
    super(diagnostic.format(), cause);
    this.diagnostic = diagnostic;
  }

  public Diagnostic diagnostic() {
    return diagnostic;
  }
}
