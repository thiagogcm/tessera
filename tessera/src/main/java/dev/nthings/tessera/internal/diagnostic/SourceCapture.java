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
    private final IdentityHashMap<Object, SourceLocation.Site> dimensions = new IdentityHashMap<>();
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
      var origin = location == null ? null : location.origin();
      var application = origin == null ? null : origin.application();
      if (application != null) {
        if (ImageCapture.enabled()) {
          ImageCapture.local(plot).tesseraMetadata(application);
        } else {
          synchronized (dimensions) {
            dimensions.put(plot, application);
          }
        }
      }
    }

    public SourceLocation.@Nullable Site dimensions(Object plot) {
      if (ImageCapture.enabled()) {
        return (SourceLocation.Site) ImageCapture.local(plot).tesseraMetadata();
      }
      synchronized (dimensions) {
        return dimensions.get(plot);
      }
    }
  }
}
