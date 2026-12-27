package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.StringJoiner;

/// Plays [Keyframes] on an element under [Media#MOTION_SAFE]. Chain timed animations with [#then],
/// or pass several to [Styled#animation(Animation, Animation...)] to play them together. Each
/// modifier returns a new value. Keep the resting state visible even without animations.
@CheckReturnValue
public final class Animation {

  /// Which endpoint styles apply outside the active interval.
  public enum Fill implements CssKeyword {
    NONE,
    BACKWARDS,
    FORWARDS,
    BOTH
  }

  private enum Timeline {
    TIME,
    VIEW_ENTRY,
    VIEW_EXIT,
    ONCE_IN_VIEW,
    ROOT_SCROLL,
    OWN_SCROLL
  }

  private record Step(
      Keyframes keyframes, String duration, String easing, Fill fill, String delay) {
    Step {
      if (keyframes.isEmpty()) {
        throw new IllegalArgumentException("Keyframes '" + keyframes.name() + "' have no steps");
      }
    }

    String shorthand() {
      return keyframes.name()
          + " "
          + duration
          + " "
          + easing
          + (fill == Fill.NONE ? "" : " " + fill.toCss());
    }
  }

  private final List<Step> steps;
  private final Timeline timeline;
  private final TimelineAxis axis;
  private final int staggerMilliseconds;

  private Animation(
      List<Step> steps, Timeline timeline, TimelineAxis axis, int staggerMilliseconds) {
    this.steps = steps;
    this.timeline = timeline;
    this.axis = axis;
    this.staggerMilliseconds = staggerMilliseconds;
  }

  private static Animation on(
      Keyframes keyframes, Timeline timeline, String duration, String easing, Fill fill) {
    return new Animation(
        List.of(new Step(keyframes, duration, easing, fill, "")), timeline, TimelineAxis.BLOCK, 0);
  }

  /// Plays once when the style applies. Throws IllegalArgumentException for empty keyframes.
  public static Animation of(Keyframes keyframes, CssDuration duration, Easing easing) {
    return on(keyframes, Timeline.TIME, duration.toCss(), easing.toCss(), Fill.NONE);
  }

  /// Follows viewport entry along the block axis and holds the first frame before entry.
  public static Animation enterViewport(Keyframes keyframes) {
    return on(keyframes, Timeline.VIEW_ENTRY, "auto", "linear", Fill.BACKWARDS);
  }

  /// Follows viewport exit along the block axis and holds the last frame after exit.
  public static Animation leaveViewport(Keyframes keyframes) {
    return on(keyframes, Timeline.VIEW_EXIT, "auto", "linear", Fill.FORWARDS);
  }

  /// Plays once over 0.5s with ease-out when any part of the element first comes into view.
  public static Animation revealOnce(Keyframes keyframes) {
    return on(keyframes, Timeline.ONCE_IN_VIEW, "0.5s", "ease-out", Fill.BOTH);
  }

  /// Tracks the page's scroll position along the block axis.
  public static Animation scrollProgress(Keyframes keyframes) {
    return on(keyframes, Timeline.ROOT_SCROLL, "auto", "linear", Fill.NONE);
  }

  /// Tracks the animated element's own scroll position along the block axis.
  public static Animation ownScroll(Keyframes keyframes) {
    return on(keyframes, Timeline.OWN_SCROLL, "auto", "linear", Fill.NONE);
  }

  /// Plays the next sequence after this one finishes, including each step's delay. Steps retain
  /// their fill modes. Apply a sibling stagger to the finished sequence. Scroll timelines and
  /// staggered inputs have no fixed end time and throw IllegalStateException.
  public Animation then(Animation next) {
    if (timeline != Timeline.TIME
        || next.timeline != Timeline.TIME
        || staggerMilliseconds != 0
        || next.staggerMilliseconds != 0) {
      throw new IllegalStateException("Sequence timed animations before applying a stagger");
    }
    var sequence = new ArrayList<>(steps);
    sequence.addAll(next.steps);
    return new Animation(List.copyOf(sequence), timeline, axis, 0);
  }

  /// Sets the wait before the first step of a timed sequence or a one-shot reveal.
  public Animation delay(CssDuration delay) {
    if (timeline != Timeline.TIME && timeline != Timeline.ONCE_IN_VIEW) {
      throw new IllegalStateException("Scroll-driven animations use progress instead of delays");
    }
    var first = steps.getFirst();
    var result = new ArrayList<>(steps);
    result.set(
        0, new Step(first.keyframes, first.duration, first.easing, first.fill, delay.toCss()));
    return new Animation(List.copyOf(result), timeline, axis, staggerMilliseconds);
  }

