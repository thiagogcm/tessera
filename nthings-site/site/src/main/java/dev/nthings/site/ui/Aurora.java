package dev.nthings.site.ui;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssColor.*;
import static dev.nthings.tessera.css.CssLength.*;

import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.*;
import dev.nthings.tessera.css.CssImage.Stop;

/// Translucent folds of the same colors as the mark. Only transforms and opacity move.
final class Aurora implements Scope {
  private static final Container FRAME = Container.named("aurora", Container.Type.INLINE_SIZE);
  private static final Keyframes LIFT =
      Keyframes.named("lift").end(s -> s.transform(Transform.scale(1.075, .94)).opacity(.75));
  private static final Keyframes FALL =
      Keyframes.named("fall").end(s -> s.transform(Transform.scale(.96, 1.09)).opacity(.82));

  @Override
  public TagElement expand(ViewContext context) {
    return div(div(
            span().attr("class", "haze"),
            span().attr("class", "mint"),
            span().attr("class", "ice"),
            span().attr("class", "violet"),
            span().attr("class", "blue")))
        .attr("class", "sky")
        .boolAttr("data-still")
        .ariaHidden(true);
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.absolute()
                .insetBlockStart(zero())
                .insetInlineStart(zero())
                .insetInlineEnd(zero())
                .container(FRAME)
                .zIndex(-1)
                .overflow(Overflow.CLIP)
                .pointerEventsNone()
                .on(Media.FORCED_COLORS, c -> c.hidden()))
        .select(
            ":scope > div",
            s ->
                s.relative()
                    .blockSize(fluid(rem(39), cqi(49), rem(52)))
                    .styles(fade(at(25, 0), at(68, 1)))
                    .on(FRAME.below(rem(66)), fade(at(43, 0), at(85, 1)))
                    .on(
                        FRAME.below(rem(45)),
                        m ->
                            m.blockSize(rem(29))
                                .styles(fade(at(30, 0), at(72, .26), at(100, .65)))))
        .select(
            "span",
            s ->
                s.absolute()
                    .inset(zero())
                    .transformOrigin(TransformOrigin.TOP_RIGHT)
                    .on(
                        FRAME.below(rem(66)),
                        m -> m.insetInlineStart(pct(7)).insetInlineEnd(pct(-7)))
                    .on(
                        FRAME.below(rem(45)),
                        m -> m.insetInlineStart(pct(-29)).insetInlineEnd(pct(-31))))
        .select(
            ".haze",
            s -> s.bg(lightDark(hex("#23dac945"), hex("#10b9c544"))).mask(glow(68, 35, 1, 71)))
        .select(
            ".mint",
            fold(
                lightDark(hex("#09bfab9b"), hex("#1cfdce")),
                ellipse(
                    32,
                    -60,
                    at(40, 0),
                    at(66, .13),
                    at(76, .4),
                    at(78.5, .67),
                    at(79.5, 1),
                    at(79.9, .2),
                    at(82, .07),
                    at(87, 0)),
                glow(66, 38, .8, 50),
                drift(LIFT, 11)))
        .select(
            ".ice",
            fold(
                lightDark(hex("#1589ff8a"), hex("#32c1ff")),
                ellipse(
                    38,
                    -15,
                    at(38, 0),
                    at(58, .13),
                    at(69, .53),
                    at(73, 1),
                    at(74, .27),
                    at(80, 0)),
                glow(73, 35, .73, 59),
                drift(FALL, 13)))
        .select(
            ".violet",
            fold(
                lightDark(hex("#7048eb94"), hex("#9f63fe")),
                ellipse(
                    114,
                    149,
                    at(42, 0),
                    at(63, .2),
                    at(74, .47),
                    at(78, .73),
                    at(79, .07),
                    at(83, 0)),
                glow(93, 36, .87, 60),
                drift(FALL, 17)))
        .select(
            ".blue",
            fold(
                    lightDark(hex("#7567ffaa"), hex("#304aae")),
                    ellipse(
                        134,
                        165,
                        at(59, 0),
                        at(74, .13),
                        at(82, .47),
                        at(88, .87),
                        at(88.4, .33),
                        at(94, 0)),
                    glow(72, 38, .93, 43),
                    drift(LIFT, 9))
                .andThen(s -> s.mixBlendMode(BlendMode.PLUS_LIGHTER)))
        .select(":scope[data-still] span", s -> s.css("animation-play-state", "paused"));
  }

  // Fade away from the heading and the cards, independently of each fold's movement.
  private static StyleBlock fade(Stop first, Stop second, Stop... rest) {
    return s ->
        s.mask(
                ImageLayer.of(CssImage.linearGradient(90, first, second, rest)),
                ImageLayer.of(
                    CssImage.linearGradient(180, at(0, .6), at(25, 1), at(61, 1), at(100, 0))))
            .maskComposite(MaskComposite.INTERSECT);
  }

  // An off-axis ellipse draws the edge. A second, soft mask tapers it at both ends.
  private static StyleBlock fold(
      CssColor color, ImageLayer edge, ImageLayer glow, Animation motion) {
    return s ->
        s.bg(color).mask(edge, glow).maskComposite(MaskComposite.INTERSECT).animation(motion);
  }

  private static ImageLayer ellipse(double x, double y, Stop first, Stop second, Stop... rest) {
    return ImageLayer.of(
        CssImage.radialGradient(
            CssImage.Shape.ELLIPSE,
            CssImage.Extent.FARTHEST_SIDE,
            pct(x),
            pct(y),
            first,
            second,
            rest));
  }

  private static ImageLayer glow(double x, double y, double opacity, double radius) {
    return ellipse(x, y, at(0, opacity), at(radius, 0));
  }

  private static Stop at(double percent, double opacity) {
    return new Stop(srgb(0, opacity), pct(percent));
  }

  private static Animation drift(Keyframes frames, int seconds) {
    return Animation.of(frames, CssDuration.ms(seconds * 1000), Easing.easeInOut())
        .infinite()
        .direction(Animation.Direction.ALTERNATE);
  }
}
