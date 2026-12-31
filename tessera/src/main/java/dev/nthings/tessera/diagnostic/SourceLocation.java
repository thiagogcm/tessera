package dev.nthings.tessera.diagnostic;

import java.io.Serializable;
import org.jspecify.annotations.Nullable;

/// One-based source position. A zero column means only a line is known. Imported content may carry
/// a host-defined [ContentOrigin]. Its coordinates stay out of the published page.
public record SourceLocation(
    String file,
    int line,
    int column,
    @Nullable Provenance provenance,
    @Nullable ContentOrigin contentOrigin)
    implements Serializable {

  /// A call in a class file with a SourceFile and a line number. The type is its binary name.
  public record CallSite(String type, String member, String file, int line)
      implements Serializable {}

  /// The application call that produced the element and, when present, the shared library
  /// implementation, plot geometry and separate use of a prepared object. Each application site
  /// keeps its caller so two uses through the same helper remain distinguishable.
  public record Provenance(
      @Nullable CallSite application,
      @Nullable CallSite renderer,
      @Nullable CallSite dimensions,
      @Nullable CallSite placement,
      @Nullable CallSite caller,
      @Nullable CallSite placementCaller)
      implements Serializable {}

  /// A position in a file, with no Java call or content origin behind it.
  public static SourceLocation diagnostic(String file, int line, int column) {
    return new SourceLocation(file, line, column, null, null);
  }

  @Override
  public String toString() {
    return file + ":" + line + (column == 0 ? "" : ":" + column);
  }
}
