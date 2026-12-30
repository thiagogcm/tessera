package dev.nthings.tessera.diagnostic;

import java.io.Serializable;

/// An application-defined source of imported content. Keep the same handle for the importer and the
/// compiler. Two origins with the same label are distinct. Neither a filename nor content read from
/// a file can grant a warning policy.
public final class ContentOrigin implements Serializable {
  private static final long serialVersionUID = 1L;
  private final String name;

  private ContentOrigin(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("An origin needs a name");
    }
    this.name = name;
  }

  /// Creates a fresh handle. The name identifies this source in diagnostics.
  public static ContentOrigin named(String name) {
    return new ContentOrigin(name);
  }

  public String name() {
    return name;
  }

  /// A position in this source. Positions are one-based. A zero column means that only a line is
  /// known. A custom importer builds each element at its position with
  /// [dev.nthings.tessera.core.Elements#at].
  public SourceLocation at(String file, int line, int column) {
    if (file.isBlank() || line < 1 || column < 0) {
      throw new IllegalArgumentException(
          "Expected a filename, a positive line and a nonnegative column");
    }
    return new SourceLocation(file, line, column, null, this);
  }
}
