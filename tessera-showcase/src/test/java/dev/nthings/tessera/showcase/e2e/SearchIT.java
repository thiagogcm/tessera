package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.options.AriaRole;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Search")
class SearchIT {

  @BrowserTest
  @DisplayName("typing filters the results, and the keyboard opens one")
  void filtersAndOpensByKeyboard(Session session) {
    var page = session.open("/");
    var dialog = session.openSearch();
    var query = dialog.getByRole(AriaRole.SEARCHBOX);
    assertThat(query).isFocused();

    query.fill("modal");
    var results = dialog.getByRole(AriaRole.LINK);
    assertThat(results).hasCount(1);
    query.press("ArrowDown");
    assertThat(result(dialog, "Modal dialog")).isFocused();
    page.keyboard().press("Enter");

    assertThat(page).hasURL(session.url("/overlays/#modal"));
    assertThat(session.button("Open modal")).isInViewport();
  }

  @BrowserTest
  @DisplayName("a query without matches says so, and Enter opens the first match")
  void emptyResultsAndEnter(Session session) {
    var page = session.open("/");
    var dialog = session.openSearch();
    var query = dialog.getByRole(AriaRole.SEARCHBOX);

    query.fill("not-a-real-component");
    assertThat(dialog.getByRole(AriaRole.STATUS)).hasText(Pattern.compile("\\S"));
    assertThat(dialog.getByRole(AriaRole.STATUS)).isVisible();
    assertThat(dialog.getByRole(AriaRole.LINK)).hasCount(0);

    query.fill("");
    assertThat(dialog.getByRole(AriaRole.STATUS)).isHidden();
    assertThat(dialog.getByRole(AriaRole.LINK).first()).isVisible();

    query.fill("auto growing textarea");
    assertThat(dialog.getByRole(AriaRole.LINK)).hasCount(1);
    query.press("Enter");
    assertThat(page).hasURL(session.url("/forms/#textarea"));
    assertThat(dialog).isHidden();
  }

  @BrowserTest
  @DisplayName("the advertised Ctrl+K shortcut opens search")
  void controlKOpensSearch(Session session) {
    var page = session.open("/");
    assertThat(session.button("Search")).hasAttribute("aria-keyshortcuts", "Control+K Meta+K /");

    page.keyboard().press("Control+K");

    var dialog = page.getByRole(AriaRole.DIALOG);
    assertThat(dialog).isVisible();
    assertThat(dialog.getByRole(AriaRole.SEARCHBOX)).isFocused();
  }

  @BrowserTest
  @DisplayName("slash opens search, but types a slash inside a text field")
  void slashOpensSearchOutsideFields(Session session) {
    var page = session.open("/forms/");
    var field = page.getByRole(AriaRole.TEXTBOX).first();
    field.fill("");
    field.press("/");
    assertThat(field).hasValue("/");
    assertThat(page.getByRole(AriaRole.DIALOG)).isHidden();

    page.locator("body").click(new Locator.ClickOptions().setPosition(1, 1));
    page.keyboard().press("/");

    var dialog = page.getByRole(AriaRole.DIALOG);
    assertThat(dialog).isVisible();
    assertThat(dialog.getByRole(AriaRole.SEARCHBOX)).hasValue("");
  }

  @BrowserTest
  @DisplayName("arrow keys wrap around the results")
  void arrowKeysWrap(Session session) {
    var page = session.open("/");
    var dialog = session.openSearch();
    var query = dialog.getByRole(AriaRole.SEARCHBOX);
    query.fill("drawer");
    var results = dialog.getByRole(AriaRole.LINK);
    assertThat(results.first()).isVisible();

    query.press("ArrowUp");
    assertThat(results.last()).isFocused();
    page.keyboard().press("ArrowDown");
    assertThat(results.first()).isFocused();
  }

  @BrowserTest
  @DisplayName("clicking a result closes search and opens the page")
  void clickOpensResult(Session session) {
    var page = session.open("/");
    var dialog = session.openSearch();
    dialog.getByRole(AriaRole.SEARCHBOX).fill("pager");

    result(dialog, "Pager").click();

    assertThat(page).hasURL(session.url("/navigation/#pager"));
    assertThat(dialog).isHidden();
  }

