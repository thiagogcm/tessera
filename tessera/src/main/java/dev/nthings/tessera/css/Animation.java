package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;

/// Plays [Keyframes] on an element, applied with [Styled#animation(Animation)]. Every animation
/// applies only under `prefers-reduced-motion: no-preference` ([Media#MOTION_SAFE]), and using one
/// registers its keyframes in the stylesheet. The value is immutable: [#along],
/// [#staggerBySiblingIndex] and the other modifiers return a new one.
///
/// Timelines:
///
/// - [#of]: plays once over a duration when the style applies.
/// - [#enterViewport]: progress into the viewport. Scrolling back reverses it.
/// - [#leaveViewport]: follows the element's progress out of the viewport, and keeps the end state.
/// - [#revealOnce]: plays once, over 0.5s, the first time the element scrolls into view.
/// - [#scrollProgress]: follows the scroll position of the whole page.
/// - [#ownScroll]: follows the scroll position of the element itself.
@CheckReturnValue
public final class Animation {

  private enum Timeline {
    TIME,
    VIEW_ENTRY,
    VIEW_EXIT,
    ONCE_IN_VIEW,
    ROOT_SCROLL,
    OWN_SCROLL
  }

  private final Keyframes keyframes;
  private final Timeline timeline;

  /// The duration, easing and fill mode, as the `animation` shorthand takes them.
  private final String timing;

  private final TimelineAxis axis;
  private final int staggerMilliseconds;

  private Animation(
      Keyframes keyframes,
      Timeline timeline,
      String timing,
      TimelineAxis axis,
      int staggerMilliseconds) {
    if (keyframes.isEmpty()) {
      throw new IllegalArgumentException("Keyframes '" + keyframes.name() + "' have no steps");
    }
    this.keyframes = keyframes;
    this.timeline = timeline;
    this.timing = timing;
    this.axis = axis;
    this.staggerMilliseconds = staggerMilliseconds;
  }

  private static Animation on(Keyframes keyframes, Timeline timeline, String timing) {
    return new Animation(keyframes, timeline, timing, TimelineAxis.BLOCK, 0);
  }

  /// Plays `keyframes` once over `duration` with `easing`, starting when the style applies. Throws
  /// IllegalArgumentException if `keyframes` has no steps.
  public static Animation of(Keyframes keyframes, CssDuration duration, Easing easing) {
    return on(keyframes, Timeline.TIME, duration.toCss() + " " + easing.toCss());
  }

  /// Drives `keyframes` by the element's progress into the viewport along the block axis
  /// (`animation-timeline: view()`, entry range). Before the element arrives it holds the first
  /// keyframe, and scrolling back reverses the animation. Throws IllegalArgumentException if
  /// `keyframes` has no steps.
  public static Animation enterViewport(Keyframes keyframes) {
    return on(keyframes, Timeline.VIEW_ENTRY, "auto linear backwards");
  }

  /// Drives `keyframes` by the element's progress out of the viewport along the block axis (exit
  /// range), holding the last keyframe after it leaves. Throws IllegalArgumentException if
  /// `keyframes` has no steps.
  public static Animation leaveViewport(Keyframes keyframes) {
    return on(keyframes, Timeline.VIEW_EXIT, "auto linear forwards");
  }

  /// Plays `keyframes` once, over 0.5s with `ease-out`, the first time any part of the element
  /// scrolls into view (a CSS scroll trigger; an element visible on load plays immediately). It is
  /// time-based, so it does not follow or reverse with the scroll position. Throws
  /// IllegalArgumentException if `keyframes` has no steps.
  public static Animation revealOnce(Keyframes keyframes) {
    return on(keyframes, Timeline.ONCE_IN_VIEW, "0.5s ease-out both");
  }

  /// Drives `keyframes` by the scroll position of the page along the block axis
  /// (`animation-timeline: scroll(root)`), from the top to the bottom. Throws
  /// IllegalArgumentException if `keyframes` has no steps.
  public static Animation scrollProgress(Keyframes keyframes) {
    return on(keyframes, Timeline.ROOT_SCROLL, "auto linear");
  }

  /// Drives `keyframes` by the scroll position of the animated element itself along the block axis
  /// (`animation-timeline: scroll(self)`), such as a shadow that leaves at the end of a wide table.
  /// While the element has nothing to scroll, the animation has no effect. Throws
  /// IllegalArgumentException if `keyframes` has no steps.
  public static Animation ownScroll(Keyframes keyframes) {
    return on(keyframes, Timeline.OWN_SCROLL, "auto linear");
  }

  /// The same animation tracking `timelineAxis` instead of the block axis. Throws
  /// IllegalStateException for a time-based animation from [#of], which has no scroll axis.
  public Animation along(TimelineAxis timelineAxis) {
    if (timeline == Timeline.TIME) {
      throw new IllegalStateException("A time-based animation has no scroll axis");
    }
    return new Animation(keyframes, timeline, timing, timelineAxis, staggerMilliseconds);
  }

  /// The same animation delayed by `stepMilliseconds` times the element's position among its
  /// siblings, so the first sibling starts at once and later ones cascade. Throws
  /// IllegalArgumentException if `stepMilliseconds` is negative.
  public Animation staggerBySiblingIndex(int stepMilliseconds) {
    if (stepMilliseconds < 0) {
      throw new IllegalArgumentException("stepMilliseconds must be >= 0");
    }
    return new Animation(keyframes, timeline, timing, axis, stepMilliseconds);
  }

  Keyframes keyframes() {
    return keyframes;
  }

  /// Writes the animation declarations to `style`, without the reduced-motion guard.
  void writeTo(Declarations style) {
    style.put(CssProperty.ANIMATION, keyframes.name() + " " + timing);
    switch (timeline) {
      case TIME -> {}
      case VIEW_ENTRY -> viewRange(style, "entry");
      case VIEW_EXIT -> viewRange(style, "exit");
      case ONCE_IN_VIEW -> {
        var view = axis == TimelineAxis.BLOCK ? "view()" : "view(" + axis.toCss() + ")";
        style
            .put(CssProperty.TIMELINE_TRIGGER, "--tessera-reveal " + view + " cover 0% cover 100%")
            .put(CssProperty.ANIMATION_TRIGGER, "--tessera-reveal play-once");
      }
      case ROOT_SCROLL ->
          style.put(CssProperty.ANIMATION_TIMELINE, "scroll(root " + axis.toCss() + ")");
      case OWN_SCROLL ->
          style.put(CssProperty.ANIMATION_TIMELINE, "scroll(self " + axis.toCss() + ")");
    }
    if (staggerMilliseconds > 0) {
      style.put(
          CssProperty.ANIMATION_DELAY,
          "calc((sibling-index() - 1) * " + staggerMilliseconds + "ms)");
    }
  }

  private void viewRange(Declarations style, String phase) {
    style
        .put(CssProperty.ANIMATION_TIMELINE, "view(" + axis.toCss() + ")")
        .put(CssProperty.ANIMATION_RANGE, phase + " 0% " + phase + " 100%");
  }
}
