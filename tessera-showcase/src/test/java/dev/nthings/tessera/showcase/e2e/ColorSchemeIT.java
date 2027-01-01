package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.AriaRole;
import com.microsoft.playwright.options.ColorScheme;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssShadow;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.ImageLayer;
import dev.nthings.tessera.css.Shadow;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.page.PageDocument;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Color scheme")
class ColorSchemeIT {

  private static final Pattern TOGGLE = Pattern.compile("^Color scheme");

  private static final String FIRST_PAINT =
      "performance.getEntriesByName('first-contentful-paint')[0]?.startTime";

  @BrowserTest
  @DisplayName("the toggle cycles system, light and dark, and the choice survives navigation")
  void cyclesAndPersists(Session session) {
    var page = session.page();
    session.colorScheme(ColorScheme.LIGHT).open("/");
    var toggle = toggle(page);
    assertThat(toggle).hasAccessibleName("Color scheme: system");
    assertThat(scheme(page)).isEqualTo("light");

    toggle.click();
    assertThat(toggle).hasAccessibleName("Color scheme: light");
    toggle.click();
    assertThat(toggle).hasAccessibleName("Color scheme: dark");
    assertThat(page.locator("html")).hasAttribute("data-color-scheme", "dark");
    assertThat(scheme(page)).isEqualTo("dark");

    session.open("/forms/");
    assertThat(page.locator("html")).hasAttribute("data-color-scheme", "dark");
    assertThat(scheme(page)).isEqualTo("dark");
    assertThat(toggle(page)).hasAccessibleName("Color scheme: dark");

    toggle(page).click();
    assertThat(toggle(page)).hasAccessibleName("Color scheme: system");
    assertThat(page.locator("html")).not().hasAttribute("data-color-scheme", "dark");
    assertThat(scheme(page)).isEqualTo("light");
  }

  @BrowserTest
  @DisplayName("the change is one view transition of the whole page, and none with reduced motion")
  void changesInAViewTransition(Session session) {
    var page = session.page();
    page.addInitScript(
        """
        globalThis.started = 0;
        globalThis.changes = [];
        const start = document.startViewTransition.bind(document);
        document.startViewTransition = options => {
          started++;
          const transition = start(options);
          transition.ready.then(() => changes.push(
            options.types.join() + " " + document.getAnimations()
              .map(animation => animation.effect.pseudoElement)
              .filter(name => name?.startsWith("::view-transition-group")).join()));
          return transition;
        };
        """);
    session.colorScheme(ColorScheme.LIGHT).open("/");
    toggle(page).click();
    page.waitForFunction("() => changes.length === 1");
    assertThat(page.evaluate("changes[0]")).isEqualTo("color-scheme ::view-transition-group(root)");

    session.reducedMotion();
    toggle(page).click();
    assertThat(toggle(page)).hasAccessibleName("Color scheme: dark");
    assertThat(page.evaluate("started")).isEqualTo(1);
  }

  @BrowserTest
  @DisplayName("native choices and custom button content share one saved scheme")
  void sharedPreference(Session session) {
    var page = session.open("/fixtures/scheme/");
    var picker = page.getByRole(AriaRole.COMBOBOX);
    assertThat(picker).hasAccessibleName("Theme");
    assertThat(picker).hasCSS("font-size", "18px");
    assertThat(picker).hasValue("system");
    assertThat(picker.locator("option:checked")).hasText("Auto");
    picker.selectOption("light");
    assertThat(toggle(page)).hasAccessibleName("Color scheme: light");
    assertThat(toggle(page).locator("span:visible").last()).hasText("LIGHT");
    toggle(page).click();
    assertThat(picker).hasValue("dark");
    session.open("/fixtures/scheme/");
    assertThat(picker).hasValue("dark");
    assertThat(page.locator("html")).hasAttribute("data-color-scheme", "dark");
    picker.selectOption("system");
    assertThat(toggle(page)).hasAccessibleName("Color scheme: system");
    assertThat(page.evaluate("localStorage.getItem('tessera-color-scheme')")).isNull();
  }

