package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.Media;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Tables and code")
class DataIT {

  @BrowserTest
  @DisplayName("on a phone, a flat table turns into cards whose values carry their headers")
  void flatTableStacksIntoLabelledCards(Session session) {
    session.width(1280).open("/data/");
    var table = session.role(AriaRole.TABLE, "Service health by region");
    var gateway =
        table.getByRole(AriaRole.ROW, new Locator.GetByRoleOptions().setName("gateway us-east-1"));
    assertThat(gateway).isVisible();
    assertThat(table).hasCSS("table-layout", "fixed");
    var latency = table.locator("th[aria-sort=ascending]");
    assertThat(latency).hasAccessibleName("P99 latency");
    assertThat(latency.evaluate("th => th.getBoundingClientRect().width")).isEqualTo(144);
    var slowest = table.locator("tbody tr:last-child td:nth-child(3)");
    assertThat(slowest.innerText()).isEqualTo("11.9 ms");
    assertThat(slowest).hasCSS("font-weight", "700");
    assertThat(Session.role(table, AriaRole.COLUMNHEADER, "Region")).isVisible();
    assertThat(gateway.innerText()).doesNotContain("Region");

    session.width(360);

    assertThat(Session.role(table, AriaRole.COLUMNHEADER, "Region")).isHidden();
    assertThat(gateway.innerText())
        .containsSubsequence("Region", "us-east-1", "P99 latency", "3.4 ms");
    assertThat(Session.role(table, AriaRole.ROWHEADER, "gateway")).isVisible();
    assertThat(gateway.getByRole(AriaRole.CELL)).hasCount(4);
    assertThat(session.fitsViewport()).isTrue();
  }

  @BrowserTest
  @DisplayName("on a phone, each row below grouped headers becomes a card, the total included")
  void groupedTableStacksIntoCards(Session session) {
    session.width(Session.PHONE_WIDTH).open("/fixtures/tables/");
    var table = session.role(AriaRole.TABLE, "Sales by quarter");

    assertThat(Session.role(table, AriaRole.COLUMNHEADER, "2026")).isHidden();
    assertThat(table.locator("tfoot").innerText())
        .containsSubsequence("Total", "2026, Q1:", "12", "2026, Q2:", "15");
    var width = Session.box(table).width;
    for (var cell : table.locator("tbody :is(th, td), tfoot :is(th, td)").all()) {
      assertThat(Session.box(cell).width).as("one cell per line").isGreaterThan(width * 0.8);
    }
  }

  @BrowserTest
  @DisplayName("headers line up with the cells they label, in both writing directions")
  void headersFollowCellAlignment(Session session) {
    session.open("/data/");
    var table = session.role(AriaRole.TABLE, "Quarterly infrastructure spend");
    for (var direction : List.of("ltr", "rtl")) {
      table.evaluate("(el, dir) => el.dir = dir", direction);
      assertThat(table.locator("th").all())
          .allSatisfy(th -> assertThat(th).hasCSS("text-align", "start"));
      assertThat(Session.role(table, AriaRole.CELL, "$12,400")).hasCSS("text-align", "end");
    }
  }

  @BrowserTest(Engine.CHROMIUM)
  @DisplayName(
      "the head of a long table stays below the page header, also after scrolling sideways")
  void headFollowsPage(Session session) {
    var page = session.open("/fixtures/tables/");
    var region = session.role(AriaRole.REGION, "Sixty rows");
    var head = region.locator("thead");
    assertThat(Session.box(head).y).isGreaterThan(Session.HEIGHT / 2.0);

    region
        .getByText("30.1", new Locator.GetByTextOptions().setExact(true))
        .scrollIntoViewIfNeeded();
    region.evaluate("el => el.scrollLeft = 200");

    assertThat(page.evaluate("scrollY")).as("page scrolled").isNotEqualTo(0);
    assertThat(Session.box(head).y).isEqualTo(40);
    assertThat(Session.box(region.locator("tbody th").nth(30)).x)
        .isEqualTo(Session.box(region).x + 1);
  }

  @BrowserTest
  @DisplayName(
      "beside an outline, a wide table uses the free width and a card table the text width")
  void wideTableUsesFreeWidth(Session session) {
    session.open("/fixtures/tables/");
    var text = Session.box(session.role(AriaRole.HEADING, "Wide and long tables"));
    var wide = Session.box(session.role(AriaRole.REGION, "Twenty columns"));
    var outline = Session.box(session.role(AriaRole.NAVIGATION, "On this page"));

    assertThat(wide.x).isEqualTo(text.x);
    assertThat(wide.width).isGreaterThan(text.width * 1.3);
    assertThat(wide.x + wide.width).isLessThan(outline.x);
    assertThat(Session.box(session.role(AriaRole.REGION, "Sales by quarter")).width)
        .isLessThanOrEqualTo(text.width);

    assertThat(session.width(800).fitsViewport()).isTrue();
  }

