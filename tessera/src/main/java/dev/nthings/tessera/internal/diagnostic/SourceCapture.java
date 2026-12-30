package dev.nthings.tessera.internal.diagnostic;

import dev.nthings.tessera.diagnostic.SourceLocation;
import java.util.IdentityHashMap;
import org.jspecify.annotations.Nullable;

/// Compiler-facing: captures the authoring call site of an element. Supplied by
/// `inspect.SourceTracking` on the JVM or by an instrumented Web Image.
@FunctionalInterface
public interface SourceCapture {

  /// Captures nothing. Used while source tracking is off.
  SourceCapture NONE = () -> null;

  /// Compiler-facing: the call site of the element being built, or `null` if none is known.
  @Nullable SourceLocation capture();

  /// Geometry is a value object. Track individual instances, including equal plots, for this
  /// authoring turn only. Site compilation can expand different pages in parallel.
  final class Tracking implements SourceCapture {
    private final IdentityHashMap<Object, SourceLocation.CallSite> dimensions =
        new IdentityHashMap<>();
    private final SourceCapture sites;

    public Tracking(SourceCapture sites) {
      this.sites = sites;
    }

    @Override
    public @Nullable SourceLocation capture() {
      return sites.capture();
    }

    public void remember(Object plot) {
      var location = capture();
      var provenance = location == null ? null : location.provenance();
      var application = provenance == null ? null : provenance.application();
      if (application != null) {
        if (WebImageCapture.enabled()) {
          WebImageCapture.local(plot).tesseraMetadata(application);
        } else {
          synchronized (dimensions) {
            dimensions.put(plot, application);
          }
        }
      }
    }

    public SourceLocation.@Nullable CallSite dimensions(Object plot) {
      if (WebImageCapture.enabled()) {
        return (SourceLocation.CallSite) WebImageCapture.local(plot).tesseraMetadata();
      }
      synchronized (dimensions) {
        return dimensions.get(plot);
      }
    }
  }
}
