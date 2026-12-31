package dev.nthings.tessera.internal.diagnostic;

import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import dev.nthings.tessera.diagnostic.SourceLocation.Provenance;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Compiler-facing: binds the source capture for one expansion turn, and combines the call sites it
/// records. Elements read their call site from here when they are created.
public final class SourceProvenance {

  private static final ScopedValue<SourceCapture> CAPTURE = ScopedValue.newInstance();

  private SourceProvenance() {}

  /// Whether the library package `pkg` draws content on behalf of an application, so its call sites
  /// name the renderer of an element.
  public static boolean renderer(String pkg) {
    return pkg.equals("dev.nthings.tessera.visualization")
        || pkg.equals("dev.nthings.tessera.components")
        || pkg.equals("dev.nthings.tessera.document.components");
  }

  /// Compiler-facing: runs `work` with `capture` bound as the current source capture.
  public static <T> T with(SourceCapture capture, Supplier<T> work) {
    return ScopedValue.where(CAPTURE, capture).call(work::get);
  }

  /// Compiler-facing: the capture bound to this turn, or [SourceCapture#NONE].
  public static SourceCapture current() {
    return WebImageCapture.enabled()
        ? WebImageCapture.capture()
        : CAPTURE.orElse(SourceCapture.NONE);
  }

  /// Compiler-facing: the call site for an element built now, or `null` when tracking is off.
  public static @Nullable SourceLocation capture() {
    return current().capture();
  }

  /// The location of an element made at `application`, or by the library at `renderer`, one of
  /// which is known.
  public static SourceLocation tracked(
      @Nullable CallSite application, @Nullable CallSite renderer, @Nullable CallSite caller) {
    var site = application != null ? application : Objects.requireNonNull(renderer);
    return at(site, new Provenance(application, renderer, null, null, caller, null), null);
  }

  /// `source` at the call that wrote a style, even inside a shared helper.
  public static SourceLocation declaration(SourceLocation source) {
    var provenance = source.provenance();
    var writer = provenance == null ? null : provenance.renderer();
    return provenance == null || writer == null
        ? source
        : at(writer, provenance, source.contentOrigin());
  }

  /// `source` with the call that made the geometry it draws.
  public static SourceLocation withDimensions(SourceLocation source, CallSite dimensions) {
    var provenance = source.provenance();
    if (provenance == null) {
      return source;
    }
    return new SourceLocation(
        source.file(),
        source.line(),
        source.column(),
        new Provenance(
            provenance.application(),
            provenance.renderer(),
            dimensions,
            provenance.placement(),
            provenance.caller(),
            provenance.placementCaller()),
        source.contentOrigin());
  }

  /// `source` placed at `use`, the component or wrapper around it, unless it records an explicit
  /// placement.
  public static SourceLocation inContext(SourceLocation source, @Nullable SourceLocation use) {
    var provenance = source.provenance();
    return provenance != null && provenance.placement() != null ? source : placedAt(source, use);
  }

  /// `source` placed at `use`, replacing an earlier placement and keeping the original definition.
  public static SourceLocation placedAt(SourceLocation source, @Nullable SourceLocation use) {
    var provenance = source.provenance();
    var user = use == null ? null : use.provenance();
    var placement = user == null ? null : user.application();
    if (provenance == null || user == null || placement == null) {
      return source;
    }
    var application = provenance.application();
    return at(
        application == null ? placement : application,
        new Provenance(
            application,
            provenance.renderer(),
            provenance.dimensions(),
            placement,
            provenance.caller(),
            user.caller()),
        source.contentOrigin());
  }

  private static SourceLocation at(
      CallSite site, Provenance provenance, @Nullable ContentOrigin origin) {
    return new SourceLocation(site.file(), site.line(), 0, provenance, origin);
  }
}
