package dev.nthings.tessera.browser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import dev.nthings.tessera.browser.event.EventOption;
import dev.nthings.tessera.browser.event.Events;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Live content in a static page")
class LiveOutsideRootTest {

  @Test
  @DisplayName("each handler and effect placed in a page is reported")
  void reportsLiveContentInAPage() {
    var save = LiveElement.of(Elements.button("Save")).onClick(() -> {});
    var page =
        PageDocument.of(
            "Draft",
            Card.of("Draft").scopeId("draft").body(save, Live.effect("autosave", _ -> {})));

    var failure =
        catchThrowableOfType(CompilationException.class, () -> Compiler.forPage().compile(page));

    assertThat(failure.diagnostics())
        .extracting(diagnostic -> diagnostic.rule())
        .containsExactly("live-outside-root", "live-outside-root");
  }

  @Test
  @DisplayName("a page shows live content as it looks before its root starts")
  void showsLiveContentBeforeItsRootStarts() {
    var note =
        LiveElement.of(Elements.textarea().ariaLabel("Note"))
            .bindValue("Draft")
            .on(Events.KEYDOWN, _ -> {});
    var view =
        Elements.section(
            note,
            LiveElement.of(Elements.button("Publish")).on(Events.CLICK, _ -> {}),
            LiveElement.of(Elements.button("Send")).on(Events.CLICK, _ -> {}, EventOption.CAPTURE),
            LiveElement.of(Elements.button("About")).on(Events.FOCUS, _ -> {}),
            Live.when(() -> Elements.p("Loading"), _ -> Elements.p("Ready")),
            Live.when(_ -> Elements.p("Running")),
            Live.effect("autosave", _ -> {}),
            LiveTabs.of(
                ContentTabs.of("Panels")
                    .scopeId("panels")
                    .tab("one", "One", Elements.p("First"))
                    .tab("two", "Two", Elements.p("Second"))));

    var page =
        Jsoup.parse(
            Compiler.forPage().compile(PageDocument.of("Draft", Documents.still(view))).html());

    assertThat(page.select("textarea").text()).isEqualTo("Draft");
    assertThat(page.select("section > button[disabled]").eachText())
        .containsExactly("Publish", "Send");
    assertThat(page.select("p").eachText()).containsExactly("Loading", "First", "Second");
  }
}
