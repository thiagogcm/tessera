package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.ParentElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.internal.components.LongForm;
import java.util.ArrayList;
import java.util.List;

/// Container for long-form text. It spaces paragraphs, lists, headings, quotes and rules, and
/// limits the line length to 75ch; change it with `scopeStyles(s -> s.root(r ->
/// r.maxInlineSize(CssLength.ch(60))))`. Create one with [#of(IntoElement...)] and add more content
/// as children. Paragraphs, lists, quotes and rules with a class attribute keep their own styling.
/// Heading rules cover native levels 1 through 6, including headings inside a nested `<section>`.
/// They stop at nested component scopes.
///
/// Without a [#scopeId(String)], the compiler numbers instances `prose-<n>`.
public final class Prose extends BuiltinScope<Prose> implements ParentElement<Prose> {

  private final List<Element> children = new ArrayList<>();

  private Prose() {
    super(Prose::styles);
  }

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

  @Override
  TagElement expand(ViewContext context) {
    return div().children(children);
  }

  private static void styles(ComponentStyle<Prose> scope) {
    scope.root(LongForm.COLUMN);
    LongForm.flow(":scope", scope::select);
    heading(scope, 1, CssLength.rem(2.5), Tokens.SPACE_4, 1.2);
    heading(scope, 2, CssLength.rem(2.25), Tokens.SPACE_3, 1.3);
    heading(scope, 3, CssLength.rem(1.75), Tokens.SPACE_2, 1.4);
    heading(scope, 4, CssLength.rem(1.5), Tokens.SPACE_2, 1.4);
    heading(scope, 5, Tokens.SPACE_5, Tokens.SPACE_2, 1.45);
    heading(scope, 6, Tokens.SPACE_4, Tokens.SPACE_1, 1.5);
  }

  private static void heading(
      ComponentStyle<Prose> scope, int level, CssLength above, CssLength below, double lineHeight) {
    scope.select(
        ":scope h" + level,
        s -> s.styles(Heading.scale(level)).mt(above).mb(below).lineHeight(lineHeight));
  }
}
