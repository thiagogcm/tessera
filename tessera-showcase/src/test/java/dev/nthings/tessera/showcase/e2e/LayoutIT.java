package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import com.microsoft.playwright.ElementHandle;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Mouse;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.BoundingBox;
import com.microsoft.playwright.options.Media;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Layout and content")
class LayoutIT {
  @BrowserTest
  @DisplayName("generated layers paint independently and leave the link clickable")
  void decorations(Session session) {
    var page = session.open("/layout/");
    var link = session.link("Open documentation");
    link.scrollIntoViewIfNeeded();
    assertThat(link).hasCSS("isolation", "isolate");
    for (var box : List.of("::before", "::after")) {
      assertThat(
              link.evaluate(
                  "(el, box) => getComputedStyle(el, box).borderRadius"
                      + " === getComputedStyle(el).borderRadius",
                  box))
          .isEqualTo(true);
    }
    assertThat(link.evaluate("el => getComputedStyle(el,'::before').backgroundImage.toString()"))
        .asString()
        .contains("radial-gradient");
    assertThat(link.evaluate("el => getComputedStyle(el,'::after').maskComposite"))
        .asString()
        .startsWith("exclude");
    assertThat(link.evaluate("el => getComputedStyle(el,'::after').pointerEvents"))
        .isEqualTo("none");
    link.hover();
    Session.waitUntil(link, "el => getComputedStyle(el, '::before').opacity === '0.25'");
    link.click();
    assertThat(page).hasURL(session.url("/docs/"));
  }

  @BrowserTest
  @DisplayName("lists in long text keep their markers beside the text, at each depth and in quotes")
  void listMarkers(Session session) {
    var page = session.open("/fixtures/text/");
    for (var container : List.of("layout", "prose")) {
      var text = page.locator("[data-scope-id=" + container + "] section");
      var edge = Session.box(text.locator("> p")).x;
      var item = indent(text.getByText("Item", EXACT), edge);
      assertThat(item).as(container).isGreaterThanOrEqualTo(20);
      assertThat(indent(text.getByText("Nested", EXACT), edge)).isEqualTo(2 * item);
      var quote = indent(text.getByText("Quote", EXACT), edge);
      assertThat(indent(text.getByText("Quoted", EXACT), edge)).isEqualTo(quote + item);
      // Its numbers are part of its own layout.
      assertThat(indent(text.locator("> ol"), edge)).isZero();
    }
  }

  @BrowserTest
  @DisplayName("a heading stands nearer to its own text than to the text before, and never smaller")
  void headingsLeadTheirText(Session session) {
    var page = session.open("/fixtures/article/");
    for (var container : List.of("layout", "prose")) {
      var text = page.locator("[data-scope-id=" + container + "]");
      for (var level = 1; level <= 6; level++) {
        var heading = text.getByRole(AriaRole.HEADING, level(level));
        var first = text.getByText("First paragraph at level " + level);
        var second = text.getByText("Second paragraph").nth(level - 1);
        assertThat(fontSize(heading)).isGreaterThanOrEqualTo(fontSize(first));
        var paragraphs = gap(first, second);
        assertThat(paragraphs).isPositive().isLessThan(lineHeight(first));
        assertThat(gap(heading, first)).isLessThan(paragraphs);
        if (level > 1) {
          var before = text.getByText("Second paragraph").nth(level - 2);
          assertThat(gap(before, heading)).isGreaterThan(paragraphs);
        }
      }
    }
    assertThat(session.width(Session.PHONE_WIDTH).fitsViewport())
        .as("a word wider than the page breaks, and a formula scrolls")
        .isTrue();
    for (var formula : page.locator("math").all()) {
      var start = formula.locator("mn").first();
      var end = formula.locator("mi");
      start.scrollIntoViewIfNeeded();
      assertThat(start).isInViewport();
      assertThat(end).not().isInViewport();
      end.scrollIntoViewIfNeeded();
      assertThat(end).isInViewport();
    }
  }

