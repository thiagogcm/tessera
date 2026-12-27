package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.span;

import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Animatable;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridPlacement;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.TextAlign;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.css.Transition;
import org.jspecify.annotations.Nullable;

/// Previous and next page cards in a `<nav>`. Create one with [#of()] and set the sides that exist
/// with [#previous(Link)] and [#next(Link)]: `DocPager.of().previous(intro).next(setup)`. Each card
/// shows "← Previous" or "Next →" above the link label; supply [#linkContent] to localize them. The
/// cards sit side by side when the nearest ancestor container, such as the one `DocLayout` sets, is
/// 36rem or wider. Otherwise they stack.
///
/// Without a [#scopeId(String)], the compiler numbers instances `doc-pager-<n>`.
public final class DocPager extends CustomizableScope<DocPager> {

  /// Either card and the forward card specifically.
  public static final ComponentPart<DocPager> CARD = new ComponentPart<>(":scope > .pager-card");

  /// The forward card when present.
  public static final ComponentPart<DocPager> NEXT = new ComponentPart<>(":scope > .pager-next");

  /// The default direction hint.
  public static final ComponentPart<DocPager> HINT =
      new ComponentPart<>(":scope > .pager-card > .pager-hint");

  /// The default page title.
  public static final ComponentPart<DocPager> TITLE =
      new ComponentPart<>(":scope > .pager-card > .pager-title");

  /// A pager destination. The next page follows the current page in reading order.
  public record Destination(Link link, boolean next) {}

  private @Nullable Slot<Destination> content;

  /// Replaces the contents of each present card. Include the page title and direction so the link
  /// has a descriptive name in the reader's language.
  public DocPager linkContent(Slot<Destination> slot) {
    content = slot;
    return this;
  }

  private @Nullable Link previous;
  private @Nullable Link next;
  private String label = "Documentation navigation";

  private DocPager() {}

  /// Creates a pager with no links; a side without a link is omitted.
  public static DocPager of() {
    return new DocPager();
  }

  /// Links the "← Previous" card to `previous`.
  public DocPager previous(Link previous) {
    this.previous = previous;
    return this;
  }

  /// Links the "Next →" card to `next`.
  public DocPager next(Link next) {
    this.next = next;
    return this;
  }

  /// Sets the accessible name of the landmark; make it distinct when a page has several pagers. The
  /// default is `Documentation navigation`.
  public DocPager label(String label) {
    this.label = label;
    return this;
  }

  @Override
  public DocPager self() {
    return this;
  }

  @Override
  void configureTheme(ScopeStyle scope) {
    scope
        .root(s ->
            s.grid()
                .gap(Tokens.SPACE_4)
                .mt(Tokens.SPACE_12)
                .pt(Tokens.SPACE_6)
                .borderBlockStart(Border.hairline(Tokens.BORDER_SUBTLE)))
        .on(
            Container.unnamed(Container.Type.INLINE_SIZE).atLeast(CssLength.rem(36)),
            c ->
                c.root(s -> s.gridColumns(TrackList.equal(2)))
                    .select(NEXT.selector(), s -> s.gridColumn(GridPlacement.at(2))))
        .select(
            CARD.selector(),
            s ->
                s.flex()
                    .flexCol()
                    .gap(Tokens.SPACE_1)
                    .px(Tokens.SPACE_5)
                    .py(Tokens.SPACE_4)
                    .rounded(Tokens.RADIUS_LG)
                    .border(Border.hairline(Tokens.BORDER_SUBTLE))
                    .bg(Tokens.SURFACE_CARD)
                    .textDecorationNone()
                    .textColor(Tokens.TEXT_PRIMARY)
                    .transition(
                        Transition.controlFeedback()
                            .properties(Animatable.BORDER_COLOR, Animatable.BACKGROUND))
                    .on(
                        State.HOVER,
                        h -> h.borderColor(Tokens.ACCENT_PRIMARY).bg(Tokens.SURFACE_SUBTLE)))
        .select(NEXT.selector(), s -> s.textAlign(TextAlign.END))
        .select(
            HINT.selector(),
            s -> s.fontSize(Tokens.FONT_SIZE_XS).fontWeight(500).textColor(Tokens.TEXT_MUTED))
        .select(
            TITLE.selector(),
            s -> s.fontSize(Tokens.FONT_SIZE_MD).fontWeight(600).textColor(Tokens.ACCENT_PRIMARY));
  }

  @Override
  TagElement expand(ViewContext context) {
    var navEl = nav().ariaLabel(label);
    if (previous != null) {
      navEl.child(card(previous, false));
    }
    if (next != null) {
      navEl.child(card(next, true));
    }
    return navEl;
  }

  private TagElement card(Link link, boolean forward) {
    var card = a(link.href()).attr("class", forward ? "pager-card pager-next" : "pager-card");
    if (content != null) {
      return card.child(content.render(new Destination(link, forward)));
    }
    return card.children(
        span().attr("class", "pager-hint").text(forward ? "Next →" : "← Previous"),
        span().attr("class", "pager-title").text(link.label()));
  }
}
