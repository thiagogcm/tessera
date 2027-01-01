package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.span;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.tuple;
import static dev.nthings.tessera.support.RenderedPage.renderMain;

import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Diagnostics.Found;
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
        .doesNotContain("background-color:", "border-radius:", "::before");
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

  @Test
  void customMenuAndDialogKeepTheirCommands() {
    var dialog =
        Modal.of("Deploy")
            .scopeId("deploy")
            .bodyText("Proceed?")
            .closeContent(name -> span(name + " ×"))
            .closeLabel("Cancel")
            .titleContent(name -> span(name + "!"))
            .unstyled();
    var menu =
        Dropdown.of("Tools")
            .scopeId("tools")
            .item(
                Dropdown.Item.command(
                        "deploy", dialog.dialogRef(), BuiltinCommand.SHOW_MODAL, "Deploy")
                    .withShortcut("D"))
            .separator()
            .item(Dropdown.Item.link("/logs", "Logs"))
            .triggerContent(name -> span(name + " +"))
            .itemContent(item -> span(item.label() + (item.command() ? "!" : " →")))
            .unstyled();
    var page = renderMain(menu, dialog);
    assertThat(page.element("#tools--trigger"))
        .hasAttribute("aria-label", "Tools")
        .hasText("Tools +");
    assertThat(page.element("#tools--deploy"))
        .hasAttribute("commandfor", "deploy--dialog")
        .hasAttribute("aria-label", "Deploy");
    assertThat(page.element(".dropdown-hint")).hasAttribute("aria-hidden", "true");
    assertThat(page.element(".dropdown-item[href]")).hasText("Logs →");
    assertThat(page.element("#deploy--title"))
        .hasAttribute("aria-label", "Deploy")
        .hasText("Deploy!");
    assertThat(page.element("#deploy--close"))
        .hasAttribute("command", "close")
        .hasAttribute("aria-label", "Cancel")
        .hasText("Cancel ×");
    assertThat(page.elements("button[class]:not(.dropdown-item), hr[class]")).isEmpty();
    assertThat(page.scopeBody(page.element("[data-scope-id=tools]")))
        .contains("position-area")
        .doesNotContain("border-radius");
  }

  @Test
  void customResultsKeepTheDefaultName() {
    var item =
        SearchPalette.Item.of("/coffee", "Coffee").withDescription("Espresso").withBadge("New");
    var page =
        renderMain(
            SearchPalette.of()
                .item("Guides", item)
                .resultContent(result -> span(result.item().title())));
    assertThat(page.element(".palette-item"))
        .hasAttribute("aria-label", "Coffee Espresso New")
        .hasAttribute("data-search-text", "Guides Coffee Espresso New")
        .hasText("Coffee");
  }

  @Test
  void slotsRejectNestedControls() {
    var tabs = ContentTabs.of("Inbox").tab("all", "All", p("Messages"));
    tabs.tabLabel(tab -> a("https://example.com").text(tab.label()));
    assertThat(Diagnostics.of(() -> renderMain(tabs)))
        .extracting(Found::rule, Found::tag)
        .containsExactly(tuple("nested-interactive", "a"));
  }

  @Test
  void unstyledChoicesAndDrawerKeepStructuralRules() {
    var drawer = Drawer.of("Menu").scopeId("side").unstyled().side(Drawer.Side.INLINE_START);
    var page =
        renderMain(
            drawer.triggerButton("Open"),
            drawer,
            ColorSchemeToggle.of().unstyled().choiceContent(choice -> span(choice.name())),
            Button.icon("Save", span("S")).busy().unstyled());
    assertThat(
            page.elements(
                "button[class], button > span[aria-hidden=true]:not(.scheme-icon)[class]"))
        .isEmpty();
    assertThat(page.element(".scheme-dark")).hasText("DARK");
    assertThat(page.element("[aria-busy]")).hasAttribute("aria-label", "Save");
    assertThat(page.scopeBody(page.element("dialog")))
        .contains("100dvh")
        .doesNotContain("border-radius");
  }
}