  @BrowserTest
  @DisplayName("an outline longer than the window scrolls by itself and leaves room for the text")
  void longOutlineStaysInWindow(Session session) {
    var page = session.open("/fixtures/handbook/");
    page.evaluate("scrollTo(0, 2000)");
    var outline = Session.box(page.locator("aside"));
    assertThat(outline.y).isPositive();
    assertThat(outline.y + outline.height).isLessThan(Session.HEIGHT);
    session.link("Rule 60").click();
    assertThat(session.role(AriaRole.HEADING, "Rule 60")).isInViewport();

    session.width(Session.PHONE_WIDTH).open("/fixtures/handbook/");
    assertThat(session.role(AriaRole.HEADING, "A long handbook")).isInViewport();

    page.emulateMedia(new Page.EmulateMediaOptions().setMedia(Media.PRINT));
    var last = Session.box(session.link("Rule 60"));
    assertThat(last.y + last.height)
        .as("paper lists every section before the text")
        .isLessThan(Session.box(session.role(AriaRole.HEADING, "A long handbook")).y);
  }

  @BrowserTest(Engine.CHROMIUM)
  @DisplayName("the outline follows the reader, and holds still while the pointer browses it")
  void outlineFollowsReader(Session session) {
    var page = session.open("/fixtures/handbook/");
    var inText = session.role(AriaRole.HEADING, "A long handbook");
    inText.hover();
    page.evaluate("document.getElementById('rule-40').scrollIntoView()");
    assertThat(session.link("Rule 40")).isInViewport();
    assertThat(session.link("Rule 1")).not().isInViewport();

    page.locator("aside").hover();
    page.mouse().wheel(0, -5000);
    assertThat(session.link("Rule 1")).isInViewport();
    page.evaluate("document.getElementById('rule-41').scrollIntoView()");
    assertThat(session.link("Rule 1")).isInViewport();

    page.mouse().move(200, 200);
    assertThat(session.link("Rule 41")).isInViewport();
  }

  private static Locator.GetByRoleOptions level(int level) {
    return new Locator.GetByRoleOptions().setLevel(level);
  }

  private static double gap(Locator above, Locator below) {
    var box = Session.box(above);
    return Session.box(below).y - box.y - box.height;
  }

  private static double lineHeight(Locator element) {
    return Session.number(element.evaluate("el => parseFloat(getComputedStyle(el).lineHeight)"));
  }

  private static final Locator.GetByTextOptions EXACT =
      new Locator.GetByTextOptions().setExact(true);

  private static double indent(Locator element, double edge) {
    return Session.box(element).x - edge;
  }

  @BrowserTest
  @DisplayName("a small viewport requests only the smaller preloaded hero")
  void smallHero(Session session) {
    session.width(Session.PHONE_WIDTH);
    assertHeroRequest(session, "/assets/docs-banner-compact.svg");
  }

  @BrowserTest
  @DisplayName("at the breakpoint the wide hero loads once and changes aspect ratio on resize")
  void heroBoundary(Session session) {
    session.width(640);
    assertHeroRequest(session, "/assets/docs-banner.svg");
    var hero = session.page().getByAltText("Tessera documentation banner");
    assertThat(Session.box(hero).width / Session.box(hero).height).isCloseTo(2.5, within(0.03));
    session.width(639);
    Session.waitUntil(
        hero, "el => el.currentSrc.endsWith('docs-banner-compact.svg') && el.complete");
    assertThat(Session.box(hero).width / Session.box(hero).height).isCloseTo(1.5, within(0.03));
  }

  private static void assertHeroRequest(Session session, String path) {
    var requests = new ArrayList<String>();
    session
        .page()
        .onRequest(request -> {
          if (request.url().contains("/assets/docs-banner")) {
            requests.add(request.url());
          }
        });
    var hero = session.open("/docs/").getByAltText("Tessera documentation banner");
    hero.evaluate("el => el.decode()");
    assertThat(hero).hasJSProperty("currentSrc", session.url(path));
    assertThat(requests).containsExactly(session.url(path));
  }

  @BrowserTest
  @DisplayName("a crop drawn wider than the small file loads the full image")
  void largeCrop(Session session) {
    assertCropFile(session, 479, "/assets/coast.svg");
  }

  @BrowserTest
  @DisplayName("a crop that the small file covers loads only the small file")
  void smallCrop(Session session) {
    session.width(Session.PHONE_WIDTH);
    assertCropFile(session, 250, "/assets/coast-small.svg");
  }

