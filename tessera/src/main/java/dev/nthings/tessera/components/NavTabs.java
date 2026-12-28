package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Anchor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.WhiteSpace;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Navigation bar of links for site navigation, in a `<nav>`. Create one with [#of(String, List)];
/// the link whose `href` equals [#active(String)] is marked with `aria-current="page"` and an
/// underline that slides between links.
///
/// Without a [#scopeId(String)], the compiler numbers instances `nav-tabs-<n>`.
public final class NavTabs extends CustomizableScope<NavTabs> {

  /// The list of links.
  public static final ComponentPart<NavTabs> LIST = new ComponentPart<>(":scope ul");

  /// Every link.
  public static final ComponentPart<NavTabs> LINK = new ComponentPart<>(":scope a");

  /// The current page's link.
  public static final ComponentPart<NavTabs> CURRENT =
      new ComponentPart<>(":scope a[aria-current=\"page\"]");

  /// Data for an individual link on this route.
  public record Entry(Link link, boolean current) {}

  private @Nullable Slot<Entry> content;

  /// Supplies non-interactive content for each link. The original label still names the link.
  public NavTabs linkContent(Slot<Entry> slot) {
    content = slot;
    return this;
  }

  /// The active link's anchor; each bar's underline is positioned inside its own list.
  private static final Anchor ACTIVE = Anchor.named("tessera-active-nav");

  private final String label;
  private final List<Link> links;
  private @Nullable String active;

  private NavTabs(String label, List<Link> links) {
    this.label = label;
    this.links = List.copyOf(links);
  }

  /// Creates a navigation bar with the given links in order.
  public static NavTabs of(String label, Link... links) {
    return of(label, List.of(links));
  }

  /// Creates a bar of `links` whose `<nav>` is named `label`.
  public static NavTabs of(String label, List<Link> links) {
    return new NavTabs(label, links);
  }

  /// Marks the link whose `href` equals `href` as the current page. The comparison is exact, so
  /// `/guide` and `/guide/` differ.
  public NavTabs active(String href) {
    this.active = href;
    return this;
  }

  @Override
  public NavTabs self() {
    return this;
  }

  @Override
  void configureTheme(ScopeStyle scope) {
    scope
        .root(s -> s.inlineFlex().maxInlineSize(CssLength.pct(100)))
        .select(
            LIST.selector(),
            s -> s.listStyleNone().flex().flexWrap().itemsCenter().gap(Tokens.SPACE_1).relative());
    TabUnderline.apply(scope, ":scope ul::before", ACTIVE)
        .select(
            LINK.selector(),
            s ->
                s.block()
                    .px(Tokens.SPACE_2_5)
                    .py(Tokens.SPACE_1_5)
                    .rounded(Tokens.RADIUS_MD)
                    .textColor(Tokens.TEXT_MUTED)
                    .fontSize(Tokens.FONT_SIZE_SM)
                    .fontWeight(500)
                    .whiteSpace(WhiteSpace.NOWRAP)
                    .textDecorationNone()
                    .on(
                        State.HOVER,
                        h -> h.textColor(Tokens.TEXT_PRIMARY).bg(Tokens.SURFACE_SUBTLE)))
        .select(
            CURRENT.selector(),
            s -> s.anchorName(ACTIVE).textColor(Tokens.ACCENT_TEXT).fontWeight(600));
  }

  @Override
  TagElement expand(ViewContext context) {
    var list = ul();
    for (var item : links) {
      var current = item.href().equals(active);
      var link = a(item.href()).onlyIf(current, el -> el.ariaCurrent(AriaCurrent.PAGE));
      if (content == null) {
        link.text(item.label());
      } else {
        link.ariaLabel(item.label()).child(content.render(new Entry(item, current)));
      }
      list.child(li().child(link));
    }
    return nav().ariaLabel(label).child(list);
  }
}