  @BrowserTest
  @DisplayName("going back shows the scheme chosen since, not the option left in the select")
  void backShowsTheSavedChoice(Session session) {
    var page = session.open("/fixtures/scheme/");
    var picker = page.getByRole(AriaRole.COMBOBOX);
    picker.selectOption("light");
    session.open("/");
    toggle(page).click();
    assertThat(toggle(page)).hasAccessibleName("Color scheme: dark");

    page.goBack();

    assertThat(page.locator("html")).hasAttribute("data-color-scheme", "dark");
    assertThat(toggle(page)).hasAccessibleName("Color scheme: dark");
    assertThat(picker).hasValue("dark");
  }

  @BrowserTest
  @DisplayName("the page first paints once the saved scheme is restored, however late the script")
  void restoresBeforeFirstPaint(Session session) {
    var page = session.page();
    session.open("/forms/");
    page.evaluate("localStorage.setItem('tessera-color-scheme', 'dark')");
    page.addInitScript(
        """
        new MutationObserver((_, observer) => {
          if (!document.documentElement?.dataset.colorScheme) return;
          globalThis.restoredAt = performance.now();
          observer.disconnect();
        }).observe(document, { attributes: true, childList: true, subtree: true });
        """);
    page.route(
        "**/tessera-color-scheme-*.js",
        route -> {
          page.waitForTimeout(400);
          route.resume();
        });
    session.open("/");
    page.waitForCondition(() -> page.evaluate(FIRST_PAINT) != null);
    var painted = Session.number(page.evaluate(FIRST_PAINT));
    var restored = Session.number(page.evaluate("restoredAt"));
    assertThat(restored).isGreaterThan(400);
    assertThat(painted).isGreaterThanOrEqualTo(restored);
  }

  @BrowserTest
  @DisplayName("the select stays hidden while it would contradict the restored scheme")
  void selectWaitsForItsScript(Session session) {
    var page = session.page();
    // The script restores the scheme before the body is parsed and upgrades the element after it.
    page.addInitScript(
        """
        const define = customElements.define.bind(customElements);
        globalThis.upgrades = [];
        customElements.define = (...element) => upgrades.push(() => define(...element));
        """);
    page.navigate(session.url("/fixtures/scheme/"));
    var picker = page.locator("select");
    assertThat(picker).isVisible();

    page.evaluate("localStorage.setItem('tessera-color-scheme', 'dark')");
    page.reload();
    assertThat(page.locator("html")).hasAttribute("data-color-scheme", "dark");
    assertThat(picker).isHidden();

    page.evaluate("upgrades.forEach(upgrade => upgrade())");
    assertThat(picker).isVisible();
    assertThat(picker).hasValue("dark");
  }