  private static void assertCropFile(Session session, int width, String path) {
    var image = session.open("/layout/").getByAltText("Lighthouse at dusk");
    resize(image.locator(".."), width);
    image.scrollIntoViewIfNeeded();
    Session.waitUntil(image, "el => el.complete && el.naturalWidth > 0");
    assertThat(image).hasJSProperty("currentSrc", session.url(path));
    double fileWidth = path.endsWith("-small.svg") ? 540 : 1080;
    assertThat(Session.box(image).height * 1.8).isLessThanOrEqualTo(fileWidth);
  }

  @BrowserTest
  @DisplayName("the lantern stays centered on the cropped axis when the frame changes shape")
  void focusAcrossCrops(Session session) {
    var page = session.open("/layout/");
    var image = page.getByAltText("Lighthouse at dusk");
    image.scrollIntoViewIfNeeded();
    // Firefox rejects decode() on a lazy image whose request has not started.
    Session.waitUntil(image, "el => el.complete && el.naturalWidth > 0");
    image.evaluate("el => el.decode()");
    for (int width : new int[] {320, 479, 480, 555, 300}) {
      resize(image.locator(".."), width);
      Session.center(image);
      var box = Session.box(image);
      boolean wide = width >= 480;
      assertThat(box.width).isCloseTo(width, within(0.1));
      assertThat(box.height).isCloseTo(wide ? width / 3.0 : width, within(0.1));
      var x = box.x + box.width * (wide ? 2.0 / 3 : 0.5);
      var y = box.y + box.height * (wide ? 0.5 : 0.35);
      var color = Screenshots.meanColor(page, x - 2, y - 2, 4, 4);
      assertThat(Screenshots.difference(color, new double[] {255, 223, 114}))
          .as("lantern at %s", width)
          .isLessThan(5);
    }
  }

  @BrowserTest
  @DisplayName("content frames align full, wide and nested content in both directions")
  void frameAlignment(Session session) {
    session.open("/layout/");
    var intro = session.text("Opening paragraph");
    var map = session.text("Trail map");
    var panorama = session.text("Ridge panorama");
    var photo = session.page().getByAltText("Wide banner");
    var caption = session.text("Inset caption");
    var frame = intro.locator("xpath=../..");
    for (var direction : new String[] {"ltr", "rtl"}) {
      frame.evaluate("(el, dir) => el.dir = dir", direction);
      // Container width, reading measure and wide measure with a 16 to 28px fluid gutter.
      for (var sample :
          new double[][] {
            {600, 260, 460}, {440, 260, 396}, {240, 208, 208}, {500.5, 260, 450.45}
          }) {
        resize(frame, sample[0]);
        var outer = Session.box(frame);
        var start = outer.x + (outer.width - sample[1]) / 2;
        assertInlineBox(intro, start, sample[1]);
        assertInlineBox(caption, start, sample[1]);
        assertInlineBox(caption.locator(".."), outer.x, outer.width);
        assertInlineBox(map, outer.x + (outer.width - sample[2]) / 2, sample[2]);
        var spanStart = direction.equals("ltr") ? start : outer.x;
        var spanWidth = (outer.width + sample[1]) / 2;
        assertInlineBox(panorama, spanStart, spanWidth);
        // The image is 200px wide, so it reaches the frame's edge only by filling its placement.
        assertInlineBox(photo, spanStart, spanWidth);
        assertThat(frame.evaluate("el => el.scrollWidth <= el.clientWidth")).isEqualTo(true);
      }
    }
  }

  private static void assertInlineBox(Locator item, double x, double width) {
    var box = Session.box(item);
    assertThat(box.x).as("left edge of %s", item).isCloseTo(x, within(0.1));
    assertThat(box.width).as("width of %s", item).isCloseTo(width, within(0.1));
  }

