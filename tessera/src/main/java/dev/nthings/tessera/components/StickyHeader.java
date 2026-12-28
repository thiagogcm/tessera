package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.header;

import dev.nthings.tessera.core.Element;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.Transition;

/// Header that stays at the top of the viewport while the page scrolls. Once it is stuck, its
/// surface turns translucent, blurs what is behind it and casts a shadow. Browsers with
/// scroll-state container queries use `scroll-state(stuck: top)`; engines without it (such as
/// Firefox) fall back to a scroll-driven animation over the first `24px` of document scroll when
/// motion is allowed. Create one with [#of(IntoElement)]; the content is placed inside a `<header>`
/// element.
///
/// Without a [#scopeId(String)], the compiler numbers instances `sticky-header-<n>`.
public final class StickyHeader extends BuiltinScope<StickyHeader> {

  /// Surface `<header>` element of this StickyHeader.
  public static final ComponentPart<StickyHeader> SURFACE =
      new ComponentPart<>(":scope > .sticky-surface");

  /// Scroll-state container queried by the header's own surface.
  private static final Container STUCK =
      Container.named("tessera-sticky-header", Container.Type.SCROLL_STATE);

  private static final CssColor STUCK_BG = Tokens.SURFACE_CARD.mixTransparent(88);
  private static final CssFilter STUCK_BLUR = CssFilter.blur(CssLength.px(12));
  private static final Shadow STUCK_SHADOW =
      Shadow.drop(
          CssLength.px(6), CssLength.px(20), CssLength.px(-4), CssColor.oklch(0, 0, 0, 0.14));

  private final Element content;

  private StickyHeader(Element content) {
    this.content = content;
  }

  /// Creates a sticky header around `content`.
  public static StickyHeader of(IntoElement content) {
    return new StickyHeader(content.intoElement());
  }

  @Override
  public StickyHeader self() {
    return this;
  }

  @Override
  void configureScope(ScopeStyle scope) {
    scope
        .root(s -> s.sticky().insetBlockStart(CssLength.px(0)).zIndex(30).container(STUCK))
        .select(
            SURFACE.selector(),
            s ->
                s.bg(Tokens.SURFACE_CARD)
                    .borderBlockEnd(Border.hairline(Tokens.BORDER_SUBTLE))
                    .transition(
                        Transition.controlFeedback()
                            .properties(Animatable.BACKGROUND_COLOR, Animatable.BOX_SHADOW)))
        .on(
            STUCK.stuck(Container.Edge.TOP),
            c ->
                c.select(
                    SURFACE.selector(),
                    s -> s.bg(STUCK_BG).backdropFilter(STUCK_BLUR).shadow(STUCK_SHADOW)))
        .stylesheet(
            "@supports not (container-type:scroll-state){"
                + "@media (prefers-reduced-motion:no-preference){"
                + "@keyframes tessera-sticky-surface{to{background-color:"
                + STUCK_BG.toCss()
                + ";backdrop-filter:"
                + STUCK_BLUR.toCss()
                + ";box-shadow:"
                + STUCK_SHADOW.toCss()
                + "}}"
                + SURFACE.selector()
                + "{animation:tessera-sticky-surface linear both;"
                + "animation-timeline:scroll(root block);animation-range:0px 24px}}}");
  }

  @Override
  TagElement expand(ViewContext context) {
    return div().child(header().attr("class", "sticky-surface").child(content));
  }
}