  private static Locator toggle(Page page) {
    return page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName(TOGGLE));
  }

  /// The scheme the root's `color-scheme` resolves `light-dark()` to.
  private static String scheme(Page page) {
    return (String)
        page.evaluate(
            "() => { const probe = document.createElement('i');"
                + " probe.style.color = 'light-dark(rgb(0, 0, 1), rgb(0, 0, 2))';"
                + " document.body.append(probe);"
                + " const color = getComputedStyle(probe).color; probe.remove();"
                + " return color === 'rgb(0, 0, 2)' ? 'dark' : 'light'; }");
  }

  @BrowserTest
  @DisplayName("images and shadows of a nested theme follow the scheme chosen for the page")
  void adaptiveLayersFollowThePageChoiceInsideNestedThemes(Session session) {
    var art = new DesignToken.Image("art", CssImage.none());
    var edge = new DesignToken.Shadow("edge", CssShadow.none());
    var image = CssImage.lightDark(CssImage.none(), CssImage.solid(CssColor.hex("#fff")));
    var theme =
        Theme.defaults()
            .with(art, CssImage.of(CssImage.none(), image))
            .with(
                edge,
                CssShadow.lightDark(
                    CssShadow.none(), Shadow.ring(CssLength.px(1), CssColor.hex("#fff"))));
    var sample = Elements.div("Sample").theme(theme).backgroundImage(art).shadow(edge);
    var output =
        Compiler.forPage()
            .compile(PageDocument.of("Theme", Elements.main(Elements.h1("Theme"), sample)));
    var page = session.colorScheme(ColorScheme.DARK).page();
    page.setContent(output.html());
    var box = page.locator("main > div");
    assertThat(box).hasCSS("background-image", Pattern.compile("none, linear-gradient.*"));
    assertThat(box).hasCSS("box-shadow", Pattern.compile(".*1px.*"));
    page.evaluate("document.documentElement.dataset.colorScheme = 'light'");
    assertThat(box).hasCSS("background-image", "none, none");
    assertThat(box).hasCSS("box-shadow", "none");
    session.colorScheme(ColorScheme.LIGHT);
    page.evaluate("document.documentElement.dataset.colorScheme = 'dark'");
    assertThat(box).hasCSS("background-image", Pattern.compile("none, linear-gradient.*"));
    assertThat(box).hasCSS("color-scheme", "dark");
  }

  @BrowserTest
  @DisplayName("an image pair in a plain style follows the scheme chosen for the page")
  void imagePairsFollowThePageChoice(Session session) {
    var day = CssImage.solid(CssColor.hex("#fff"));
    var night = CssImage.solid(CssColor.hex("#000"));
    var layer = ImageLayer.of(CssImage.lightDark(day, night)).cover();
    var content =
        Elements.main(
            Elements.h1("Pairs"),
            Elements.div().backgroundImage(CssImage.lightDark(CssImage.of(day, day), night)),
            Elements.div().background(Background.over(CssColor.transparent(), layer)));
    var output = Compiler.forPage().compile(PageDocument.of("Pairs", content));
    var page = session.colorScheme(ColorScheme.DARK).page();
    page.setContent(output.html());
    var stack = page.locator("main > div").first();
    var shorthand = page.locator("main > div").last();
    var black = Pattern.compile("^linear-gradient\\(rgb\\(0, 0, 0\\).*\\)(, none)?$");
    assertThat(stack).hasCSS("background-image", black);
    assertThat(shorthand).hasCSS("background-image", black);

    page.evaluate("document.documentElement.dataset.colorScheme = 'light'");
    var white = Pattern.compile("^linear-gradient\\(rgb\\(255, 255, 255\\).*\\)$");
    assertThat(stack).hasCSS("background-image", white);
    assertThat(shorthand).hasCSS("background-image", white);
    assertThat(shorthand).hasCSS("background-size", "cover");
  }

  @BrowserTest
  @DisplayName("two choices share their default and action label across tabs, clearing and history")
  void night(Session session) {
    var page = session.colorScheme(ColorScheme.LIGHT).open("/fixtures/night/");
    var select = page.getByRole(AriaRole.COMBOBOX);
    var button = page.getByRole(AriaRole.BUTTON);
    assertThat(select.locator("option")).hasCount(2);
    assertThat(select).hasValue("dark");
    assertThat(scheme(page)).isEqualTo("dark");
    assertThat(button).hasAccessibleName("Switch to light");
    try (var tab = page.context().newPage()) {
      tab.navigate(page.url());
      button.click();
      assertThat(tab.getByRole(AriaRole.COMBOBOX)).hasValue("light");
      assertThat(button).hasAccessibleName("Switch to dark");
      session.open("/");
      tab.evaluate("localStorage.clear()");
      page.goBack();
      assertThat(select).hasValue("dark");
      assertThat(button).hasAccessibleName("Switch to light");
    }
  }

  @BrowserTest
  @DisplayName("a saved scheme the page does not offer falls back to its default")
  void unknownSavedScheme(Session session) {
    var page = session.colorScheme(ColorScheme.LIGHT).open("/fixtures/night/");
    for (var saved : List.of("sepia", "system", "")) {
      page.evaluate("saved => localStorage.setItem('tessera-color-scheme', saved)", saved);
      page.reload();
      assertThat(page.getByRole(AriaRole.COMBOBOX)).hasValue("dark");
      assertThat(page.getByRole(AriaRole.BUTTON)).hasAccessibleName("Switch to light");
      assertThat(scheme(page)).as("scheme for saved '%s'", saved).isEqualTo("dark");
    }
  }

  @BrowserTest
  @DisplayName("a dark default and both controls work when preference storage is denied")
  void deniedStorage(Session session) {
    session
        .page()
        .addInitScript(
            "Object.defineProperty(window, 'localStorage', { get() { throw new Error('denied'); } });");
    var page = session.colorScheme(ColorScheme.LIGHT).open("/fixtures/night/");
    assertThat(scheme(page)).isEqualTo("dark");
    page.getByRole(AriaRole.COMBOBOX).selectOption("light");
    assertThat(page.getByRole(AriaRole.BUTTON)).hasAccessibleName("Switch to dark");
    page.reload();
    assertThat(page.getByRole(AriaRole.COMBOBOX)).hasValue("dark");
  }
}
