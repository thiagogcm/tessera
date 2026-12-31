package dev.nthings.tessera.internal.diagnostic;

import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.diagnostic.SourceLocation.CallSite;
import java.util.HashMap;
import java.util.Map;
import java.util.function.ToIntFunction;
import org.jspecify.annotations.Nullable;

/// Runtime for instrumented Web Images. The compiler replaces only enabled() in a private copy. All
/// other references in a normal build are behind that constant.
public final class WebImageCapture {
  private WebImageCapture() {}

  public static boolean enabled() {
    return false;
  }

  /// The development overlay adds this slot to plots and declarations. Metadata lives exactly as
  /// long as the object, even when a prepared view survives many render turns.
  public interface Local {
    @Nullable Object tesseraMetadata();

    void tesseraMetadata(Object value);
  }

  public static Local local(Object owner) {
    if (owner instanceof Local local) {
      return local;
    }
    throw new IllegalStateException(
        "Missing Web Image source overlay for " + owner.getClass().getName());
  }

  private static final class State {
    static final Map<Integer, CallSite> SITES = new HashMap<>();
    static final SourceCapture.Tracking CAPTURE =
        new SourceCapture.Tracking(WebImageCapture::current);
    // A suspended Java task must not lend its application caller to the next browser callback.
    static final ThreadLocal<@Nullable SourceLocation> FRAME = new ThreadLocal<>();
    static final Map<CallSite, String> REFERENCES = new HashMap<>();
    static @Nullable ToIntFunction<String> index;
  }

  public static void publish(ToIntFunction<String> index) {
    State.index = index;
  }

  static String reference(CallSite site) {
    var index = State.index;
    if (index == null) {
      return SourceAttributes.descriptor(site);
    }
    return State.REFERENCES.computeIfAbsent(
        site, s -> "@" + index.applyAsInt(SourceAttributes.descriptor(s)));
  }

  public static SourceCapture capture() {
    return State.CAPTURE;
  }

  public static @Nullable SourceLocation current() {
    return State.FRAME.get();
  }

  public static void restore(@Nullable SourceLocation frame) {
    State.FRAME.set(frame);
  }

  /// Called immediately before an authoring instruction. Each method saves its incoming frame in a
  /// local, so the next call in a catch block also starts from the correct parent.
  public static void enter(
      @Nullable SourceLocation parent,
      int id,
      String type,
      String member,
      String file,
      int line,
      boolean renderer) {
    var site = State.SITES.get(id);
    if (site == null) {
      site = new CallSite(type, member, file, line);
      State.SITES.put(id, site);
    }
    var provenance = parent == null ? null : parent.provenance();
    var app = provenance == null ? null : provenance.application();
    restore(
        renderer
            ? SourceProvenance.tracked(app, site, provenance == null ? null : provenance.caller())
            : SourceProvenance.tracked(site, null, app));
  }
}