  @BrowserTest
  @DisplayName("two palettes on one page search their own links, ignoring accents")
  void palettesSearchIndependently(Session session) {
    var page = session.open("/fixtures/search/");
    session.button("Find articles").click();
    var dialog = page.getByRole(AriaRole.DIALOG);
    var query = dialog.getByRole(AriaRole.SEARCHBOX);

    query.fill("decorated");
    assertThat(dialog.getByRole(AriaRole.STATUS)).hasText("No matches");
    assertThat(dialog.getByRole(AriaRole.LINK)).hasCount(0);
    query.fill("cafe espresso");
    assertThat(dialog.getByRole(AriaRole.LINK)).hasCount(1);
    assertThat(result(dialog, "Café guide")).isVisible();
    query.press("Escape");
    assertThat(dialog).isHidden();

    session.button("Find guides").click();
    var other = page.getByRole(AriaRole.DIALOG);
    var otherQuery = other.getByRole(AriaRole.SEARCHBOX);
    assertThat(otherQuery).hasValue("");
    assertThat(other.getByRole(AriaRole.LINK)).hasCount(2);
    otherQuery.fill("guide");
    otherQuery.press("ArrowUp");
    var forms = result(other, "Forms guide");
    assertThat(forms).isFocused();
    forms.press("Enter");

    assertThat(page).hasURL(Pattern.compile("#forms$"));
    assertThat(other).isHidden();
    assertThat(session.role(AriaRole.HEADING, "Forms guide")).isInViewport();
  }

  @BrowserTest
  @DisplayName("indexed results rank headings, match tags, and display prose as text")
  void searchesSections(Session session) {
    session.open("/fixtures/indexed/");
    var dialog = session.openSearch();
    var query = dialog.getByRole(AriaRole.SEARCHBOX);
    var links = dialog.getByRole(AriaRole.LINK);
    assertThat(links.first()).hasText("Local Fallback");
    assertThat(links.first()).hasCSS("font-size", "19px");
    query.fill("installation");
    assertThat(links).hasCount(2);
    assertThat(links.first()).hasCSS("font-size", "21px");
    assertThat(links.first()).hasAttribute("href", Pattern.compile("#setup$"));
    query.fill("docs manual cafe");
    assertThat(links).hasCount(1);
    assertThat(links.first()).containsText("Docs › Guide");
    assertThat(links.first()).containsText("café mode for <widgets>");
    query.press("ArrowDown");
    assertThat(links.first()).isFocused();
    query.fill("");
    assertThat(links).hasCount(1);
    assertThat(links.first()).containsText("Fallback");
  }

  @BrowserTest
  @DisplayName("a result opens the matched phrase, even inside a closed tab")
  void resultOpensTheMatchedPhrase(Session session) {
    var page = session.open("/fixtures/indexed/");
    var dialog = session.openSearch();
    var query = dialog.getByRole(AriaRole.SEARCHBOX);
    var links = dialog.getByRole(AriaRole.LINK);
    query.fill("cafe");
    assertThat(links)
        .hasAttribute("href", Pattern.compile("#setup:~:text=Enable-,caf%C3%A9,-mode$"));
    var marked =
        page.evaluate(
            """
            Array.from(CSS.highlights.get("tessera-search-match"), (range) =>
              range.startContainer.data.slice(range.startOffset, range.endOffset))
            """);
    assertThat(marked).isEqualTo(List.of("café"));

    // The second section repeats this phrase, and the browser would open the first.
    query.fill("restart");
    assertThat(links).hasCount(2);
    assertThat(links.first()).hasAttribute("href", Pattern.compile("#setup:~:text="));
    assertThat(links.last()).hasAttribute("href", Pattern.compile("#settings$"));

    query.fill("re-si");
    assertThat(links).hasCount(1);
    query.press("Enter");
    assertThat(dialog).isHidden();
    assertThat(session.text("Then re-sign the app.")).isInViewport();
    assertThat(session.role(AriaRole.TAB, "macOS")).hasAttribute("aria-selected", "true");
  }

  @BrowserTest
  @DisplayName("the best match comes first, and equal matches keep the order of the index")
  void ranksBeforeLimitingAndKeepsIndexOrderOnTies(Session session) {
    var page = session.open("/fixtures/indexed/");
    page.evaluate(
        """
        () => {
          const pages = Array.from({length: 80}, (_, i) => ({
            url: "/" + i, title: "Item " + i, text: "needle", keywords: [], headings: []
          }));
          pages.push({...pages[0], title: "Needle", url: "/best"});
          window.fetch = async () => new Response(JSON.stringify(pages));
        }
        """);
    var dialog = session.openSearch();
    var query = dialog.getByRole(AriaRole.SEARCHBOX);
    query.fill("needle");
    var links = dialog.getByRole(AriaRole.LINK);
    assertThat(links).hasCount(50);
    assertThat(links.first()).containsText("Needle");
    assertThat(links.last()).containsText("Item 48");
    query.press("ArrowUp");
    assertThat(links.last()).isFocused();
  }

