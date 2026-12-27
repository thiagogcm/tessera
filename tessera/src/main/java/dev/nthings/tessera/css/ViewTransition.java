package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.TransitionKey;
import org.jspecify.annotations.Nullable;

/// Document styles for a native view transition. Change the timing of the browser's morph, or
/// animate the outgoing and incoming snapshots independently. Supply this block to the compiler's
/// `withDocumentStyles` or combine several with [ScopeStyle#viewTransition]. All rules are guarded
/// by [Media#MOTION_SAFE]. These styles do not initiate navigation or create a shared element.
/// Attach the same [TransitionKey] on both routes.
@CheckReturnValue
public final class ViewTransition implements ScopeBlock {
  private record Timing(CssDuration duration, Easing easing) {
    void apply(Declarations style) {
      style
          .put(CssProperty.ANIMATION_DURATION, duration)
          .put(CssProperty.ANIMATION_TIMING_FUNCTION, easing);
    }
  }

  private final String name;
  private final String selector;
  private final @Nullable Timing timing;
  private final @Nullable Animation incoming;
  private final @Nullable Animation outgoing;

  private ViewTransition(
      String name,
      String selector,
      @Nullable Timing timing,
      @Nullable Animation incoming,
      @Nullable Animation outgoing) {
    this.name = name;
    this.selector = selector;
    this.timing = timing;
    this.incoming = incoming;
    this.outgoing = outgoing;
  }

  /// Targets the document snapshot.
  public static ViewTransition root() {
    return new ViewTransition("root", ":root", null, null, null);
  }

  /// Targets the shared element with this key, overriding its class timing.
  public static ViewTransition forKey(TransitionKey key) {
    return new ViewTransition(key.name(), ":root", null, null, null);
  }

  /// Limits the rules to an active view transition type, such as `color-scheme`.
  public ViewTransition during(String type) {
    CssIdent.requirePlain(type);
    if (type.regionMatches(true, 0, "-ua-", 0, 4)) {
      throw new IllegalArgumentException("Reserved view transition type: " + type);
    }
    return new ViewTransition(
        name, ":root:active-view-transition-type(" + type + ")", timing, incoming, outgoing);
  }

  /// Adjusts the native transform and fades. Explicit snapshot animations keep their own timing.
  public ViewTransition timing(CssDuration duration, Easing easing) {
    return new ViewTransition(name, selector, new Timing(duration, easing), incoming, outgoing);
  }

  /// Replaces the native fade of the new snapshot with a timed animation or sequence.
  public ViewTransition incoming(Animation animation) {
    return new ViewTransition(name, selector, timing, animation.forSnapshot(), outgoing);
  }

  /// Replaces the native fade of the old snapshot with a timed animation or sequence.
  public ViewTransition outgoing(Animation animation) {
    return new ViewTransition(name, selector, timing, incoming, animation.forSnapshot());
  }

  @Override
  public void configure(ScopeStyle scope) {
    scope.on(
        Media.MOTION_SAFE,
        rules -> {
          var group = selector + "::view-transition-group(" + name + ")";
          var oldView = selector + "::view-transition-old(" + name + ")";
          var newView = selector + "::view-transition-new(" + name + ")";
          if (timing != null) {
            rules.select(group, timing::apply);
            if (incoming == null) {
              rules.select(newView, timing::apply);
            }
            if (outgoing == null) {
              rules.select(oldView, timing::apply);
            }
          }
          if (incoming != null) {
            rules.select(newView, s -> s.animation(incoming));
          }
          if (outgoing != null) {
            rules.select(oldView, s -> s.animation(outgoing));
          }
        });
  }
}