  @BrowserTest
  @DisplayName("a shadow marks each edge of a table that hides columns, with reduced motion too")
  void edgesShowHiddenColumns(Session session) {
    session.width(Session.PHONE_WIDTH).reducedMotion().open("/fixtures/tables/");
    var wide = session.role(AriaRole.REGION, "Twenty columns");
    assertThat(edges(wide)).containsExactly(0.0, 1.0);
    wide.evaluate("el => el.scrollLeft = el.scrollWidth / 2");
    Session.waitUntil(wide, "el => getComputedStyle(el, '::before').opacity === '1'");
    assertThat(edges(wide)).containsExactly(1.0, 1.0);
    wide.evaluate("el => el.scrollLeft = el.scrollWidth");
    Session.waitUntil(wide, "el => getComputedStyle(el, '::after').opacity === '0'");
    assertThat(edges(wide)).containsExactly(1.0, 0.0);

    session.width(Session.DESKTOP_WIDTH).open("/data/");
    assertThat(edges(session.role(AriaRole.REGION, "Service health by region")))
        .containsExactly(0.0, 0.0);
  }

  /// The opacity of the shadow at the start and end edge of `region`.
  private static List<Double> edges(Locator region) {
    return Stream.of("::before", "::after")
        .map(box ->
            Session.number(
                region.evaluate("(el, box) => Number(getComputedStyle(el, box).opacity)", box)))
        .toList();
  }

  @BrowserTest
  @DisplayName("on paper, no table column and no end of a code line is cut off")
  void printShowsEverything(Session session) {
    // The width between 2cm margins on A4. Chromium shrinks wider content to two thirds at most.
    var paper = 642;
    var page = session.width(paper).open("/fixtures/tables/");
    page.emulateMedia(new Page.EmulateMediaOptions().setMedia(Media.PRINT));

    var region = session.role(AriaRole.REGION, "Twenty columns");
    assertThat(region).hasCSS("overflow-x", "visible");
    for (var cell : region.locator("th, td").all()) {
      var box = Session.box(cell);
      assertThat(box.x + box.width).isLessThanOrEqualTo(paper * 1.5);
      assertThat(cell.evaluate("el => el.scrollWidth <= el.clientWidth")).isEqualTo(true);
    }
    var head = page.locator("thead").last();
    var below = Session.box(page.locator("tbody").last());
    assertThat(Session.box(head).y + Session.box(head).height).isEqualTo(below.y);
    assertThat(page.locator("pre").evaluate("el => el.scrollWidth <= el.clientWidth"))
        .isEqualTo(true);
  }

  @BrowserTest
  @DisplayName("far-off list entries skip rendering until scrolled near, at their reserved size")
  void longListSkipsFarOffEntries(Session session) {
    session.open("/data/");
    var title = session.text("Release 1.1");
    var entry = title.locator("xpath=..");
    var text = entry.locator("p");

    assertThat(entry).hasCSS("content-visibility", "auto");
    assertThat(entry).hasCSS("contain-intrinsic-block-size", "auto 48px");
    assertThat(entry.evaluate("el => el.getBoundingClientRect().height"))
        .isEqualTo(
            entry.evaluate(
                "el => 48 + parseFloat(getComputedStyle(el).paddingBlockStart)"
                    + " + parseFloat(getComputedStyle(el).paddingBlockEnd)"
                    + " + parseFloat(getComputedStyle(el).borderBlockStartWidth)"
                    + " + parseFloat(getComputedStyle(el).borderBlockEndWidth)"));
    assertThat(text.evaluate("el => el.checkVisibility({ contentVisibilityAuto: true })"))
        .isEqualTo(false);
    assertThat(title).isAttached();

    entry.scrollIntoViewIfNeeded();

    Session.waitUntil(text, "el => el.checkVisibility({ contentVisibilityAuto: true })");
    assertThat(text).isVisible();
  }

  @BrowserTest
  @DisplayName("on a phone, a grouped table keeps its grid and scrolls from the keyboard")
  void groupedTableScrollsFromKeyboard(Session session) {
    var page = session.width(360).open("/data/");
    var region = session.role(AriaRole.REGION, "Quarterly infrastructure spend");
    assertThat(Session.role(region, AriaRole.COLUMNHEADER, "Second quarter")).isAttached();

    region.scrollIntoViewIfNeeded();
    region.focus();
    page.keyboard().press("ArrowRight");

    Session.waitUntil(region, "el => el.scrollLeft > 0");
    assertThat(session.fitsViewport()).isTrue();
  }

  @BrowserTest
  @DisplayName("on a phone, a long code line scrolls from the keyboard")
  void codeScrollsFromKeyboard(Session session) {
    var page = session.width(Session.PHONE_WIDTH).open("/data/");
    var code = codeBlock(page);
    code.scrollIntoViewIfNeeded();

    code.focus();
    page.keyboard().press("ArrowRight");

    Session.waitUntil(code, "el => el.scrollLeft > 0");
    assertThat(session.fitsViewport()).isTrue();
  }