  @BrowserTest
  @DisplayName(
      "an index that arrives late returns focus to the query when it replaces the focused link")
  void delayedResultsKeepKeyboardFocus(Session session) {
    var page = session.open("/fixtures/indexed/");
    page.evaluate(
        """
        () => {
          window.fetch = () => new Promise(resolve => {
            window.finishSearch = () => resolve(new Response("[]"));
          });
        }
        """);
    var dialog = session.openSearch();
    var query = dialog.getByRole(AriaRole.SEARCHBOX);
    query.fill("fall");
    query.press("ArrowDown");
    assertThat(dialog.getByRole(AriaRole.LINK)).isFocused();
    page.evaluate("window.finishSearch()");
    assertThat(query).isFocused();
    assertThat(dialog.getByRole(AriaRole.LINK)).hasCount(0);
    query.fill("");
    assertThat(dialog.getByRole(AriaRole.LINK)).hasAccessibleName("Fallback");
  }

  @BrowserTest
  @DisplayName("the page keeps painting while the index of a large site is prepared")
  void largeIndexLeavesThePageResponsive(Session session) {
    var page = session.open("/fixtures/indexed/");
    page.evaluate(
        """
        () => {
          const text = "Résumé of a long guide. ".repeat(400);
          const pages = Array.from({length: 1500}, (_, i) => ({
            url: "/" + i, title: "Item " + i, text, keywords: [], headings: []
          }));
          const query = document.querySelector("dialog[data-search-index] input");
          const count = () => {
            if (query.ariaBusy !== "true") return;
            window.paints++;
            requestAnimationFrame(count);
          };
          window.fetch = async () => ({ok: true, json: async () => {
            window.paints = 0;
            requestAnimationFrame(count);
            return pages;
          }});
        }
        """);
    var dialog = session.openSearch();
    dialog.getByRole(AriaRole.SEARCHBOX).fill("item 1499");

    assertThat(dialog.getByRole(AriaRole.LINK)).hasAccessibleName(Pattern.compile("Item 1499"));
    assertThat((Integer) page.evaluate("window.paints")).isPositive();
  }

  @BrowserTest
  @DisplayName("the shortcut does nothing while a dialog covers the page")
  void shortcutWaitsForTheOpenDialog(Session session) {
    var page = session.open("/overlays/");
    session.button("Open modal").click();
    assertThat(session.dialog("Publish release?")).isVisible();

    page.keyboard().press("Control+K");
    assertThat(page.getByRole(AriaRole.DIALOG)).hasCount(1);
    assertThat(session.dialog("Publish release?")).isVisible();

    page.keyboard().press("Escape");
    page.keyboard().press("Control+K");
    assertThat(page.getByRole(AriaRole.SEARCHBOX)).isFocused();
  }

  private static Locator result(Locator dialog, String title) {
    return dialog.getByRole(AriaRole.LINK, new Locator.GetByRoleOptions().setName(title));
  }

  @BrowserTest
  @DisplayName(
      "an index that fails to load is requested once each time search opens, until it loads")
  void failedIndexIsRequestedOncePerOpening(Session session) {
    var page = session.open("/fixtures/indexed/");
    page.evaluate(
        """
        () => {
          const load = window.fetch;
          const failures = [
            () => { throw new TypeError("offline"); },
            () => new Response("Not found", {status: 404}),
            () => new Response("<!doctype html>"),
          ];
          window.requests = 0;
          window.fetch = async (...request) => (failures[window.requests++] ?? load)(...request);
        }
        """);
    for (var opening = 1; opening <= 3; opening++) {
      var dialog = session.openSearch();
      var query = dialog.getByRole(AriaRole.SEARCHBOX);
      for (var text : List.of("f", "fa", "fallback")) {
        query.fill(text);
        assertThat(query).not().hasAttribute("aria-busy", "true");
        assertThat(dialog.getByRole(AriaRole.LINK)).hasAccessibleName("Fallback");
      }
      assertThat(page.evaluate("window.requests")).isEqualTo(opening);
      query.press("Escape");
      assertThat(dialog).isHidden();
    }
    var dialog = session.openSearch();
    dialog.getByRole(AriaRole.SEARCHBOX).fill("installation");
    assertThat(dialog.getByRole(AriaRole.LINK)).hasCount(2);
  }

  @BrowserTest
  @DisplayName("typing as soon as search opens does not repeat a failed request")
  void typingAtOnceRequestsTheIndexOnce(Session session) {
    var page = session.open("/fixtures/indexed/");
    var requests =
        page.evaluate(
            """
            async () => {
              let requests = 0;
              window.fetch = async () => {
                requests++;
                throw new TypeError("offline");
              };
              const dialog = document.querySelector("dialog[data-search-index]");
              const opened = new Promise(done => dialog.addEventListener("toggle", done));
              dialog.showModal();
              const query = dialog.querySelector("input");
              query.value = "fallback";
              query.dispatchEvent(new Event("input", {bubbles: true}));
              await opened;
              await new Promise(done => setTimeout(done));
              return requests;
            }
            """);
    assertThat(requests).isEqualTo(1);
  }
}
