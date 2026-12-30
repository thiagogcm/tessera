package dev.nthings.tessera.diagnostic;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.internal.diagnostic.SourceProvenance;
import java.io.Serializable;
import java.util.function.Supplier;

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

  /// For custom importers, build and place an element or component with its source position.
  /// Positions are one-based. A zero column means that only a line is known.
  public Element at(String file, int line, int column, Supplier<? extends IntoElement> build) {
    if (file.isBlank() || line < 1 || column < 0) {
      throw new IllegalArgumentException(
          "Expected a filename, a positive line and a nonnegative column");
    }
    var source = new SourceLocation(file, line, column, null, this);
    return SourceProvenance.with(() -> source, () -> build.get().intoElement());
  }
}