  /// Sets the fill mode of each step. A later backwards fill can mask an earlier animation of the
  /// same property.
  public Animation fill(Fill fill) {
    return new Animation(
        steps.stream()
            .map(s -> new Step(s.keyframes, s.duration, s.easing, fill, s.delay))
            .toList(),
        timeline,
        axis,
        staggerMilliseconds);
  }

  /// Follows the supplied scroll axis. Throws IllegalStateException for timed sequences.
  public Animation along(TimelineAxis timelineAxis) {
    if (timeline == Timeline.TIME) {
      throw new IllegalStateException("A time-based animation has no scroll axis");
    }
    return new Animation(steps, timeline, timelineAxis, staggerMilliseconds);
  }

  /// Offsets the whole sequence by the zero-based sibling index times a nonnegative step.
  public Animation staggerBySiblingIndex(int stepMilliseconds) {
    if (stepMilliseconds < 0) {
      throw new IllegalArgumentException("stepMilliseconds must be >= 0");
    }
    return new Animation(steps, timeline, axis, stepMilliseconds);
  }

  private String timelineCss() {
    return switch (timeline) {
      case TIME, ONCE_IN_VIEW -> "auto";
      case VIEW_ENTRY, VIEW_EXIT -> "view(" + axis.toCss() + ")";
      case ROOT_SCROLL -> "scroll(root " + axis.toCss() + ")";
      case OWN_SCROLL -> "scroll(self " + axis.toCss() + ")";
    };
  }

  private String rangeCss() {
    return switch (timeline) {
      case VIEW_ENTRY -> "entry 0% entry 100%";
      case VIEW_EXIT -> "exit 0% exit 100%";
      default -> "normal";
    };
  }

  /// CSS repeats short lists cyclically. Keep every column aligned, even for default values.
  static void writeTo(Declarations style, Animation first, Animation... others) {
    var columns = new Columns();
    columns.add(style, first);
    for (var animation : others) {
      columns.add(style, animation);
    }
    columns.writeTo(style.nested(Media.MOTION_SAFE));
  }

  private static final class Columns {
    private final StringJoiner animations = new StringJoiner(", ");
    private final List<String> delays = new ArrayList<>();
    private final List<String> timelines = new ArrayList<>();
    private final List<String> ranges = new ArrayList<>();
    private final LinkedHashSet<String> triggers = new LinkedHashSet<>();
    private final List<String> actions = new ArrayList<>();

    void add(Declarations style, Animation animation) {
      var elapsed = new ArrayList<String>();
      if (animation.staggerMilliseconds > 0) {
        elapsed.add("(sibling-index() - 1) * " + animation.staggerMilliseconds + "ms");
      }
      for (var step : animation.steps) {
        style.register(step.keyframes);
        animations.add(step.shorthand());
        if (!step.delay.isEmpty()) {
          elapsed.add(step.delay);
        }
        delays.add(elapsed.isEmpty() ? "0ms" : "calc(" + String.join(" + ", elapsed) + ")");
        elapsed.add(step.duration);
        timelines.add(animation.timelineCss());
        ranges.add(animation.rangeCss());
        if (animation.timeline == Timeline.ONCE_IN_VIEW) {
          var block = animation.axis == TimelineAxis.BLOCK;
          var name = block ? "--tessera-reveal" : "--tessera-reveal-inline";
          triggers.add(name + (block ? " view()" : " view(inline)") + " cover 0% cover 100%");
          actions.add(name + " play-once");
        } else {
          actions.add("none");
        }
      }
    }

    void writeTo(Declarations target) {
      target.put(CssProperty.ANIMATION, animations.toString());
      if (!delays.stream().allMatch("0ms"::equals)) {
        target.put(CssProperty.ANIMATION_DELAY, String.join(", ", delays));
      }
      if (!timelines.stream().allMatch("auto"::equals)) {
        target.put(CssProperty.ANIMATION_TIMELINE, String.join(", ", timelines));
      }
      if (!ranges.stream().allMatch("normal"::equals)) {
        target.put(CssProperty.ANIMATION_RANGE, String.join(", ", ranges));
      }
      if (!triggers.isEmpty()) {
        target
            .put(CssProperty.TIMELINE_TRIGGER, String.join(", ", triggers))
            .put(CssProperty.ANIMATION_TRIGGER, String.join(", ", actions));
      }
    }
  }
}
