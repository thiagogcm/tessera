package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.article;
import static dev.nthings.tessera.core.Elements.aside;
import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.NamedTracks;
import dev.nthings.tessera.css.Overflow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentScope;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.markdown.Markdown;
import java.io.IOException;
import java.io.UncheckedIOException;

/// Introduction docs page with left navigation, article body, and "On this page" outline.
final class MealieDocs {
  private static final Container PAGE = Container.named("mealie-docs", Container.Type.INLINE_SIZE);

  private MealieDocs() {}

  private record Introduction(TagElement article) implements DocumentScope {
    @Override
    public TagElement expand(DocumentContext context) {
      return article;
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope
          .select(":scope h1", s -> s.fontSize(CssLength.px(28.125))
              .lineHeight(1.3).mb(CssLength.px(35)))
          .select(":scope h2", s -> s.fontSize(CssLength.px(22.5))
              .lineHeight(1.4).mt(CssLength.px(36)).mb(CssLength.px(14)))
          .select(":scope p", s -> s.mb(CssLength.px(15)))
          .select(":scope ul, :scope ol", s -> s.ps(CssLength.px(28)))
          .select(":scope li", s -> s.mb(CssLength.px(9)));
    }
  }

  static Content introduction(DocumentContext context) {
    var address = context.address().orElseThrow();
    // Same-document links keep a native popover open over the destination.
    context.contributeScript(PageScript.of("mealie-outline", """
        const outline = document.getElementById('mobile-outline');
        outline?.addEventListener('click', event => {
          const link = event.target.closest('a[href^="#"]');
          if (!link || event.defaultPrevented) return;
          if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) return;
          const heading = document.getElementById(decodeURIComponent(link.hash.slice(1)));
          if (!heading) return;
          outline.hidePopover();
          // Let native fragment navigation scroll the article. Tab continues at the heading.
          heading.tabIndex = -1;
          heading.focus({ preventScroll: true });
        });
        """));
    try {
      var markdown = Markdown.of()
          .withOrigin(ContentOrigin.named("Mealie documentation"))
          .parse(MealieSite.RESOURCES.resolve("content/introduction.md"));
      var columns = NamedTracks.of("navigation", CssLength.px(220))
          .then("article", GridTrack.flexible())
          .then("outline", CssLength.px(220));
      var desktop = PAGE.atLeast(CssLength.px(960));
      var layout =
          div()
              .grid()
              .gap(CssLength.px(30))
              .on(desktop, s -> s.gridColumns(columns).itemsStart());
      var frame =
          Elements.main()
              .container(PAGE)
              .styles(Layout.center(MealieTheme.GRID))
              .px(CssLength.px(16))
              .pt(CssLength.px(52)).pb(CssLength.px(45));
      var sidebar =
          aside()
              .ariaLabel("Documentation")
              .on(desktop, s -> s.gridColumn(columns.track("navigation")))
              .on(PAGE.below(CssLength.px(960)), s -> s.hidden())
              .child(MealieChrome.sidebar(address));
      var toc =
          aside()
              .ariaLabel("On this page")
              .on(desktop, s -> s.gridColumn(columns.track("outline")))
              .on(PAGE.below(CssLength.px(960)), s -> s.hidden())
              .child(TableOfContents.of("On this page").levels(2, 3));
      var outline = ElementRef.page("mobile-outline");
      var elevation = Shadow.drop(CssLength.px(4), CssLength.px(16),
          MealieTheme.BANNER.mixTransparent(22));
      var jump = Button.icon("On this page", MealieUi.menuIcon())
          .command(outline, BuiltinCommand.TOGGLE_POPOVER);
      var mobileToc =
          div()
              .fixed()
              .insetInlineEnd(CssLength.px(16))
              .insetBlockEnd(CssLength.px(24))
              .on(PAGE.atLeast(CssLength.px(960)), s -> s.hidden())
              .bg(MealieUi.canvas())
              .rounded(Tokens.RADIUS_FULL)
              .shadow(elevation)
              .child(jump)
              .child(
                  div()
                      .id(outline)
                      .tabIndex(-1)
                      .popover(PopoverMode.AUTO)
                      .insetInlineStart(CssLength.auto())
                      .insetInlineEnd(CssLength.px(16))
                      .insetBlockStart(CssLength.auto())
                      .insetBlockEnd(CssLength.px(80))
                      .maxInlineSize(CssLength.dvw(100).minus(CssLength.px(32)))
                      .maxBlockSize(CssLength.dvh(100).minus(CssLength.px(96)))
                      .overflowY(Overflow.AUTO)
                      .border(Border.hairline(Tokens.BORDER_SUBTLE))
                      .shadow(elevation)
                      .bg(MealieUi.canvas())
                      .textColor(Tokens.TEXT_PRIMARY)
                      .p(CssLength.px(16))
                      .rounded(CssLength.px(12))
                      .child(
                          TableOfContents.of("On this page").scopeId("mobile-toc").levels(2, 3)));
      var prose =
          article()
              .id(ElementRef.page("content"))
              .tabIndex(-1)
              .scrollMarginBlockStart(CssLength.px(60))
              // Give the floating outline its own gutter when there is room beside the text.
              .on(PAGE.between(CssLength.px(448), CssLength.px(960)), s -> s.pe(CssLength.px(52)))
              .on(desktop, s -> s.gridColumn(columns.track("article")))
              .typography(MealieTheme.ARTICLE)
              .letterSpacing(CssLength.em(-0.01))
              .textColor(Tokens.TEXT_PRIMARY)
              .child(markdown.body());
      return frame.child(layout.children(sidebar, new Introduction(prose), toc)).child(mobileToc);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
