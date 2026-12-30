package dev.nthings.tessera.diagnostic;

import java.io.Serializable;
import org.jspecify.annotations.Nullable;

/// One-based source position. A zero column means only a line is known. Imported content may carry
/// a host-defined [ContentOrigin]. Its coordinates stay out of the published page.
public record SourceLocation(
    String file,
    int line,
    int column,
    @Nullable Origin origin,
    @Nullable ContentOrigin contentOrigin)
    implements Serializable {

  /// A call in a class file with a SourceFile and a line number. The type is its binary name.
  public record Site(String type, String member, String file, int line) implements Serializable {}

  /// The application call that produced the element and, when present, the shared library
  /// implementation, plot geometry and separate use of a prepared object. Each application site
  /// keeps its caller so two uses through the same helper remain distinguishable.
  public record Origin(
      @Nullable Site application,
      @Nullable Site renderer,
      @Nullable Site dimensions,
      @Nullable Site placement,
      @Nullable Site caller,
      @Nullable Site placementCaller)
      implements Serializable {}

  public static SourceLocation diagnostic(String file, int line, int column) {
    return new SourceLocation(file, line, column, null, null);
  }

  public static SourceLocation tracked(
      @Nullable Site application, @Nullable Site renderer, @Nullable Site caller) {
    var site = application != null ? application : java.util.Objects.requireNonNull(renderer);
    return new SourceLocation(
        site.file(),
        site.line(),
        0,
        new Origin(application, renderer, null, null, caller, null),
        null);
  }

  /// Use the actual writer for CSS diagnostics, even inside a shared helper.
  public SourceLocation declaration() {
    var writer = origin == null ? null : origin.renderer();
    if (writer == null) {
      return this;
    }
    return new SourceLocation(writer.file(), writer.line(), 0, origin, contentOrigin);
  }

  public SourceLocation withDimensions(Site dimensions) {
    if (origin == null) {
      return this;
    }
    return new SourceLocation(
        file,
        line,
        column,
        new Origin(
            origin.application(),
            origin.renderer(),
            dimensions,
            origin.placement(),
            origin.caller(),
            origin.placementCaller()),
        contentOrigin);
  }

  /// A component or wrapper supplies context only when no explicit placement was recorded.
  public SourceLocation inContext(@Nullable SourceLocation use) {
    return origin != null && origin.placement() != null ? this : placedAt(use);
  }

  /// A new application copy keeps the original definition and replaces an intermediate use.
  public SourceLocation placedAt(@Nullable SourceLocation use) {
    if (origin == null || use == null || use.origin == null) {
      return this;
    }
    var placement = use.origin.application();
    if (placement == null) {
      return this;
    }
    var application = origin.application();
    var primary = application == null ? placement : application;
    return new SourceLocation(
        primary.file(),
        primary.line(),
        0,
        new Origin(
            origin.application(),
            origin.renderer(),
            origin.dimensions(),
            placement,
            origin.caller(),
            use.origin.caller()),
        contentOrigin);
  }

  @Override
  public String toString() {
    return file + ":" + line + (column == 0 ? "" : ":" + column);
  }
}
