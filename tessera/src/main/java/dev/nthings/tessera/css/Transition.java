package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/// A transition: the properties it animates, with a duration, an easing, whether discrete values
/// such as `display` transition too, and whether it runs only when the user has not asked for
/// reduced motion. Applied with [Styled#transition(Transition, Transition...)].
///
/// A transition that moves an element should run only under [Media#MOTION_SAFE]: build it with
/// [#whenMotionSafe()] (spring transitions are built that way), or write it inside
/// `on(Media.MOTION_SAFE, ...)`. Keep the visible end state outside it, so the element is in place
/// even when no transition runs.
///
/// @param motionSafe whether the transition is written under [Media#MOTION_SAFE], so it runs only
///   when the user has not asked for reduced motion
@CheckReturnValue
public record Transition(
    CssDuration duration,
    Easing easing,
    List<Animatable> properties,
    boolean allowDiscrete,
    boolean motionSafe,
    CssDuration delay) {

  private static final CssDuration IMMEDIATE = CssDuration.ms(0);

  private static final Transition CONTROL_FEEDBACK =
      of(
          Tokens.CONTROL_FEEDBACK_DURATION,
          Easing.ease(),
          Animatable.BACKGROUND,
          Animatable.COLOR,
          Animatable.BORDER_COLOR,
          Animatable.OUTLINE_COLOR);

  private static final Transition OVERLAY_ENTRY =
      of(
              Tokens.OVERLAY_DURATION,
              Easing.easeOut(),
              Animatable.OPACITY,
              Animatable.TRANSFORM,
              Animatable.TRANSLATE,
              Animatable.DISPLAY,
              Animatable.OVERLAY)
          .allowingDiscrete();

  private static final Transition DISCLOSURE =
      of(
              Tokens.DISCLOSURE_DURATION,
              Easing.ease(),
              Animatable.BLOCK_SIZE,
              Animatable.CONTENT_VISIBILITY)
          .allowingDiscrete();

  /// Waits for the given duration before changing these properties.
  public Transition delay(CssDuration wait) {
    return new Transition(duration, easing, properties, allowDiscrete, motionSafe, wait);
  }

  public Transition {
    if (properties.isEmpty()) {
      throw new IllegalArgumentException("A transition animates at least one property");
    }
    properties = List.copyOf(properties);
  }

  /// Transitions `properties` over `duration` with `easing`, whatever the user's motion preference.
  /// Discrete values do not transition. Throws IllegalArgumentException if no properties are given.
  public static Transition of(CssDuration duration, Easing easing, Animatable... properties) {
    return new Transition(duration, easing, List.of(properties), false, false, IMMEDIATE);
  }

  /// Transitions `properties` along `spring`: over its [Spring#settlingDuration()] with its
  /// compiled [Spring#easing()]. A spring is motion, so the transition runs only under
  /// [Media#MOTION_SAFE]; with reduced motion the properties change at once, or follow a plain
  /// transition written outside it, such as a short opacity fade. A bouncy spring overshoots, so it
  /// suits position, size and transforms; opacity and colors clamp at the ends of their range.
  /// Throws IllegalArgumentException if no properties are given.
  ///
  /// To emit a spring's curve once in the theme rather than in every rule, put it in a
  /// [DesignToken.Easing] and [DesignToken.Duration] and use them with [#of] and
  /// [#whenMotionSafe()].
  public static Transition spring(Spring spring, Animatable... properties) {
    return new Transition(
        spring.settlingDuration(), spring.easing(), List.of(properties), false, true, IMMEDIATE);
  }

  /// Control colors: background, text, border and outline color over
  /// [Tokens#CONTROL_FEEDBACK_DURATION] (150ms) with `ease`. Discrete values do not transition.
  public static Transition controlFeedback() {
    return CONTROL_FEEDBACK;
  }

  /// Overlay entry: opacity, transform, translate, `display` and overlay over
  /// [Tokens#OVERLAY_DURATION] (200ms) with `ease-out`. Discrete values transition, so an overlay
  /// can animate in from `display: none`.
  public static Transition overlayEntry() {
    return OVERLAY_ENTRY;
  }

  /// Disclosure: block size and `content-visibility` over [Tokens#DISCLOSURE_DURATION] (250ms) with
  /// `ease`. Discrete values transition, so hidden content can animate open.
  public static Transition disclosure() {
    return DISCLOSURE;
  }

  /// The same duration, easing, discrete and motion settings over `replacement` properties. Throws
  /// IllegalArgumentException if none are given.
  public Transition properties(Animatable... replacement) {
    return new Transition(duration, easing, List.of(replacement), allowDiscrete, motionSafe, delay);
  }

  /// Also transitions properties that switch between discrete values, such as `display`.
  public Transition allowingDiscrete() {
    return new Transition(duration, easing, properties, true, motionSafe, delay);
  }

  /// The same transition, run only when the user has not asked for reduced motion: it is written
  /// under [Media#MOTION_SAFE], so with reduced motion the properties change at once.
  public Transition whenMotionSafe() {
    return new Transition(duration, easing, properties, allowDiscrete, true, delay);
  }

  /// Keep plain feedback in both lists. CSS replaces whole longhands at the media boundary.
  static void writeTo(Declarations style, Transition first, Transition... others) {
    var all = CssText.listOf(first, others);
    var seen = EnumSet.noneOf(Animatable.class);
    for (var transition : all) {
      for (var property : transition.properties) {
        if (!seen.add(property)) {
          throw new IllegalArgumentException("Duplicate transition property " + property.toCss());
        }
      }
    }
    var plain = all.stream().filter(t -> !t.motionSafe).toList();
    if (!plain.isEmpty()) {
      writeList(style, plain);
    }
    if (plain.size() != all.size()) {
      writeList(style.nested(Media.MOTION_SAFE), all);
    }
  }

  private static void writeList(Declarations target, List<Transition> transitions) {
    var properties = new ArrayList<Animatable>();
    var durations = new ArrayList<CssDuration>();
    var easings = new ArrayList<Easing>();
    var delays = new ArrayList<CssDuration>();
    var behaviors = new ArrayList<String>();
    for (var transition : transitions) {
      properties.addAll(transition.properties);
      // A single timing repeats for every property in its group.
      int count = transitions.size() == 1 ? 1 : transition.properties.size();
      for (int i = 0; i < count; i++) {
        durations.add(transition.duration);
        easings.add(transition.easing);
        delays.add(transition.delay);
        behaviors.add(transition.allowDiscrete ? "allow-discrete" : "normal");
      }
    }
    target
        .put(CssProperty.TRANSITION_PROPERTY, properties)
        .put(CssProperty.TRANSITION_DURATION, durations)
        .put(CssProperty.TRANSITION_TIMING_FUNCTION, easings);
    // Written even at their initial values: another rule for the element, such as its resting style
    // under a state, may set a delay or discrete behavior that would otherwise still apply.
    if (delays.stream().allMatch(IMMEDIATE::equals)) {
      target.put(CssProperty.TRANSITION_DELAY, IMMEDIATE);
    } else {
      target.put(CssProperty.TRANSITION_DELAY, delays);
    }
    target.put(
        CssProperty.TRANSITION_BEHAVIOR,
        behaviors.contains("allow-discrete") ? String.join(", ", behaviors) : "normal");
  }
}
