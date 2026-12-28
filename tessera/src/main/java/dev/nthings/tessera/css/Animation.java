package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.internal.foundation.Decimals;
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

  /// Direction in which keyframes play on each cycle.
  public enum Direction implements CssKeyword {
    NORMAL,
    REVERSE,
    ALTERNATE,
    ALTERNATE_REVERSE
  }

  /// The part of a view timeline over which the keyframes play.
  public enum ViewPhase implements CssKeyword {
    ENTRY,
    EXIT,
    COVER,
    CONTAIN,
    ENTRY_CROSSING,
    EXIT_CROSSING
  }

  private sealed interface Timeline permits Builtin, Named {}

  private record Named(ScrollTimeline source) implements Timeline {}

  private enum Builtin implements Timeline {
    TIME,
    VIEW,
    NEAREST_SCROLL,
    ONCE_IN_VIEW,
    ROOT_SCROLL,
    OWN_SCROLL
  }

  private record Step(
      Keyframes keyframes,
      String duration,
      String easing,
      Fill fill,
      String delay,
      String iterations,
      Direction direction) {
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
  private final String range;
  private final TimelineAxis axis;
  private final int staggerMilliseconds;

  private Animation(
      List<Step> steps,
      Timeline timeline,
      String range,
      TimelineAxis axis,
      int staggerMilliseconds) {
    this.steps = steps;
    this.timeline = timeline;
    this.range = range;
    this.axis = axis;
    this.staggerMilliseconds = staggerMilliseconds;
  }

  private static Animation on(
      Keyframes keyframes, Timeline timeline, String duration, String easing, Fill fill) {
    return new Animation(
        List.of(new Step(keyframes, duration, easing, fill, "", "1", Direction.NORMAL)),
        timeline,
        "normal",
        TimelineAxis.BLOCK,
        0);
  }

  /// Plays once when the style applies. Throws IllegalArgumentException for empty keyframes.
  public static Animation of(Keyframes keyframes, CssDuration duration, Easing easing) {
    return on(keyframes, Builtin.TIME, duration.toCss(), easing.toCss(), Fill.NONE);
  }

  /// Follows viewport entry along the block axis and holds the first frame before entry.
  public static Animation enterViewport(Keyframes keyframes) {
    return viewProgress(keyframes, ViewPhase.ENTRY, 0, 100).fill(Fill.BACKWARDS);
  }

  /// Follows viewport exit along the block axis and holds the last frame after exit.
  public static Animation leaveViewport(Keyframes keyframes) {
    return viewProgress(keyframes, ViewPhase.EXIT, 0, 100).fill(Fill.FORWARDS);
  }

  /// Follows a percentage interval within a view phase, holding both endpoints. Use [#fill] to
  /// release either endpoint. Percentages must increase within 0..100 at CSS precision.
  public static Animation viewProgress(
      Keyframes keyframes, ViewPhase phase, double start, double end) {
    var animation = on(keyframes, Builtin.VIEW, "auto", "linear", Fill.BOTH);
    return new Animation(
        animation.steps,
        Builtin.VIEW,
        interval(phase.toCss() + " ", start, end),
        TimelineAxis.BLOCK,
        0);
  }

  /// Plays once over 0.5s with ease-out when any part of the element first comes into view.
  public static Animation revealOnce(Keyframes keyframes) {
    return on(keyframes, Builtin.ONCE_IN_VIEW, "0.5s", "ease-out", Fill.BOTH);
  }

  /// Tracks the page's scroll position along the block axis.
  public static Animation scrollProgress(Keyframes keyframes) {
    return on(keyframes, Builtin.ROOT_SCROLL, "auto", "linear", Fill.NONE);
  }

  /// Tracks a named scroller. Set its axis on the source with [Styled#scrollTimeline].
  public static Animation scrollProgress(Keyframes keyframes, ScrollTimeline source) {
    return on(keyframes, new Named(source), "auto", "linear", Fill.NONE);
  }

  /// Tracks the animated element's own scroll position along the block axis.
  public static Animation ownScroll(Keyframes keyframes) {
    return on(keyframes, Builtin.OWN_SCROLL, "auto", "linear", Fill.NONE);
  }

  /// Follows the nearest ancestor scroll container along the block axis.
  public static Animation nearestScroll(Keyframes keyframes) {
    return on(keyframes, Builtin.NEAREST_SCROLL, "auto", "linear", Fill.NONE);
  }

  /// Maps an increasing percentage interval within 0..100 of a root, nearest, named or self scroll
  /// timeline to the entire animation. Use [#fill] to hold the endpoints outside the interval.
  public Animation range(double start, double end) {
    if (!(timeline instanceof Named)
        && timeline != Builtin.ROOT_SCROLL
        && timeline != Builtin.NEAREST_SCROLL
        && timeline != Builtin.OWN_SCROLL) {
      throw new IllegalStateException(
          "Use range on a scroll timeline or viewProgress for a view phase");
    }
    return new Animation(steps, timeline, interval("", start, end), axis, staggerMilliseconds);
  }

  private static String interval(String prefix, double start, double end) {
    if (!(start >= 0 && start < end && end <= 100)
        || Decimals.format(start).equals(Decimals.format(end))) {
      throw new IllegalArgumentException(
          "Expected an increasing range within 0..100 at CSS precision");
    }
    return prefix + Decimals.format(start) + "% " + prefix + Decimals.format(end) + "%";
  }

  /// Plays the next sequence after this one finishes, including each step's delay. Steps retain
  /// their fill modes. Apply a sibling stagger to the finished sequence. Scroll timelines, infinite
  /// animations, and staggered inputs have no fixed end time and throw IllegalStateException.
  public Animation then(Animation next) {
    if (timeline != Builtin.TIME
        || next.timeline != Builtin.TIME
        || staggerMilliseconds != 0
        || next.staggerMilliseconds != 0
        || isInfinite()
        || next.isInfinite()) {
      throw new IllegalStateException("Sequence finite timed animations before applying a stagger");
    }
    var sequence = new ArrayList<>(steps);
    sequence.addAll(next.steps);
    return new Animation(List.copyOf(sequence), timeline, range, axis, 0);
  }

  /// Sets the wait before the first step of a timed sequence or a one-shot reveal.
  public Animation delay(CssDuration delay) {
    requireTimed("delay()");
    var first = steps.getFirst();
    var result = new ArrayList<>(steps);
    result.set(
        0,
        new Step(
            first.keyframes,
            first.duration,
            first.easing,
            first.fill,
            delay.toCss(),
            first.iterations,
            first.direction));
    return new Animation(List.copyOf(result), timeline, range, axis, staggerMilliseconds);
  }

  /// Repeats each step `count` times on a timed animation or one-shot reveal. On a sequence built
  /// with [#then(Animation)], each step repeats independently rather than looping the sequence as a
  /// unit. Throws IllegalArgumentException if `count` is below 1, or IllegalStateException on
  /// scroll timelines.
  public Animation repeat(int count) {
    if (count < 1) {
      throw new IllegalArgumentException("repeat count must be >= 1: " + count);
    }
    return iterations(Integer.toString(count), "repeat()");
  }

  /// Loops a single timed animation or one-shot reveal. An infinite step has no end from which to
  /// schedule the next step, so sequences and scroll timelines throw IllegalStateException.
  public Animation infinite() {
    if (steps.size() != 1) {
      throw new IllegalStateException("Cannot loop a sequence of independent animations");
    }
    return iterations("infinite", "infinite()");
  }

  private boolean isInfinite() {
    return steps.getFirst().iterations.equals("infinite");
  }

  private Animation iterations(String value, String feature) {
    requireTimed(feature);
    return new Animation(
        steps.stream()
            .map(s ->
                new Step(s.keyframes, s.duration, s.easing, s.fill, s.delay, value, s.direction))
            .toList(),
        timeline,
        range,
        axis,
        staggerMilliseconds);
  }

  /// Sets the playback direction for each step.
  public Animation direction(Direction direction) {
    return new Animation(
        steps.stream()
            .map(s ->
                new Step(
                    s.keyframes, s.duration, s.easing, s.fill, s.delay, s.iterations, direction))
            .toList(),
        timeline,
        range,
        axis,
        staggerMilliseconds);
  }

  private void requireTimed(String feature) {
    if (timeline != Builtin.TIME && timeline != Builtin.ONCE_IN_VIEW) {
      throw new IllegalStateException(
          feature + " requires a time-based animation or one-shot reveal");
    }
  }

  /// Sets the fill mode of each step. A later backwards fill can mask an earlier animation of the
  /// same property.
  public Animation fill(Fill fill) {
    return new Animation(
        steps.stream()
            .map(s ->
                new Step(
                    s.keyframes, s.duration, s.easing, fill, s.delay, s.iterations, s.direction))
            .toList(),
        timeline,
        range,
        axis,
        staggerMilliseconds);
  }

  /// Follows the supplied scroll axis. Rejects timed sequences and named sources.
  public Animation along(TimelineAxis timelineAxis) {
    if (timeline instanceof Named) {
      throw new IllegalStateException("Set the axis on the named scroll source");
    }

    if (timeline == Builtin.TIME) {
      throw new IllegalStateException("A time-based animation has no scroll axis");
    }
    return new Animation(steps, timeline, range, timelineAxis, staggerMilliseconds);
  }

  /// Offsets the whole sequence by the zero-based sibling index times a nonnegative step. Throws
  /// IllegalStateException for a scroll-driven animation, which has no delay to offset.
  public Animation staggerBySiblingIndex(int stepMilliseconds) {
    if (stepMilliseconds < 0) {
      throw new IllegalArgumentException("stepMilliseconds must be >= 0");
    }
    requireTimed("staggerBySiblingIndex()");
    return new Animation(steps, timeline, range, axis, stepMilliseconds);
  }

  /// This animation for a view transition snapshot, which has no resting style to return to. It
  /// holds the first frame until it starts and every end frame until the transition ends. Later
  /// steps fill backwards only on request, because that masks the earlier ones.
  Animation forSnapshot() {
    if (timeline != Builtin.TIME || staggerMilliseconds != 0 || isInfinite()) {
      throw new IllegalArgumentException(
          "A view transition snapshot requires a finite timed animation without a sibling stagger");
    }
    var held = new ArrayList<Step>();
    for (var step : steps) {
      var backwards = held.isEmpty() || step.fill == Fill.BACKWARDS || step.fill == Fill.BOTH;
      var fill = backwards ? Fill.BOTH : Fill.FORWARDS;
      held.add(
          new Step(
              step.keyframes,
              step.duration,
              step.easing,
              fill,
              step.delay,
              step.iterations,
              step.direction));
    }
    return new Animation(List.copyOf(held), timeline, range, axis, 0);
  }

  private String timelineCss() {
    return switch (timeline) {
      case Named(var source) -> source.toCss();
      case Builtin.TIME, Builtin.ONCE_IN_VIEW -> "auto";
      case Builtin.NEAREST_SCROLL -> "scroll(nearest " + axis.toCss() + ")";
      case Builtin.VIEW -> "view(" + axis.toCss() + ")";
      case Builtin.ROOT_SCROLL -> "scroll(root " + axis.toCss() + ")";
      case Builtin.OWN_SCROLL -> "scroll(self " + axis.toCss() + ")";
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
    private final List<String> iterations = new ArrayList<>();
    private final List<String> directions = new ArrayList<>();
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
        delays.add(delayCss(elapsed));
        elapsed.add(
            step.iterations.equals("1") ? step.duration : step.duration + " * " + step.iterations);
        iterations.add(step.iterations);
        directions.add(step.direction.toCss());
        timelines.add(animation.timelineCss());
        ranges.add(animation.range);
        if (animation.timeline == Builtin.ONCE_IN_VIEW) {
          var block = animation.axis == TimelineAxis.BLOCK;
          var name = block ? "--tessera-reveal" : "--tessera-reveal-inline";
          triggers.add(name + (block ? " view()" : " view(inline)") + " cover 0% cover 100%");
          actions.add(name + " play-once");
        } else {
          actions.add("none");
        }
      }
    }

    private static String delayCss(List<String> elapsed) {
      if (elapsed.isEmpty()) {
        return "0ms";
      }
      if (elapsed.size() == 1) {
        var term = elapsed.getFirst();
        if (term.indexOf(' ') < 0 && term.indexOf('*') < 0 && term.indexOf('+') < 0) {
          return term;
        }
      }
      return "calc(" + String.join(" + ", elapsed) + ")";
    }

    void writeTo(Declarations target) {
      target.put(CssProperty.ANIMATION, animations.toString());
      if (!delays.stream().allMatch("0ms"::equals)) {
        target.put(CssProperty.ANIMATION_DELAY, String.join(", ", delays));
      }
      if (!iterations.stream().allMatch("1"::equals)) {
        target.put(CssProperty.ANIMATION_ITERATION_COUNT, String.join(", ", iterations));
      }
      if (!directions.stream().allMatch("normal"::equals)) {
        target.put(CssProperty.ANIMATION_DIRECTION, String.join(", ", directions));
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