  @BrowserTest
  @DisplayName(
      "added, deleted and highlighted code lines look different, and a diff beats a highlight")
  void codeLineStatesAreDistinct(Session session) {
    var page = session.open("/data/");
    var code = codeBlock(page);
    code.scrollIntoViewIfNeeded();

    var highlighted = lineBackground(page, code, "public Content expand");
    var deleted = lineBackground(page, code, "-  return div()");
    var highlightedAndAdded = lineBackground(page, code, "+  var dialog");
    var added = lineBackground(page, code, "+  return dialog()");
    var plain = lineBackground(page, code, "}");

    assertThat(Screenshots.difference(highlighted, plain))
        .as("highlighted vs plain")
        .isGreaterThan(4);
    assertThat(Screenshots.difference(added, plain)).as("added vs plain").isGreaterThan(4);
    assertThat(Screenshots.difference(deleted, plain)).as("deleted vs plain").isGreaterThan(4);
    assertThat(Screenshots.difference(added, deleted)).as("added vs deleted").isGreaterThan(4);
    assertThat(Screenshots.difference(added, highlighted))
        .as("added vs highlighted")
        .isGreaterThan(4);
    assertThat(Screenshots.difference(highlightedAndAdded, added))
        .as("a highlighted added line looks added")
        .isLessThan(1);
  }

  @BrowserTest
  @DisplayName(
      "an annotated name in code describes itself on hover and focus, and leads to its page")
  void annotatedCodeDescribesAndLinks(Session session) {
    var page = session.open("/data/");
    var code =
        page.locator("pre").filter(new Locator.FilterOptions().setHasText("var plans = CardGrid"));
    var name = code.getByRole(AriaRole.LINK);
    var tooltip = session.tooltip("Cards in columns that fit the page");
    name.scrollIntoViewIfNeeded();

    assertThat(name).hasAccessibleDescription("Cards in columns that fit the page");
    name.hover();
    assertThat(tooltip).isVisible();
    Session.assertNextTo(tooltip, name);
    page.mouse().move(0, 0);
    assertThat(tooltip).isHidden();

    code.focus();
    page.keyboard().press("Tab");
    assertThat(name).isFocused();
    assertThat(tooltip).isVisible();
    page.keyboard().press("Enter");
    assertThat(page).hasURL(Pattern.compile("/layout/$"));
  }

  @BrowserTest
  @DisplayName("keyboard controls wrap one listing and copy the annotated source verbatim")
  void codeControls(Session session) {
    var page = session.width(360).open("/data/");
    page.evaluate(
        """
        Object.defineProperty(navigator, "clipboard", {value: {
          writeText: async text => {
            if (window.copied) throw new Error("denied");
            window.copied = text;
          }
        }})
        """);
    // The first listing has its controls in its header, the second in a toolbar of its own.
    var wrap = session.button("Wrap").first();
    wrap.focus();
    page.keyboard().press("Space");
    assertThat(wrap).hasAttribute("aria-pressed", "true");
    assertThat(codeBlock(page).locator(".code-line").first()).hasCSS("white-space", "pre-wrap");
    assertThat(session.button("Wrap").last()).hasAttribute("aria-pressed", "false");
    page.keyboard().press("Space");
    assertThat(codeBlock(page).locator(".code-line").first()).hasCSS("white-space", "pre");

    var toolbar = page.locator(".code-block-wrapper > .code-toolbar");
    var copy = Session.role(toolbar, AriaRole.BUTTON, "Copy");
    copy.focus();
    page.keyboard().press("Enter");
    assertThat(toolbar.locator("[aria-live]")).hasText("Copied");
    assertThat(page.evaluate("window.copied"))
        .isEqualTo(
            "var plans = CardGrid.of(CssLength.rem(16), starter, team);\n\n"
                + " \n"
                + "return main(heading, plans);\n");
    var blank = page.locator(".code-pre.is-plain .code-line:empty").first();
    assertThat(Session.box(blank).height).isPositive();
    page.keyboard().press("Enter");
    assertThat(toolbar.locator("[aria-live]")).hasText("Copy failed");
    assertThat(copy).isFocused();
    assertThat(session.fitsViewport()).isTrue();
  }

  private static Locator codeBlock(Page page) {
    return page.locator("pre")
        .filter(new Locator.FilterOptions().setHasText("closedBy(ClosedBy.ANY)"));
  }

  /// The mean color of the empty end of the code line that starts with `start`.
  private static double[] lineBackground(Page page, Locator code, String start) {
    var line = code.getByText(start).first();
    var lineBox = Session.box(line);
    var codeBox = Session.box(code);
    var right = codeBox.x + codeBox.width - 12;
    return Screenshots.meanColor(page, right - 24, lineBox.y + lineBox.height / 2 - 2, 24, 4);
  }
}
