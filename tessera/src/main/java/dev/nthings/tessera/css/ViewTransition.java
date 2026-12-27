package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.TransitionKey;
import org.jspecify.annotations.Nullable;

/// Document styles for a native view transition. Change the timing of the browser's morph, or
/// animate the outgoing and incoming snapshots independently. Supply this block to the compiler's
/// `withDocumentStyles` or combine several with [ScopeStyle#viewTransition]. All rules are guarded
/// by [Media#MOTION_SAFE]. These styles do not initiate navigation or create a shared element.
/// Attach the same [TransitionKey] on both routes. The snapshots belong to the document, so using
/// this block in a component's scope throws IllegalStateException.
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
  private final @Nullable CssColor backdrop;
  private final @Nullable BlendMode blend;
  private final @Nullable Timing timing;
  private final @Nullable Animation incoming;
  private final @Nullable Animation outgoing;

  private ViewTransition(
      String name,
      String selector,
      @Nullable CssColor backdrop,
      @Nullable BlendMode blend,
      @Nullable Timing timing,
      @Nullable Animation incoming,
      @Nullable Animation outgoing) {
    this.name = name;
    this.selector = selector;
    this.backdrop = backdrop;
    this.blend = blend;
    this.timing = timing;
    this.incoming = incoming;
    this.outgoing = outgoing;
  }

  /// Targets the document snapshot.
  public static ViewTransition root() {
    return new ViewTransition("root", ":root", null, null, null, null, null);
  }

  /// Targets the shared element with this key, overriding its class timing.
  public static ViewTransition forKey(TransitionKey key) {
    return new ViewTransition(key.name(), ":root", null, null, null, null, null);
  }

  /// Limits the rules to an active view transition type, such as `color-scheme`.
  public ViewTransition during(String type) {
    CssIdent.requirePlain(type);
    if (type.regionMatches(true, 0, "-ua-", 0, 4)) {
      throw new IllegalArgumentException("Reserved view transition type: " + type);
    }
    return new ViewTransition(
        name,
        ":root:active-view-transition-type(" + type + ")",
        backdrop,
        blend,
        timing,
        incoming,
        outgoing);
  }

  /// Paints the backdrop behind all snapshots, visible through gaps between clipped images. The
  /// backdrop belongs to the root transition, so a shared element cannot set it.
  public ViewTransition backdrop(CssColor color) {
    if (!name.equals("root")) {
      throw new IllegalStateException("Only the root view transition has a backdrop");
    }
    return new ViewTransition(name, selector, color, blend, timing, incoming, outgoing);
  }

  /// Sets the blend mode of both snapshots, in place of the `plus-lighter` that the native fades
  /// animate. Use [BlendMode#NORMAL] for a wipe where the old and new images have independent
  /// clipping paths.
  public ViewTransition mixBlendMode(BlendMode mode) {
    return new ViewTransition(name, selector, backdrop, mode, timing, incoming, outgoing);
  }

  /// Adjusts the native transform and fades. Explicit snapshot animations keep their own timing.
  public ViewTransition timing(CssDuration duration, Easing easing) {
    return new ViewTransition(
        name, selector, backdrop, blend, new Timing(duration, easing), incoming, outgoing);
  }

  /// Replaces the native fade of the new snapshot with a timed animation or sequence. The snapshot
  /// holds the first frame before it starts and the last frame after it ends.
  public ViewTransition incoming(Animation animation) {
    return new ViewTransition(
        name, selector, backdrop, blend, timing, animation.forSnapshot(), outgoing);
  }

  /// Replaces the native fade of the old snapshot with a timed animation or sequence. The snapshot
  /// holds the first frame before it starts and the last frame after it ends.
  public ViewTransition outgoing(Animation animation) {
    return new ViewTransition(
        name, selector, backdrop, blend, timing, incoming, animation.forSnapshot());
  }

  @Override
  public void configure(ScopeStyle scope) {
    scope.requireDocument();
    scope.on(
        Media.MOTION_SAFE,
        rules -> {
          var group = selector + "::view-transition-group(" + name + ")";
          var oldView = selector + "::view-transition-old(" + name + ")";
          var newView = selector + "::view-transition-new(" + name + ")";
          if (backdrop != null) {
            rules.select(selector + "::view-transition", s -> s.bg(backdrop));
          }
          if (blend != null) {
            // The native fades animate this property, and only important declarations outrank them.
            var mode = blend.toCss() + " !important";
            rules.select(oldView, s -> s.put(CssProperty.MIX_BLEND_MODE, mode));
            rules.select(newView, s -> s.put(CssProperty.MIX_BLEND_MODE, mode));
          }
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