  @BrowserTest
  @DisplayName(
      "fluid sizes hit their anchors and interpolate separately for container and viewport")
  void fluidSizes(Session session) {
    session.open("/layout/");
    var title = session.text("Coastal light");
    var caption = session.text("Notes from the shore");
    var frame = title.locator("..");
    for (var sample :
        new double[][] {
          {280, 20, 12}, {320, 20, 12}, {380.5, 26.05, 18.05}, {440, 32, 24},
          {500, 35, 21}, {560, 38, 18}, {600, 38, 18}, {320, 20, 12}
        }) {
      resize(frame, sample[0]);
      assertThat(fontSize(title))
          .as("headline at %s", sample[0])
          .isCloseTo(sample[1], within(0.05));
      var padding =
          Session.number(
              title.evaluate("el => parseFloat(getComputedStyle(el).paddingInlineStart)"));
      assertThat(padding).as("inset at %s", sample[0]).isCloseTo(sample[2], within(0.05));
      assertThat(fontSize(caption)).isCloseTo(18, within(0.05));
    }
    session.width(900);
    assertThat(fontSize(caption)).isCloseTo(16, within(0.05));
    session.width(Session.PHONE_WIDTH);
    assertThat(fontSize(caption)).isCloseTo(14, within(0.05));
  }

  @BrowserTest
  @DisplayName(
      "a responsive grid keeps the same panels and restores their own display after resizing")
  void responsiveGrid(Session session) {
    session.open("/layout/");
    var story = session.text("Field report");
    var notes = session.text("Photo notes");
    var more = session.text("More stories");
    var frame = story.locator("xpath=../..");
    var panel = Objects.requireNonNull(more.elementHandle());
    for (int width : new int[] {580, 360, 320, 620}) {
      resize(frame, width);
      var lead = Session.box(story);
      var caption = Session.box(notes);
      assertThat(panel.evaluate("el => el.isConnected")).isEqualTo(true);
      if (width >= 580) {
        assertThat(more).hasCSS("display", "flex");
        var rail = Session.box(more);
        assertThat(rail.x).isGreaterThan(lead.x + lead.width);
        assertThat(rail.width).isCloseTo(168, within(0.1));
        assertThat(lead.height).isCloseTo(96, within(0.1));
        assertThat(rail.y + rail.height).isCloseTo(caption.y + caption.height, within(0.1));
      } else {
        assertThat(more).isHidden();
        if (width >= 360) {
          assertThat(caption.width).isCloseTo(128, within(0.1));
          assertThat(caption.x).isGreaterThan(lead.x + lead.width);
        } else {
          assertThat(caption.x).isCloseTo(lead.x, within(0.1));
          assertThat(caption.y).isGreaterThan(lead.y + lead.height);
        }
      }
    }
  }

  @BrowserTest
  @DisplayName("container breakpoints switch at exact widths without changing the viewport")
  void breakpointEdges(Session session) {
    session.open("/layout/");
    var first = session.text("Draft copy");
    var second = session.text("Review edits");
    var third = session.text("Publish issue");
    var frame = first.locator("xpath=../..");
    for (double width : new double[] {359.5, 360, 539.5, 540, 359.5}) {
      resize(frame, width);
      var start = Session.box(first);
      assertThat(Session.box(second).x > start.x)
          .as("second column at %s", width)
          .isEqualTo(width >= 360);
      assertThat(Session.box(third).y == start.y)
          .as("third column at %s", width)
          .isEqualTo(width >= 540);
    }
  }

  @BrowserTest
  @DisplayName("grids put tiles side by side on wide screens and stack them on phones")
  void gridsReflowWithWidth(Session session) {
    session.open("/layout/");
    var one = Session.box(session.text("One"));
    var two = Session.box(session.text("Two"));
    var wide = Session.box(session.text("Span 2 columns"));
    var cell = Session.box(session.text("Cell").first());
    assertThat(two.y).as("One and Two on one row").isCloseTo(one.y, within(1.0));
    assertThat(wide.width).as("a two-column cell spans two cells").isGreaterThan(cell.width * 1.8);

    session.width(Session.PHONE_WIDTH);

    one = Session.box(session.text("One"));
    two = Session.box(session.text("Two"));
    assertThat(two.x).as("Two below One").isCloseTo(one.x, within(1.0));
    assertThat(two.y).isGreaterThan(one.y + one.height - 1);
    assertThat(Session.box(session.text("Span 2 columns")).width)
        .as("spans collapse on a phone")
        .isCloseTo(Session.box(session.text("Cell").first()).width, within(1.0));
  }

