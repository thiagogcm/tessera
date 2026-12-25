package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.article;
import static dev.nthings.tessera.core.Elements.aside;
import static dev.nthings.tessera.core.Elements.div;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.Container;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.GridTrack;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.css.TrackList;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.markdown.Markdown;
import java.io.IOException;
import java.io.UncheckedIOException;

/// Introduction docs page with left navigation, article body, and "On this page" outline.
final class MealieDocs {
  private static final Container PAGE = Container.named("mealie-docs", Container.Type.INLINE_SIZE);

  private MealieDocs() {}

  static DocumentContent introduction() {
    try {
      var markdown = Markdown.of().parse(MealiePaths.resource("content/introduction.md"));
      var layout =
          div()
              .grid()
              .gap(CssLength.px(24))
              .on(
                  PAGE.atLeast(CssLength.px(960)),
                  s ->
                      s.gridColumns(
                              TrackList.of(
                                  CssLength.px(242), GridTrack.flexible(), CssLength.px(242)))
                          .itemsStart());
      var frame =
          div()
              .id(ElementRef.page("content"))
              .container(PAGE)
              .maxInlineSize(MealieTheme.GRID)
              .mx(CssLength.auto())
              .px(CssLength.px(16))
              .py(CssLength.px(30));
      var sidebar =
          aside()
              .ariaLabel("Documentation")
              .on(PAGE.below(CssLength.px(960)), s -> s.hidden())
              .child(MealieChrome.sidebar("/documentation/getting-started/introduction", false));
      var toc =
          DocumentElement.of(
                  aside()
                      .ariaLabel("On this page")
                      .on(PAGE.below(CssLength.px(960)), s -> s.hidden()))
              .child(TableOfContents.of("On this page").levels(2, 3));
      var prose =
          DocumentElement.of(
                  article()
                      .fontSize(CssLength.px(15))
                      .lineHeight(1.8)
                      .textColor(Tokens.TEXT_PRIMARY))
              .child(markdown.body());
      return DocumentElement.of(frame)
          .child(DocumentElement.of(layout).children(sidebar, prose, toc));
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
