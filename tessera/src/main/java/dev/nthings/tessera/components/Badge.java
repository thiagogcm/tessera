package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Declarations;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.StyleBlock;
import dev.nthings.tessera.css.Styled;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Tone;
import dev.nthings.tessera.css.WhiteSpace;
import dev.nthings.tessera.foundation.FluentBuilder;
import org.jspecify.annotations.Nullable;

/// Compact label such as a status or a count. Create one with [#of(String)]; it is a neutral,
/// tinted, medium badge until [#tone(Tone)], [#variant(Variant)] or [#size(Size)] change it. It
/// renders a `<span>`, or an `<a>` when given an [#href(String)].
public final class Badge extends BuiltinComponent implements Styled<Badge>, FluentBuilder<Badge> {

  private final String text;
  private @Nullable Declarations refinements;
  private Tone tone = Tone.NEUTRAL;
  private Variant variant = Variant.TINTED;
  private Size size = Size.MD;
  private boolean pill;
  private boolean dot;
  private @Nullable Element icon;
  private @Nullable String href;

  private Badge(String text) {
    this.text = text;
  }

  /// Creates a neutral, tinted, medium badge showing `text`.
  public static Badge of(String text) {
    return new Badge(text);
  }

  @Override
  public Badge self() {
    return this;
  }

  /// Applies additional declarations to the control after its built-in styles, in call order.
  @Override
  public Badge styles(StyleBlock block) {
    if (refinements == null) {
      refinements = new Declarations();
    }
    refinements.styles(block);
    return this;
  }

  /// Sets the semantic color. The default is `NEUTRAL`.
  public Badge tone(Tone tone) {
    this.tone = tone;
    return this;
  }

  /// Sets the fill style. The default is `TINTED`.
  public Badge variant(Variant variant) {
    this.variant = variant;
    return this;
  }

  /// Sets the size. The default is `MD`.
  public Badge size(Size size) {
    this.size = size;
    return this;
  }

  /// Gives the badge fully rounded ends.
  public Badge pill() {
    this.pill = true;
    return this;
  }

  /// Adds a status dot in the tone's color before the text.
  public Badge dot() {
    this.dot = true;
    return this;
  }

  /// Adds `icon`, such as structured SVG from [Icon], in an `aria-hidden` span before the text.
  public Badge icon(IntoElement icon) {
    this.icon = icon.intoElement();
    return this;
  }

  /// Renders the badge as an `<a href>` link instead of a `<span>`.
  public Badge href(String href) {
    this.href = href;
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    var badge =
        (href == null ? span() : a(href).on(State.HOVER, h -> h.opacity(0.85)))
            .inlineFlex()
            .itemsCenter()
            .gap(CssLength.rem(0.35))
            .fontWeight(500)
            .lineHeight(1)
            .whiteSpace(WhiteSpace.NOWRAP)
            .rounded(pill ? Tokens.RADIUS_FULL : Tokens.RADIUS_MD)
            .textDecorationNone()
            .styles(this::box)
            .styles(s -> variant.paint(s, tone));
    badge.ifPresent(refinements, (target, rules) -> target.styles(s -> s.mergeFrom(rules)));
    if (dot) {
      badge.child(
          span()
              .ariaHidden(true)
              .inlineSize(CssLength.em(0.6))
              .blockSize(CssLength.em(0.6))
              .rounded(Tokens.RADIUS_FULL)
              .bg(CssColor.currentColor())
              .flexShrink(0));
    }
    if (icon != null) {
      badge.child(span().ariaHidden(true).inlineFlex().flexShrink(0).child(icon));
    }
    return badge.child(span().text(text));
  }

  private void box(Declarations style) {
    switch (size) {
      case SM -> style.fontSize(Tokens.FONT_SIZE_XS).px(CssLength.rem(0.4)).py(CssLength.rem(0.15));
      case MD ->
          style.fontSize(Tokens.FONT_SIZE_XS).px(CssLength.rem(0.55)).py(CssLength.rem(0.225));
      case LG -> style.fontSize(Tokens.FONT_SIZE_SM).px(Tokens.SPACE_3).py(CssLength.rem(0.3));
    }
  }
}