  @BrowserTest
  @DisplayName("a named span shares its outer edges with the two tracks above it")
  void namedSpan(Session session) {
    session.open("/layout/");
    for (int width : new int[] {1100, Session.PHONE_WIDTH}) {
      session.width(width);
      var first = Session.box(session.text("Build"));
      var last = Session.box(session.text("Test"));
      var result = Session.box(session.text("All checks passed"));
      assertThat(result.x).isCloseTo(first.x, within(1.0));
      assertThat(result.x + result.width).isCloseTo(last.x + last.width, within(1.0));
      assertThat(result.y).isGreaterThan(first.y);
    }
  }

  @BrowserTest
  @DisplayName("a two-row cover and its stories collapse into one column")
  void responsiveAreas(Session session) {
    session.open("/layout/");
    var cover = Session.box(session.text("Cover art"));
    var story = Session.box(session.text("Lead story"));
    var credits = Session.box(session.text("Contributors"));
    assertThat(story.x).isGreaterThan(cover.x + cover.width);
    assertThat(story.y).isCloseTo(cover.y, within(1.0));
    assertThat(credits.x).isCloseTo(story.x, within(1.0));
    assertThat(credits.y + credits.height).isCloseTo(cover.y + cover.height, within(1.0));

    session.width(Session.PHONE_WIDTH);
    cover = Session.box(session.text("Cover art"));
    story = Session.box(session.text("Lead story"));
    credits = Session.box(session.text("Contributors"));
    assertThat(cover.x).isCloseTo(story.x, within(1.0));
    assertThat(credits.x).isCloseTo(story.x, within(1.0));
    assertThat(story.y).isGreaterThan(cover.y + cover.height);
    assertThat(credits.y).isGreaterThan(story.y + story.height);
  }

  @BrowserTest
  @DisplayName("card footers line up across a row")
  void cardFootersLineUp(Session session) {
    session.open("/layout/");
    var shortCard = card(session, "Stretched link");
    var longCard = card(session, "Release notes");
    assertThat(Session.box(longCard).y)
        .as("cards on one row")
        .isCloseTo(Session.box(shortCard).y, within(1.0));

    assertThat(Session.box(session.button("Save for later")).y)
        .isCloseTo(Session.box(session.button("Read more")).y, within(1.0));
  }

  @BrowserTest
  @DisplayName("a stretched-link card opens its page from anywhere but its own buttons")
  void stretchedLinkCard(Session session) {
    var page = session.open("/layout/");

    session.button("Save for later").click();
    assertThat(page).hasURL(session.url("/layout/"));

    var body = session.text("Click anywhere on this card to open the Data page.");
    var box = Session.box(body);
    page.mouse().click(box.x + box.width / 2, box.y + box.height / 2);
    assertThat(page).hasURL(session.url("/data/"));
  }

  @BrowserTest
  @DisplayName(
      "a component inside prose looks the same as outside it, while prose styles its own text")
  void proseLeavesComponentsAlone(Session session) {
    var page = session.open("/layout/");
    var titles = session.role(AriaRole.HEADING, "Changelog");
    assertThat(titles).hasCount(2);
    var stage = page.locator("#prose");
    var paragraph = page.getByText("Every interaction on this site");

    assertThat(look(titles.last())).as("card title inside prose").isEqualTo(look(titles.first()));
    assertThat(Session.box(paragraph).width)
        .as("prose keeps a reading measure")
        .isLessThan(Session.box(stage).width * 0.9);
  }

  @BrowserTest
  @DisplayName("a description list pairs each term with its definition on wide screens")
  void descriptionListPairsTerms(Session session) {
    session.open("/layout/");
    var term = Session.box(session.text("Runtime"));
    var definition = Session.box(session.text("Latest Chromium + Firefox"));

    assertThat(definition.y).isCloseTo(term.y, within(2.0));
    assertThat(definition.x).isGreaterThan(term.x + term.width);
  }

  @BrowserTest
  @DisplayName(
      "local density recomputes padding inside a section and stops at a nested theme or sibling")
  void localDensity(Session session) {
    session.open("/fixtures/density-regular/");
    var regular = Session.box(session.button("Cancel")).height;
    assertThat(Session.box(session.button("Preview")).height).isLessThan(regular);
    assertThat(Session.box(session.button("Reset density")).height).isEqualTo(regular);
  }

