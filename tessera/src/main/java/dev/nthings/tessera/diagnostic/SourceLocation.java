package dev.nthings.tessera.diagnostic;

import java.io.Serializable;

/// One-based source position. A zero column means the parser or runtime supplied only a line. Only
/// explicit Java source tracking makes a location visible in HTML.
public record SourceLocation(String file, int line, int column, boolean emitInHtml)
    implements Serializable {

  public static SourceLocation diagnostic(String file, int line, int column) {
    return new SourceLocation(file, line, column, false);
  }

  public static SourceLocation tracked(String file, int line) {
    return new SourceLocation(file, line, 0, true);
  }

  @Override
  public String toString() {
    return file + ":" + line + (column == 0 ? "" : ":" + column);
  }
}
