package dev.nthings.tessera.css;

import static dev.nthings.tessera.css.StyleTarget.put;

/// Transitions, animations, transforms, filters and cursors. Part of [Styled].
///
/// @param <SELF> concrete element or style builder type
interface EffectStyled<SELF extends EffectStyled<SELF>> extends StyleTarget<SELF> {

  /// Sets `transition-property`, `transition-duration`, and `transition-timing-function` from
  /// `transition`, plus `transition-behavior: allow-discrete` when it allows discrete transitions.
  /// A motion-safe transition ([Transition#whenMotionSafe()], [Transition#spring(Spring,
  /// Animatable...)]) is written under [Media#MOTION_SAFE], where it overrides a plain transition
  /// on the same style; keep the visible end state outside it.
  default SELF transition(Transition transition) {
    return transition(transition, new Transition[0]);
  }

  /// Applies separate timings to distinct properties. Plain transitions remain active with reduced
  /// motion. Throws IllegalArgumentException if a property occurs twice in the list.
  default SELF transition(Transition transition, Transition... others) {
    return styles(style -> Transition.writeTo(style, transition, others));
  }

  /// Plays `animation`, under `prefers-reduced-motion: no-preference` only, and registers its
  /// keyframes in the stylesheet. A later animation on the same style replaces it.
  default SELF animation(Animation animation) {
    return animation(animation, new Animation[0]);
  }

  /// Plays the animations together under [Media#MOTION_SAFE], replacing any previous list. When
  /// several animate the same property, the last active animation wins.
  default SELF animation(Animation animation, Animation... others) {
    return styles(style -> Animation.writeTo(style, animation, others));
  }

  /// `transform`.
  default SELF transform(Transform transform) {
    return put(this, CssProperty.TRANSFORM, transform);
  }

  /// `transform-origin` using a keyword anchor such as [TransformOrigin#RIGHT].
  default SELF transformOrigin(TransformOrigin origin) {
    return put(this, CssProperty.TRANSFORM_ORIGIN, origin);
  }

  /// `transform-origin` using horizontal and vertical lengths or percentages.
  default SELF transformOrigin(CssLength x, CssLength y) {
    return put(this, CssProperty.TRANSFORM_ORIGIN, x.toCss() + " " + y.toCss());
  }

  /// Uses the independent `translate` property, not `transform`.
  default SELF translate(Translation translation) {
    return put(this, CssProperty.TRANSLATE, translation);
  }

  /// `filter: none`, removing all filter functions, for example on a selected logo.
  default SELF filterNone() {
    return put(this, CssProperty.FILTER, "none");
  }

  /// `filter`, applied to the element and its contents.
  default SELF filter(CssFilter filter) {
    return put(this, CssProperty.FILTER, filter);
  }

  /// `backdrop-filter`, applied to what shows through a translucent background.
  default SELF backdropFilter(CssFilter filter) {
    return put(this, CssProperty.BACKDROP_FILTER, filter);
  }

  /// `cursor`, the pointer shown over the element.
  default SELF cursor(Cursor cursor) {
    return put(this, CssProperty.CURSOR, cursor);
  }

  /// Create a local stacking context. Blending descendants see only this group's backdrop.
  default SELF isolate() {
    return put(this, CssProperty.ISOLATION, "isolate");
  }

  /// `mix-blend-mode`: how the element combines with what is painted behind it.
  default SELF mixBlendMode(BlendMode mode) {
    return put(this, CssProperty.MIX_BLEND_MODE, mode);
  }

  /// Browser gestures allowed on this surface, set before a pointer begins a gesture.
  default SELF touchAction(TouchAction action) {
    return put(this, CssProperty.TOUCH_ACTION, action);
  }

  /// `pointer-events: none`: presses go to what is behind the element.
  default SELF pointerEventsNone() {
    return put(this, CssProperty.POINTER_EVENTS, "none");
  }
}
