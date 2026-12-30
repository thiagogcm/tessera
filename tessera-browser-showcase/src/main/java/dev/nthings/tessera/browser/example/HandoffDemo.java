package dev.nthings.tessera.browser.example;

import dev.nthings.tessera.browser.BrowserRoot;
import dev.nthings.tessera.browser.LiveContent;
import dev.nthings.tessera.browser.SharedView;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Tokens;
import java.util.ArrayList;
import java.util.List;

/// A long article that the page publishes as fallback content and the live root renders with extra
/// reading tools above it. The fields and the chapter headings use scoped ids, which the fallback
/// and the live root both prefix with the host id, so a reader who typed in, focused or scrolled
/// the fallback keeps their place when the live view replaces it. The note field is left to the
/// browser and keeps what the reader typed; the bookmark field is bound to application state, which
/// it shows instead.
final class HandoffDemo implements SharedView {
  private static final int CHAPTERS = 8;
  private static final String FIRST_BOOKMARK = "Chapter 1";

  private String bookmark = FIRST_BOOKMARK;

  static BrowserRoot mount(String host) {
    return BrowserRoot.mount(host, new HandoffDemo().live());
  }

  @Override
  public IntoElement render(Controls controls) {
    return Elements.article()
        .child(note())
        .child(controls.input(bookmark(), bookmark, value -> bookmark = value))
        .child(
            controls.bind(
                () -> Elements.p("Loading the reading tools."),
                _ ->
                    LiveContent.of(
                        Elements.aside()
                            .ariaLabel("Reading tools")
                            .blockSize(CssLength.px(320))
                            .p(Tokens.SPACE_4)
                            .text("Reading tools"))))
        .children(chapters());
  }

  private static TagElement note() {
    return Forms.input("note", InputType.TEXT)
        .id(ElementRef.scoped("reader-note"))
        .ariaLabel("Reader note");
  }

  private static TagElement bookmark() {
    return Forms.input("bookmark", InputType.TEXT)
        .id(ElementRef.scoped("reader-bookmark"))
        .ariaLabel("Bookmark");
  }

  private static List<TagElement> chapters() {
    var chapters = new ArrayList<TagElement>();
    for (var chapter = 1; chapter <= CHAPTERS; chapter++) {
      chapters.add(
          Elements.section()
              .child(
                  Elements.h2()
                      .id(ElementRef.scoped("chapter-" + chapter))
                      .text("Chapter " + chapter))
              .child(Elements.p().blockSize(CssLength.px(400)).text("Text of chapter " + chapter)));
    }
    return chapters;
  }
}
