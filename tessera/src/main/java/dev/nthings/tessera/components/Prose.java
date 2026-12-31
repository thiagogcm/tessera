package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.ParentElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Tokens;
import java.util.ArrayList;
import java.util.List;

/// Container for long-form text. It spaces paragraphs, lists, headings, quotes and rules, and
/// limits the line length to 75ch unless [#maxMeasure(CssLength)] changes it. Create one with
/// [#of(IntoElement...)] and add more content as children. Paragraphs with a class attribute keep
/// their own styling. Heading rules cover native levels 1 through 6, including headings inside a
/// nested `<section>`. They stop at nested component scopes.
///
/// Without a [#scopeId(String)], the compiler numbers instances `prose-<n>`.
public final class Prose extends BuiltinScope<Prose> implements ParentElement<Prose> {

  private final List<Element> children = new ArrayList<>();
  private CssLength maxMeasure = CssLength.ch(75);

  private Prose() {}

  /// Creates a prose container holding `content`.
  public static Prose of(IntoElement... content) {
    return new Prose().children(content);
  }

  @Override
  public Prose self() {
    return this;
  }

  @Override
  public Prose child(IntoElement child) {
    children.add(child.intoElement());
    return this;
  }

  /// Sets the maximum line length of the container. The default is 75ch.
  public Prose maxMeasure(CssLength measure) {
    this.maxMeasure = measure;
    return this;
  }

  @Override
  TagElement expand(ViewContext context) {
    return div().children(children);
  }

  @Override
  void configureScope(ScopeStyle scope) {
    scope
        .root(s ->
            s.flex()
                .flexCol()
                .gap(Tokens.SPACE_10)
                .inlineSize(CssLength.pct(100))
                .maxInlineSize(maxMeasure)
                .textColor(Tokens.TEXT_PRIMARY)
                .lineHeight(1.75))
        .select(
            ":scope p:not([class])", s -> s.mb(CssLength.rem(1.125)).fontSize(Tokens.FONT_SIZE_MD))
        .select(
            ":scope > ul, :scope > ol, :scope section :is(ul, ol)",
            s -> s.ps(Tokens.SPACE_6).mb(Tokens.SPACE_5))
        .select(
            ":scope > blockquote, :scope section blockquote",
            s ->
                s.borderInlineStart(Border.solid(CssLength.px(3), Tokens.ACCENT_PRIMARY))
                    .ps(Tokens.SPACE_4)
                    .py(Tokens.SPACE_1)
                    .my(Tokens.SPACE_6)
                    .textColor(Tokens.TEXT_MUTED))
        .select(
            ":scope > hr, :scope section hr",
            s ->
                s.border(Border.none())
                    .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE))
                    .my(CssLength.rem(2.25)));
    heading(scope, 1, CssLength.rem(2), 700, CssLength.rem(2.5), Tokens.SPACE_4, 1.2);
    heading(scope, 2, Tokens.FONT_SIZE_2XL, 700, CssLength.rem(2.25), Tokens.SPACE_3, 1.3);
    heading(scope, 3, Tokens.FONT_SIZE_XL, 600, CssLength.rem(1.75), Tokens.SPACE_2, 1.4);
    heading(scope, 4, Tokens.FONT_SIZE_LG, 600, CssLength.rem(1.5), Tokens.SPACE_2, 1.4);
    heading(scope, 5, Tokens.FONT_SIZE_MD, 600, Tokens.SPACE_5, Tokens.SPACE_2, 1.45);
    heading(scope, 6, Tokens.FONT_SIZE_SM, 700, Tokens.SPACE_4, Tokens.SPACE_1, 1.5);
  }

  private static void heading(
      ScopeStyle scope,
      int level,
      CssLength size,
      int weight,
      CssLength above,
      CssLength below,
      double lineHeight) {
    scope.select(
        ":scope h" + level,
        s -> s.fontSize(size).fontWeight(weight).mt(above).mb(below).lineHeight(lineHeight));
  }
}
