package dev.nthings.tessera.css;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.internal.foundation.Decimals;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;

/// A named `@keyframes` rule, built as a typed value: `Keyframes.named("pop").start(s ->
/// s.opacity(0)).end(s -> s.opacity(1))`. Play it with an [Animation]; any element or scope rule
/// that uses the animation registers the rule in the stylesheet, so there is nothing else to
/// declare. The value is immutable: [#start], [#end] and [#at] return a new one.
///
/// Each step keeps only the plain declarations its callback writes; conditional styles (`on(...)`),
/// starting styles and nested animations inside a step are ignored. The presets ([#FADE_IN],
/// [#FADE_UP], [#SCALE_IN], [#SLIDE_INLINE], [#FADE_OUT]) animate `opacity` and `transform`. Give
/// each definition its own name: two different rules with one name both emit, and the later one
/// wins.
@CheckReturnValue
public final class Keyframes {

  /// What the `animation` shorthand reads as another part of the animation, not as its name.
  private static final Set<String> ANIMATION_KEYWORDS =
      Set.of(
          "auto",
          "ease",
          "ease-in",
          "ease-out",
          "ease-in-out",
          "linear",
          "step-start",
          "step-end",
          "infinite",
          "normal",
          "reverse",
          "alternate",
          "alternate-reverse",
          "backwards",
          "forwards",
          "both",
          "running",
          "paused");

  /// Fades from transparent to opaque.
  public static final Keyframes FADE_IN =
      named("tessera-fade-in").start(s -> s.opacity(0)).end(s -> s.opacity(1));

  /// Fades in while rising 1.25rem into place.
  public static final Keyframes FADE_UP =
      named("tessera-fade-up")
          .start(s -> s.opacity(0).transform(Transform.translateY(CssLength.rem(1.25))))
          .end(s -> s.opacity(1).transform(Transform.translateY(CssLength.zero())));

  /// Fades in while growing from 92% to full size.
  public static final Keyframes SCALE_IN =
      named("tessera-scale-in")
          .start(s -> s.opacity(0).transform(Transform.scale(0.92)))
          .end(s -> s.opacity(1).transform(Transform.scale(1)));

  /// Fades in while sliding 1.5rem in from the left.
  public static final Keyframes SLIDE_INLINE =
      named("tessera-slide-inline")
          .start(s -> s.opacity(0).transform(Transform.translateX(CssLength.rem(-1.5))))
          .end(s -> s.opacity(1).transform(Transform.translateX(CssLength.zero())));

  /// Fades out while shrinking to 95%.
  public static final Keyframes FADE_OUT =
      named("tessera-fade-out")
          .start(s -> s.opacity(1))
          .end(s -> s.opacity(0).transform(Transform.scale(0.95)));

  private final String name;

  /// Step bodies by offset, ascending.
  private final SortedMap<Double, String> steps;

  // Only the completed definition usually reaches a stylesheet. A race may format it twice.
  private volatile @Nullable String rule;

  private Keyframes(String name, SortedMap<Double, String> steps) {
    CssIdent.requirePlain(name, ANIMATION_KEYWORDS);
    this.name = name;
    this.steps = steps;
  }

  /// Keyframes named `name`, with no steps yet. Throws IllegalArgumentException if `name` is not a
  /// CSS identifier, starts with `--`, or is `none`, `default`, a CSS-wide keyword or a keyword of
  /// the `animation` shorthand, such as `reverse` or `paused`.
  public static Keyframes named(String name) {
    return new Keyframes(name, new TreeMap<>());
  }

  /// The same keyframes with a start step (0%) written by `styles`, replacing any 0% step.
  public Keyframes start(StyleBlock styles) {
    return at(0, styles);
  }

  /// The same keyframes with an end step (100%) written by `styles`, replacing any 100% step.
  public Keyframes end(StyleBlock styles) {
    return at(100, styles);
  }

  /// The same keyframes with a step at `percent` of the animation written by `styles`, replacing
  /// any step at that offset. Throws IllegalArgumentException unless `percent` is within 0..100.
  public Keyframes at(double percent, StyleBlock styles) {
    if (!(percent >= 0 && percent <= 100)) {
      throw new IllegalArgumentException("A keyframe offset is within 0..100: " + percent);
    }
    var style = new Declarations();
    styles.configure(style);
    var next = new TreeMap<>(steps);
    next.put(percent, style.toCssBlockBody());
    return new Keyframes(name, next);
  }

  /// Mirrors all offsets around 50% for a return journey with its own timing. Use a distinct name
  /// so that both directions can be registered together.
  public Keyframes reversed(String newName) {
    if (name.equals(newName)) {
      throw new IllegalArgumentException("Reversed keyframes need a different name");
    }
    var reversed = new TreeMap<Double, String>();
    steps.forEach((offset, body) -> reversed.put(100 - offset, body));
    return new Keyframes(newName, reversed);
  }

  /// The animation name.
  public String name() {
    return name;
  }

  /// Whether no step has been added.
  boolean isEmpty() {
    return steps.isEmpty();
  }

  /// The complete `@keyframes` rule.
  String rule() {
    var existing = rule;
    if (existing != null) {
      return existing;
    }
    var sb = new StringBuilder("@keyframes ").append(name).append('{');
    steps.forEach(
        (offset, body) -> sb.append(Decimals.format(offset)).append("%{").append(body).append('}'));
    var text = sb.append('}').toString();
    rule = text;
    return text;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof Keyframes keyframes && keyframes.rule().equals(rule());
  }

  @Override
  public int hashCode() {
    return rule().hashCode();
  }

  @Override
  public String toString() {
    return rule();
  }
}
