package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.CssLength;
import java.util.List;
import org.junit.jupiter.api.Test;

class SlotTest {
  @Test
  void headlessTabsKeepNamesRelationshipsAndFallbacks() {
    ComponentStyle.Block<ContentTabs> weight = s -> s.part(ContentTabs.TAB, b -> b.fontWeight(600));
    ComponentStyle.Block<ContentTabs> size =
        s -> s.part(ContentTabs.TAB, b -> b.p(CssLength.px(8)));
    var page =
        renderMain(
            ContentTabs.of("Inbox")
                .scopeId("mail")
                .tab("all", "All", p("Messages"))
                .disabledTab("bin", "Trash", p("Deleted"))
                .scopeStyles(weight.andThen(size))
                .unstyled()
                .tabLabel(tab -> span(tab.disabled() ? "Locked" : tab.key())));
    var scope = page.scopeBody(page.element("[data-scope-id=mail]"));
    assertThat(scope)
        .contains(":not(:defined)", "padding", "font-weight:600", "[hidden]")
        .doesNotContain("background:", "border-radius:", "::before");
    assertThat(page.element("#mail--tab-all"))
        .hasAttribute("aria-label", "All")
        .hasAttribute("aria-controls", "mail--panel-all")
        .hasText("all");
    assertThat(page.element("#mail--tab-bin")).hasAttribute("disabled").hasText("Locked");
    assertThat(page.element("#mail--panel-bin"))
        .hasAttribute("aria-labelledby", "mail--tab-bin")
        .hasAttribute("hidden");
  }

  @Test
  void slotsKeepNativeSemanticsAndRenderPerItem() {
    var page =
        renderMain(
            Accordion.of()
                .item("Question", "Answer")
                .unstyled()
                .summaryContent(title -> span(title + "?")),
            NavTabs.of("Pages", List.of(new Link("#first", "First"), new Link("#second", "Second")))
                .active("#second")
                .linkContent(item -> span(item.current() ? "Here" : item.link().label())),
            DocPager.of()
                .next(new Link("#first", "First"))
                .linkContent(item -> span((item.next() ? "Next " : "Back ") + item.link().label())),
            p("First").id(ElementRef.page("first")),
            p("Second").id(ElementRef.page("second")));
    assertThat(page.element("details > summary"))
        .hasText("Question?")
        .hasAttribute("aria-label", "Question");
    assertThat(page.elements(".accordion-chevron")).isEmpty();
    assertThat(page.element("[aria-current=page]"))
        .hasAttribute("href", "#second")
        .hasAttribute("aria-label", "Second")
        .hasText("Here");
    assertThat(page.element(".pager-card")).hasText("Next First").hasAttribute("href", "#first");
  }
}
