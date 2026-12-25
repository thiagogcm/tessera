package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.article;
import static dev.nthings.tessera.core.Elements.aside;
import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.document.DocumentContext;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.markdown.Markdown;
import java.io.IOException;
import java.io.UncheckedIOException;

/// Introduction docs page with left navigation, article body, and "On this page" outline.
final class MealieDocs {
  private static final Container PAGE = Container.named("mealie-docs", Container.Type.INLINE_SIZE);

  private MealieDocs() {}

  static DocumentContent introduction(DocumentContext context) {
    var address = context.address().orElseThrow();
    // Same-document links keep a native popover open over the destination.
    context.contributeScript(PageScript.of("mealie-outline", """
        const outline = document.getElementById('mobile-outline');
        outline?.addEventListener('click', event => {
          if (event.target.closest('a[href^="#"]')) outline.hidePopover();
        });
        """));
    try {
      var markdown = Markdown.of().parse(MealiePaths.resource("content/introduction.md"));
      var layout =
          div()
              .grid()
              .gap(CssLength.px(36))
              .on(
                  PAGE.atLeast(CssLength.px(960)),
                  s ->
                      s.gridColumns(
                              TrackList.of(
                                  CssLength.px(220), GridTrack.flexible(), CssLength.px(220)))
                          .itemsStart());
      var frame =
          Elements.main()
              .id(ElementRef.page("content"))
              .container(PAGE)
              .maxInlineSize(MealieTheme.GRID)
              .mx(CssLength.auto())
              .px(CssLength.px(16))
              .py(CssLength.px(50));
      var sidebar =
          aside()
              .ariaLabel("Documentation")
              .on(PAGE.below(CssLength.px(960)), s -> s.hidden())
              .child(MealieChrome.sidebar(address));
      var toc =
          DocumentElement.of(
                  aside()
                      .ariaLabel("On this page")
                      .on(PAGE.below(CssLength.px(960)), s -> s.hidden()))
              .child(TableOfContents.of("On this page").levels(2, 3));
      var outline = ElementRef.page("mobile-outline");
      var elevation = Shadow.drop(CssLength.px(4), CssLength.px(16),
          MealieTheme.BANNER.mixTransparent(22));
      var jump = Button.icon("On this page", MealieUi.menuIcon())
          .command(outline, BuiltinCommand.TOGGLE_POPOVER);
      var mobileToc = DocumentElement.of(div()
              .fixed().insetInlineEnd(CssLength.px(16)).insetBlockEnd(CssLength.px(24))
              .on(PAGE.atLeast(CssLength.px(960)), s -> s.hidden())
              .bg(MealieUi.canvas()).rounded(Tokens.RADIUS_FULL).shadow(elevation)
              .child(jump))
          .child(DocumentElement.of(div().id(outline).popover(PopoverMode.AUTO)
                  .insetInlineStart(CssLength.auto()).insetInlineEnd(CssLength.px(16))
                  .insetBlockStart(CssLength.auto()).insetBlockEnd(CssLength.px(80))
                  .border(Border.hairline(Tokens.BORDER_SUBTLE)).shadow(elevation)
                  .bg(MealieUi.canvas()).textColor(Tokens.TEXT_PRIMARY)
                  .p(CssLength.px(16)).rounded(CssLength.px(12)))
              .child(TableOfContents.of("On this page").scopeId("mobile-toc").levels(2, 3)));
      var prose =
          DocumentElement.of(
                  article()
                      .attr("class", "introduction")
                      .fontSize(CssLength.px(15))
                      .lineHeight(1.8)
                      .textColor(Tokens.TEXT_PRIMARY))
              .child(markdown.body());
      return DocumentElement.of(frame)
          .child(DocumentElement.of(layout).children(sidebar, prose, toc))
          .child(mobileToc);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
