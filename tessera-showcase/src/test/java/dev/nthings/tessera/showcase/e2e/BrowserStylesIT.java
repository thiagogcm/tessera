package dev.nthings.tessera.showcase.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.microsoft.playwright.Page;
import dev.nthings.tessera.inspect.BrowserStyles;
import dev.nthings.tessera.showcase.ShowcaseSite;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Browser cascade diagnostics")
class BrowserStylesIT {
  private static Object inspect(Page page, String property, String expression) {
    return page.locator("#probe")
        .evaluate(
            "(el, p) => {const result = ("
                + BrowserStyles.script()
                + ")(el, p); return "
                + expression
                + ";}",
            property);
  }

  private static final String VALUES = "result.nodes[0].matches.map(m => m.value)";

  @BrowserTest
  @DisplayName(
      "orders matching rules by layer, specificity and inline priority even for equal values")
  void priority(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>
          @layer first, last;
          @layer first {
            #probe { color: red !important }
            span { color: purple !important }
          }
          @layer last { #probe { color: red !important } }
          span { color: blue }
        </style>
        <span id="probe" style="color: teal">text</span>
        """);
    assertThat(inspect(page, "color", "result.nodes[0].matches.map(m => m.path.join(' / '))"))
        .isEqualTo(
            List.of(
                "@layer first / #probe",
                "@layer first / span",
                "@layer last / #probe",
                "style attribute",
                "span"));
    page.locator("#probe").evaluate("el => el.style.setProperty('color','green','important')");
    assertThat(inspect(page, "color", VALUES))
        .isEqualTo(List.of("green", "red", "purple", "red", "blue"));
    assertThat(inspect(page, "color", "result.computed")).isEqualTo("rgb(0, 128, 0)");
  }

  @BrowserTest
  @DisplayName("checks native scopes, container queries, media queries and interactive states")
  void conditions(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>
          section {container-type: inline-size}
          @scope ([data-scope="card-1"]) to (.stop) {
            button {font-weight: 400;
              @media (width > 800px) { font-weight: 500 }
              @container (width > 600px) { &:focus { font-weight: 600 } }
            }
          }
          @scope (body) to (.stop) { button {font-weight: 300} }
        </style>
        <section data-scope="card-1"><div><button id="probe">focus</button></div></section>
        """);
    assertThat(inspect(page, "font-weight", VALUES)).isEqualTo(List.of("500", "400", "300"));
    page.locator("#probe").focus();
    assertThat(inspect(page, "font-weight", VALUES)).isEqualTo(List.of("600", "500", "400", "300"));
    assertThat(inspect(page, "font-weight", "result.nodes[0].matches[0].key")).isEqualTo("card-1");
    page.locator("section").evaluate("el => el.style.width = '400px'");
    assertThat(inspect(page, "font-weight", VALUES)).isEqualTo(List.of("500", "400", "300"));
    session.width(390);
    assertThat(inspect(page, "font-weight", VALUES)).isEqualTo(List.of("400", "300"));
    page.locator("div").evaluate("el => el.className = 'stop'");
    assertThat(inspect(page, "font-weight", VALUES)).isEqualTo(List.of());
  }

