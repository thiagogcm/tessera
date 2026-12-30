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

  public static SourceLocation diagnostic(String file, int line, int column) {
    return new SourceLocation(file, line, column, null, null);
  }

  public static SourceLocation tracked(
      @Nullable CallSite application, @Nullable CallSite renderer, @Nullable CallSite caller) {
    var site = application != null ? application : java.util.Objects.requireNonNull(renderer);
    return new SourceLocation(
        site.file(),
        site.line(),
        0,
        new Provenance(application, renderer, null, null, caller, null),
        null);
  }

  /// Use the actual writer for CSS diagnostics, even inside a shared helper.
  public SourceLocation declaration() {
    var writer = provenance == null ? null : provenance.renderer();
    if (writer == null) {
      return this;
    }
    return new SourceLocation(writer.file(), writer.line(), 0, provenance, contentOrigin);
  }

  public SourceLocation withDimensions(CallSite dimensions) {
    if (provenance == null) {
      return this;
    }
    return new SourceLocation(
        file,
        line,
        column,
        new Provenance(
            provenance.application(),
            provenance.renderer(),
            dimensions,
            provenance.placement(),
            provenance.caller(),
            provenance.placementCaller()),
        contentOrigin);
  }

  /// A component or wrapper supplies context only when no explicit placement was recorded.
  public SourceLocation inContext(@Nullable SourceLocation use) {
    return provenance != null && provenance.placement() != null ? this : placedAt(use);
  }

  /// A new application copy keeps the original definition and replaces an intermediate use.
  public SourceLocation placedAt(@Nullable SourceLocation use) {
    if (provenance == null || use == null || use.provenance == null) {
      return this;
    }
    var placement = use.provenance.application();
    if (placement == null) {
      return this;
    }
    var application = provenance.application();
    var primary = application == null ? placement : application;
    return new SourceLocation(
        primary.file(),
        primary.line(),
        0,
        new Provenance(
            provenance.application(),
            provenance.renderer(),
            provenance.dimensions(),
            placement,
            provenance.caller(),
            use.provenance.caller()),
        contentOrigin);
  }

  @Override
  public String toString() {
    return file + ":" + line + (column == 0 ? "" : ":" + column);
  }
}