  @BrowserTest
  @DisplayName("a sidebar and a switcher respond to their own width at the exact threshold")
  void intrinsicLayouts(Session session) {
    session.open("/layout/");
    var container = session.text("Outline").locator("xpath=../..");
    resize(container, 424);
    var rail = Session.box(session.text("Outline"));
    var article = Session.box(session.text("Chapter notes"));
    assertThat(rail.width).isCloseTo(144, within(0.1));
    assertThat(article.width).isCloseTo(268, within(0.1));
    assertThat(article.y).isCloseTo(rail.y, within(0.1));
    var draft = Session.box(session.text("Draft"));
    var print = Session.box(session.text("Print"));
    assertThat(print.y).isCloseTo(draft.y, within(0.1));
    assertThat(print.width).isCloseTo(400.0 / 3, within(0.1));

    resize(container, 423.5);
    for (String label : new String[] {"Outline", "Chapter notes", "Draft", "Edit", "Print"}) {
      assertThat(Session.box(session.text(label)).width).as(label).isCloseTo(423.5, within(0.1));
    }
  }

  @BrowserTest
  @DisplayName("compact density tightens spacing and keeps text the same size")
  void compactDensityTightensSpacing(Session session) {
    var page = session.open("/fixtures/density-regular/");
    var regularButton = Session.box(session.button("Publish"));
    var regularField = Session.box(page.getByLabel("Release name"));
    var regularText = fontSize(session.button("Publish"));

    session.open("/fixtures/density-compact/");
    var compactButton = Session.box(session.button("Publish"));
    var compactField = Session.box(page.getByLabel("Release name"));

    assertThat(compactButton.height).isLessThan(regularButton.height);
    assertThat(compactField.height).isLessThan(regularField.height);
    assertThat(fontSize(session.button("Publish"))).isEqualTo(regularText);
  }

  @BrowserTest
  @DisplayName("in a container widened by dragging, a link still shows its hover style")
  void hoverBeatsContainerStyle(Session session) {
    var page = session.open("/motion/");
    var link = session.link("More layouts");
    Session.center(link);
    var corner = resizableBox(link);
    var narrow = color(link);

    page.mouse().move(corner.x + corner.width - 3, corner.y + corner.height - 3);
    page.mouse().down();
    page.mouse()
        .move(
            corner.x + corner.width + 300,
            corner.y + corner.height - 3,
            new Mouse.MoveOptions().setSteps(10));
    page.mouse().up();
    assertThat(resizableBox(link).width).isGreaterThan(corner.width);
    page.mouse().move(0, 0);
    var wide = color(link);
    link.hover();
    var hovered = color(link);

    assertThat(wide).as("wide container restyles the link").isNotEqualTo(narrow);
    assertThat(hovered).as("hover wins over the container style").isNotEqualTo(wide);
  }

  /// Gives `element` an inline size of `px` pixels, as dragging its corner would.
  private static void resize(Locator element, double px) {
    element.evaluate("(el, px) => el.style.inlineSize = px + 'px'", px);
  }

  private static Locator card(Session session, String title) {
    var heading = session.role(AriaRole.HEADING, title);
    return session
        .page()
        .getByRole(AriaRole.ARTICLE)
        .filter(new Locator.FilterOptions().setHas(heading))
        .first();
  }

  private static BoundingBox resizableBox(Locator inside) {
    var resizable =
        (ElementHandle)
            inside.evaluateHandle(
                """
                el => {
                  while (getComputedStyle(el).resize === 'none') el = el.parentElement;
                  return el;
                }
                """);
    return Objects.requireNonNull(resizable.boundingBox());
  }

  private static String look(Locator element) {
    return (String)
        element.evaluate(
            """
            el => {
              const s = getComputedStyle(el);
              return [s.fontSize, s.fontWeight, s.color, s.marginBlockStart, s.lineHeight].join(' ');
            }
            """);
  }

  private static String color(Locator element) {
    return (String) element.evaluate("el => getComputedStyle(el).color");
  }

  private static double fontSize(Locator element) {
    return Session.number(element.evaluate("el => parseFloat(getComputedStyle(el).fontSize)"));
  }
}