  @BrowserTest
  @DisplayName("separates inherited markers and restores adopted sheets and the DOM")
  void ancestors(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>div {color: blue} #outer {color: green}</style>
        <div id="outer"><div><span id="probe">text</span></div></div>
        """);
    page.evaluate(
        """
        () => {
          const sheet = new CSSStyleSheet();
          sheet.replaceSync("div {color: teal}");
          document.adoptedStyleSheets = [sheet];
        }
        """);
    var snapshot =
        """
        () => [document.documentElement.outerHTML, ...[...document.styleSheets, ...document.adoptedStyleSheets]
          .map(s => Array.from(s.cssRules, r => r.cssText))]
        """;
    var before = page.evaluate(snapshot);
    assertThat(
            inspect(page, "color", "result.nodes.slice(0,3).map(n => n.matches.map(m => m.value))"))
        .isEqualTo(List.of(List.of(), List.of("teal", "blue"), List.of("green", "teal", "blue")));
    assertThat(inspect(page, "color", "result.computed")).isEqualTo("rgb(0, 128, 128)");
    assertThat(page.evaluate(snapshot)).isEqualTo(before);
  }

  @BrowserTest
  @DisplayName("recognizes the selected tab recipe in the published stylesheet")
  void selectedTab(Session session) {
    var page = session.open("/navigation/");
    var report =
        InspectStyles.inspect(page, "[role=tab][aria-selected=true]", "font-weight", "rest");
    var project = new ShowcaseSite();
    var authored =
        project
            .compiler()
            .explainStyles(
                () -> project.definition().route("/navigation/").orElseThrow().document());
    assertThat(report.computed()).isEqualTo("700");
    var selected = report.nodes().getFirst().matches().getFirst();
    assertThat(selected.key()).startsWith("content-tabs-");
    assertThat(selected.value()).isEqualTo("700");
    assertThat(report.toText(authored))
        .containsSubsequence(
            "Strongest  700",
            "aria-selected",
            "Related Java declarations",
            "ShowcaseTabs.java:",
            "replaced font-weight: 600");
  }

  @BrowserTest
  @DisplayName("inspects a single target in the requested state")
  void interactive(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>
          .u-abc { opacity: 0.3 }
          .u-abc:hover { opacity: 0.5 }
          .u-abc:focus { opacity: 1 !important }
        </style>
        <button class="u-abc">Button</button><button>Other</button>
        """);
    var hover = InspectStyles.inspect(page, ".u-abc", "opacity", "hover");
    assertThat(hover.computed()).isEqualTo("0.5");
    assertThat(hover.nodes().getFirst().matches().getFirst().key()).isEqualTo("u-abc");
    var focus = InspectStyles.inspect(page, ".u-abc", "opacity", "focus");
    assertThat(focus.computed()).isEqualTo("1");
    assertThat(focus.nodes().getFirst().matches().getFirst().priority()).isEqualTo("important");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> InspectStyles.inspect(page, "button", "opacity", "rest"))
        .withMessageContaining("found 2");
  }

  @BrowserTest
  @DisplayName("resolves an inherited alias where it was defined, including responsive overrides")
  void aliases(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>
          :root {--base: red}
          main {--link: var(--base)}
          #probe {--base: blue; color: var(--link)}
          @media (width < 800px) { #probe {--link: var(--base)} }
        </style>
        <main><span id="probe">text</span></main>
        """);
    var desktop = InspectStyles.inspect(page, "#probe", "color", "rest");
    assertThat(desktop.computed()).isEqualTo("rgb(255, 0, 0)");
    assertThat(desktop.tokens()).hasSize(2);
    var link = desktop.tokens().getFirst();
    assertThat(link.name()).isEqualTo("--link");
    assertThat(link.depth()).isOne();
    assertThat(desktop.tokens().getLast().depth()).isEqualTo(3);
    assertThat(desktop.tokens().getLast().computed()).isEqualTo("red");
    var inherited = InspectStyles.inspect(page, "#probe", "--link", "rest");
    assertThat(inherited.tokens()).containsExactly(desktop.tokens().getLast());
    session.width(390);
    var mobile = InspectStyles.inspect(page, "#probe", "color", "rest");
    assertThat(mobile.computed()).isEqualTo("rgb(0, 0, 255)");
    assertThat(mobile.tokens())
        .allSatisfy(token -> {
          assertThat(token.depth()).isZero();
          assertThat(token.computed()).isEqualTo("blue");
        })
        .hasSize(2);
  }

  @BrowserTest
  @DisplayName("stops at missing, registered non-inheriting and cyclic token definitions")
  void tokenBoundaries(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>
          @property --local { syntax: "<color>"; inherits: false; initial-value: teal; }
          :root {--local: red; --a: var(--b); --b: var(--a)}
          #probe {color: var(--local); margin-top: var(--missing); padding-top: var(--a)}
        </style>
        <div id="probe"></div>
        """);
    var local = InspectStyles.inspect(page, "#probe", "color", "rest");
    assertThat(local.computed()).isEqualTo("rgb(0, 128, 128)");
    assertThat(local.tokens().getFirst().declaration()).isNull();
    var missing = InspectStyles.inspect(page, "#probe", "margin-top", "rest");
    assertThat(missing.tokens().getFirst().depth()).isEqualTo(-1);
    var cycle = InspectStyles.inspect(page, "#probe", "padding-top", "rest");
    assertThat(cycle.tokens()).hasSize(2);
    assertThat(cycle.warnings()).contains("Cyclic token reference: --a");
  }
}
