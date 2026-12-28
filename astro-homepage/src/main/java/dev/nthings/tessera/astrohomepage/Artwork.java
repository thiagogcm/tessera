package dev.nthings.tessera.astrohomepage;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.css.CssColor.srgb;
import static dev.nthings.tessera.css.CssColor.transparent;
import static dev.nthings.tessera.css.CssLength.pct;
import static dev.nthings.tessera.css.CssLength.px;
import static dev.nthings.tessera.css.CssLength.rem;
import static dev.nthings.tessera.css.CssLength.zero;

import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssImage.Stop;
import dev.nthings.tessera.css.CssShape;
import dev.nthings.tessera.css.ImageLayer;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Transform;

/// Decorative layers for the performance section and feature cards.
final class Artwork {
  private Artwork() {}

  static StyleBlock stardust() {
    var fade = CssImage.radialGradient(CssImage.Shape.ELLIPSE, CssImage.Extent.CLOSEST_SIDE,
        pct(50), pct(50), new Stop(CssColor.white(), pct(40)), new Stop(transparent(), pct(100)));
    var glow = CssImage.linearGradient(270, new Stop(srgb(0x40debf, 0.3), pct(0)),
        new Stop(srgb(0x334ba9, 0.3), pct(100)));
    return Layout.backdrop(s -> s.blockSize(rem(14)).opacity(0.75)
        .transform(Transform.rotate(-7).then(Transform.scale(1.5, 2.5)))
        .mask(ImageLayer.of(fade)).backgroundImage(glow));
  }

  static TagElement files() {
    var light = CssImage.radialGradient(CssImage.Shape.ELLIPSE, CssImage.Extent.CLOSEST_SIDE,
        pct(50), pct(50), new Stop(srgb(0x54318e, 0.45), pct(0)), new Stop(transparent(), pct(100)));
    return div().attr("class", "collection-files").ariaHidden(true)
        .styles(Layout.backdrop(s -> s.backgroundImage(light)))
        .children(file(false), file(false), file(true), file(true));
  }

  private static TagElement file(boolean valid) {
    var ink = srgb(0xa5accb, 0.55);
    var lines = CssImage.repeatingLinearGradient(180, new Stop(ink, px(0)), new Stop(ink, px(3)),
        new Stop(transparent(), px(3)), new Stop(transparent(), px(10)));
    var paper = CssImage.linearGradient(135, new Stop(srgb(0x383b51), pct(0)),
        new Stop(srgb(0x191d32), pct(100)));
    var page = Background.over(transparent(),
        ImageLayer.of(lines).at(pct(36), pct(55)).size(pct(55), px(24)), ImageLayer.of(paper));
    var cut = CssShape.polygon(new CssShape.Point(zero(), zero()), new CssShape.Point(pct(72), zero()),
        new CssShape.Point(pct(100), pct(22)), new CssShape.Point(pct(100), pct(100)),
        new CssShape.Point(zero(), pct(100)));
    var badge = valid ? 0x487cfb : 0xee5252;
    return span().relative().inlineSize(pct(18)).aspectRatio(78, 100)
        .before(s -> s.content(CssContent.empty()).absolute().inset(zero())
            .rounded(rem(0.5)).clipPath(cut).background(page))
        .after(s -> s.content(CssContent.decorative(valid ? "✓" : "×"))
            .absolute().insetInlineEnd(px(-4)).insetBlockEnd(px(-4))
            .inlineSize(rem(1.125)).aspectRatio(1, 1).rounded(pct(50))
            .flex().itemsCenter().justifyCenter().fontSize(rem(0.75)).fontWeight(600)
            .textColor(CssColor.white()).bg(srgb(badge))
            .shadow(Shadow.drop(zero(), px(12), srgb(badge, 0.65))));
  }

  static TagElement images() {
    return div().attr("class", "image-preview").ariaHidden(true)
        .children(thumbnail("800px • WEBP"), thumbnail("3600px • PNG").transform(Transform.translateY(rem(1))));
  }

  private static TagElement thumbnail(String label) {
    var sun = CssImage.radialGradient(CssImage.Shape.CIRCLE, CssImage.Extent.FARTHEST_CORNER,
        pct(24), pct(25), new Stop(srgb(0x727785), pct(9)), new Stop(transparent(), pct(11)));
    var hill = CssImage.linearGradient(135, new Stop(transparent(), pct(49)), new Stop(srgb(0x4c515e), pct(51)));
    return span(label).before(s -> s.content(CssContent.empty()).block().aspectRatio(7, 5)
        .rounded(rem(0.5)).mb(rem(0.5))
        .background(Background.over(srgb(0x23262d), ImageLayer.of(sun), ImageLayer.of(hill))));
  }
}
