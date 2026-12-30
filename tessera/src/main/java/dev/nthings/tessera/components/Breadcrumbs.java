package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.ol;

import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.CssContent;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import java.util.ArrayList;
import java.util.List;

/// Breadcrumb trail, first link to last, rendered as a `<nav>` around an ordered list. Create one
/// with [#of(List)]. The last link gets `aria-current="page"`, and every crumb stays a link.
/// Separators are decorative, so screen readers skip them.
///
/// Without a [#scopeId(String)], the compiler numbers instances `breadcrumbs-<n>`.
public final class Breadcrumbs extends BuiltinScope<Breadcrumbs> {

  /// The ordered list.
  public static final ComponentPart<Breadcrumbs> LIST =
      ComponentPart.of(Breadcrumbs.class, ":scope ol");

  /// Each crumb, including its separator.
  public static final ComponentPart<Breadcrumbs> ITEM =
      ComponentPart.of(Breadcrumbs.class, ":scope li");

  /// The decorative marker before each subsequent crumb.
  public static final ComponentPart<Breadcrumbs> SEPARATOR =
      ComponentPart.of(Breadcrumbs.class, ":scope li + li::before");

  /// Every link.
  public static final ComponentPart<Breadcrumbs> LINK =
      ComponentPart.of(Breadcrumbs.class, ":scope a");

  /// The current page's link.
  public static final ComponentPart<Breadcrumbs> CURRENT =
      ComponentPart.of(Breadcrumbs.class, ":scope a[aria-current=\"page\"]");

  private final List<Link> links;
  private String label = "Breadcrumb";

  private Breadcrumbs(List<Link> links) {
    super(Breadcrumbs::styles);
    if (links.isEmpty()) {
      throw new IllegalArgumentException("Breadcrumbs requires at least 1 link");
    }
    this.links = links;
  }

  /// Creates a trail with at least one link. The last link marks the current page.
  public static Breadcrumbs of(Link first, Link... rest) {
    var links = new ArrayList<Link>(rest.length + 1);
    links.add(first);
    java.util.Collections.addAll(links, rest);
    return of(links);
  }

  /// Creates a trail of `links`, first to last. Throws IllegalArgumentException if none are given.
  public static Breadcrumbs of(List<Link> links) {
    return new Breadcrumbs(List.copyOf(links));
  }

  /// Sets the accessible name of the landmark; make it distinct when a page has several trails. The
  /// default is `Breadcrumb`.
  public Breadcrumbs label(String label) {
    this.label = label;
    return this;
  }

  @Override
  public Breadcrumbs self() {
    return this;
  }

  private static void styles(ScopeStyle scope) {
    ComponentStyle.of(Breadcrumbs.class, scope)
        .part(
            LIST,
            s ->
                s.listStyleNone()
                    .flex()
                    .flexWrap()
                    .itemsCenter()
                    .gap(Tokens.SPACE_2)
                    .fontSize(Tokens.FONT_SIZE_SM))
        .part(ITEM, s -> s.inlineFlex().itemsCenter().gap(Tokens.SPACE_2))
        .part(SEPARATOR, s -> s.content(CssContent.decorative("/")).textColor(Tokens.TEXT_MUTED))
        .part(
            LINK,
            s ->
                s.textColor(Tokens.TEXT_MUTED)
                    .textDecorationNone()
                    .on(State.HOVER, h -> h.textColor(Tokens.TEXT_PRIMARY)))
        .part(CURRENT, s -> s.textColor(Tokens.TEXT_PRIMARY).fontWeight(600));
  }

  @Override
  TagElement expand(ViewContext context) {
    var list = ol();
    for (var i = 0; i < links.size(); i++) {
      var isCurrent = i == links.size() - 1;
      var link = links.get(i);
      list.child(
          li().child(
                  a(link.href())
                      .onlyIf(isCurrent, el -> el.ariaCurrent(AriaCurrent.PAGE))
                      .text(link.label())));
    }
    return nav().ariaLabel(label).child(list);
  }
}
