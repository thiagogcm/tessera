package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.ForcedColors;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Accessibility")
class AccessibilityIT {

  /// Something that opens on top of a page, and how a visitor opens it.
  record Overlay(
      String name, String route, Consumer<Session> open, Function<Session, Locator> shown) {
    @Override
    public String toString() {
      return name;
    }
  }

  static List<String> routes() {
    return SiteSmokeIT.routes();
  }

  static List<Overlay> overlays() {
    return List.of(
        new Overlay(
            "search palette",
            "/",
            s -> s.button("Search").click(),
            s -> s.page().getByRole(AriaRole.DIALOG)),
        new Overlay(
            "Pages menu", "/", s -> s.button("Pages").click(), s -> s.link("Layout").first()),
        new Overlay(
            "inspector drawer",
            "/",
            s -> s.button("Inspector").click(),
            s -> s.dialog("Compiler & Cascade Inspector")),
        new Overlay(
            "modal dialog",
            "/overlays/",
            s -> s.button("Open modal").click(),
            s -> s.dialog("Publish release?")),
        new Overlay(
            "start drawer",
            "/overlays/",
            s -> s.button("Open start drawer").click(),
            s -> s.dialog("Filters")),
        new Overlay(
            "popover",
            "/overlays/",
            s -> s.button("Toggle popover").click(),
            s -> s.text("Click outside or press Escape to close.")),
        new Overlay(
            "tooltip",
            "/overlays/",
            s -> s.button("Hover me").hover(),
            s -> s.page().getByRole(AriaRole.TOOLTIP)),
        new Overlay(
            "footnote preview",
            "/docs/",
            s -> s.link("Footnote 2").hover(),
            s -> s.page().getByRole(AriaRole.TOOLTIP)));
  }

  @BrowserTest(cases = "routes")
  @DisplayName("pages have no WCAG A/AA violations in light or dark mode")
  void pagesHaveNoViolations(Session session, String route) {
    // Settled pages: entry animations would otherwise skew contrast.
    session.reducedMotion().open(route);

    assertNoViolations(session, route);
  }

  @BrowserTest(cases = "overlays")
  @DisplayName("open overlays have no WCAG A/AA violations in light or dark mode")
  void openOverlaysHaveNoViolations(Session session, Overlay overlay) {
    session.reducedMotion().open(overlay.route());
    overlay.open().accept(session);
    assertThat(overlay.shown().apply(session)).isVisible();

    assertNoViolations(session, "the open " + overlay);
  }

  /// Audits the page as it is now in both color schemes.
  private static void assertNoViolations(Session session, String subject) {
    var page = session.page();
    var softly = new SoftAssertions();
    for (var scheme : List.of(ColorScheme.LIGHT, ColorScheme.DARK)) {
      session.colorScheme(scheme);
      // Controls fade to the colors of the new scheme.
      page.waitForFunction(
          "() => !document.getAnimations().some((a) => a instanceof CSSTransition)");
      softly.assertThat(Axe.violations(page)).as("axe on %s in %s", subject, scheme).isEmpty();
    }
    softly.assertAll();
  }

  @BrowserTest
  @DisplayName("in forced colors, a switch shows whether it is on")
  void switchStateSurvivesForcedColors(Session session) {
    forcedColors(session).open("/forms/");
    var toggle = session.role(AriaRole.SWITCH, "Weekly digest");
    toggle.scrollIntoViewIfNeeded();
    var off = toggle.screenshot();

    toggle.check();

    assertThat(toggle).isChecked();
    assertThat(toggle.screenshot()).as("on and off look different").isNotEqualTo(off);
  }

  @BrowserTest
  @DisplayName("in forced colors, the selected tab and current page stand out")
  void selectionSurvivesForcedColors(Session session) {
    var page = forcedColors(session).open("/navigation/");
    var nav = session.role(AriaRole.NAVIGATION, "Primary navigation");
    DisclosureIT.assertUnderlined(
        page, Session.link(nav, "Navigation"), Session.link(nav, "Forms"));

    var java = session.role(AriaRole.TAB, "Java");
    java.scrollIntoViewIfNeeded();
    DisclosureIT.assertUnderlined(page, java, session.role(AriaRole.TAB, "HTML"));
  }

  @BrowserTest
  @DisplayName("in forced colors, the selected pill stays underlined as selection moves")
  void pillSelectionSurvivesForcedColors(Session session) {
    forcedColors(session).open("/");
    var expand = session.role(AriaRole.TAB, "1. Expand");
    var link = session.role(AriaRole.TAB, "2. Link");
    assertThat(expand).hasCSS("text-decoration-line", "underline");
    assertThat(link).hasCSS("text-decoration-line", "none");

    expand.press("ArrowRight");

    assertThat(link).hasCSS("text-decoration-line", "underline");
    assertThat(expand).hasCSS("text-decoration-line", "none");
  }

  @BrowserTest
  @DisplayName("in forced colors, the focused search result is visibly focused")
  void searchFocusSurvivesForcedColors(Session session) {
    var page = forcedColors(session).open("/");
    var dialog = SearchIT.openSearch(session);
    dialog.getByRole(AriaRole.SEARCHBOX).fill("drawer");
    var first = dialog.getByRole(AriaRole.LINK).first();
    var resting = first.screenshot();

    page.keyboard().press("ArrowDown");

    assertThat(first).isFocused();
    assertThat(first.screenshot()).as("focused and resting result").isNotEqualTo(resting);
  }

  private static Session forcedColors(Session session) {
    session
        .page()
        .emulateMedia(new Page.EmulateMediaOptions().setForcedColors(ForcedColors.ACTIVE));
    return session.reducedMotion();
  }
}
