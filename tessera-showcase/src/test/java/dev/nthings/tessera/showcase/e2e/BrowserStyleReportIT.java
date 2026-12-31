package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ColorScheme;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.Inspector;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Typography;
import dev.nthings.tessera.css.UnderlineStyle;
import dev.nthings.tessera.css.WritingMode;
import dev.nthings.tessera.inspect.BrowserStyleReport;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.showcase.ShowcaseSite;
import java.util.List;
import org.junit.jupiter.api.DisplayName;

@DisplayName("Browser cascade diagnostics")
class BrowserStyleReportIT {
  private static BrowserStyleReport report(Page page, String selector, String property) {
    return BrowserStyleReport.from(
        page.locator(selector).evaluate(BrowserStyleReport.script(), property));
  }

  private static BrowserStyleReport probe(Page page, String property) {
    return report(page, "#probe", property);
  }

  private static List<String> values(BrowserStyleReport.Node node) {
    return node.matches().stream().map(BrowserStyleReport.Match::value).toList();
  }

  private static List<String> values(Page page, String property) {
    return values(probe(page, property).nodes().getFirst());
  }

  @BrowserTest
  @DisplayName(
      "a child inherits a fixed line box but scales a unitless line height with its own font")
  void verticalText(Session session) {
    var page = session.page();
    var label =
        Typography.empty()
            .writingMode(WritingMode.VERTICAL_RL)
            .textIndent(CssLength.px(6))
            .wordSpacing(CssLength.px(-1))
            .lineHeight(CssLength.px(24));
    var body =
        Elements.main(
            Elements.p(Elements.span("Account name").fontSize(CssLength.px(12)))
                .inlineSize(CssLength.px(160))
                .typography(label),
            Elements.p(Elements.span("Account ID").fontSize(CssLength.px(12)))
                .typography(label.lineHeight(1.5)));
    page.setContent(Compiler.forPage().compile(PageDocument.of("Labels", body)).html());
    assertThat(report(page, "p:first-child", "height").computed()).isEqualTo("160px");
    assertThat(report(page, "p:first-child span", "text-indent").computed()).isEqualTo("6px");
    assertThat(report(page, "p:first-child span", "word-spacing").computed()).isEqualTo("-1px");
    assertThat(report(page, "p:first-child span", "line-height").computed()).isEqualTo("24px");
    var height = report(page, "p:last-child", "line-height");
    assertThat(height.nodes().getFirst().matches().getFirst().value()).isEqualTo("1.5");
    assertThat(report(page, "p:last-child span", "line-height").computed()).isEqualTo("18px");
  }

  @BrowserTest
  @DisplayName("a link underline tracks text color on theme and keyboard focus changes")
  void linkUnderline(Session session) {
    var page = session.colorScheme(ColorScheme.LIGHT).page();
    var ink = CssColor.lightDark(CssColor.srgb(0x942440), CssColor.srgb(0xffcbda));
    var body =
        Elements.main(
            Elements.a("/guide/", "Read the guide")
                .textColor(ink)
                .underline()
                .on(State.FOCUS_VISIBLE, s -> s.textColor(CssColor.srgb(0x80e0e0))),
            Elements.a("/news/", "News")
                .textColor(ink)
                .underline(UnderlineStyle.SOLID, CssColor.srgb(0x4499cc)));
    page.setContent(Compiler.forPage().compile(PageDocument.of("Links", body)).html());
    var links = page.locator("a");
    assertThat(links.first()).hasCSS("text-decoration-color", "rgb(148, 36, 64)");
    session.colorScheme(ColorScheme.DARK);
    assertThat(links.first()).hasCSS("text-decoration-color", "rgb(255, 203, 218)");
    page.keyboard().press("Tab");
    assertThat(links.first()).hasCSS("text-decoration-color", "rgb(128, 224, 224)");
    assertThat(links.last()).hasCSS("text-decoration-color", "rgb(68, 153, 204)");
  }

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
    assertThat(probe(page, "color").nodes().getFirst().matches())
        .extracting(match -> String.join(" / ", match.path()))
        .containsExactly(
            "@layer first / #probe",
            "@layer first / span",
            "@layer last / #probe",
            "style attribute",
            "span");
    page.locator("#probe").evaluate("el => el.style.setProperty('color','green','important')");
    assertThat(values(page, "color")).containsExactly("green", "red", "purple", "red", "blue");
    assertThat(probe(page, "color").computed()).isEqualTo("rgb(0, 128, 0)");
  }

  @BrowserTest
  @DisplayName("ranks a longhand set through a shorthand with a variable by that shorthand")
  void shorthandVariables(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>
          :root { --space: 12px; --line: 3px solid; --round: 5px }
          span { padding-block: 4px; padding-block: 8px 1px }
          #probe { padding-block: var(--space); border: var(--line); border-radius: var(--round) }
        </style>
        <span id="probe">text</span>
        """);
    var report = probe(page, "padding-block-start");
    assertThat(report.computed()).isEqualTo("12px");
    assertThat(report.nodes().getFirst().matches())
        .extracting(BrowserStyleReport.Match::property, BrowserStyleReport.Match::value)
        .containsExactly(
            tuple("padding-block", "var(--space)"), tuple("padding-block-start", "8px"));
    assertThat(report.tokens())
        .singleElement()
        .satisfies(token -> assertThat(token.name()).isEqualTo("--space"));
    assertThat(values(page, "border-top-left-radius")).containsExactly("var(--round)");
    assertThat(values(page, "border-top-width")).containsExactly("var(--line)");
  }

  @BrowserTest
  @DisplayName("says that a shorthand leaves out rules for one of its parts")
  void shorthandProperty(Session session) {
    var page = session.page();
    page.setContent(
        """
        <style>#probe { margin: 4px } #probe { margin-top: 9px }</style>
        <div id="probe">text</div>
        """);
    var report = probe(page, "margin");
    assertThat(report.nodes().getFirst().matches()).hasSize(1);
    assertThat(report.warnings())
        .singleElement()
        .satisfies(warning -> assertThat(warning).contains("margin is a shorthand", "margin-top"));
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
    assertThat(values(page, "font-weight")).containsExactly("500", "400", "300");
    page.locator("#probe").focus();
    assertThat(values(page, "font-weight")).containsExactly("600", "500", "400", "300");
    assertThat(probe(page, "font-weight").nodes().getFirst().matches().getFirst().key())
        .isEqualTo("card-1");
    page.locator("section").evaluate("el => el.style.width = '400px'");
    assertThat(values(page, "font-weight")).containsExactly("500", "400", "300");
    session.width(390);
    assertThat(values(page, "font-weight")).containsExactly("400", "300");
    page.locator("div").evaluate("el => el.className = 'stop'");
    assertThat(values(page, "font-weight")).isEmpty();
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
    var report = probe(page, "color");
    assertThat(report.nodes().stream().limit(3).map(BrowserStyleReportIT::values))
        .containsExactly(List.of(), List.of("teal", "blue"), List.of("green", "teal", "blue"));
    assertThat(report.computed()).isEqualTo("rgb(0, 128, 128)");
    assertThat(page.evaluate(snapshot)).isEqualTo(before);
  }

  @BrowserTest
  @DisplayName("recognizes the selected tab recipe in the published stylesheet")
  void selectedTab(Session session) {
    var page = session.open("/navigation/");
    var report = report(page, "[role=tab][aria-selected=true]", "font-weight");
    var project = new ShowcaseSite();
    var authored =
        Inspector.of(project.compiler())
            .styles(() -> project.definition().route("/navigation/").orElseThrow().document());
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
    var desktop = report(page, "#probe", "color");
    assertThat(desktop.computed()).isEqualTo("rgb(255, 0, 0)");
    assertThat(desktop.tokens()).hasSize(2);
    var link = desktop.tokens().getFirst();
    assertThat(link.name()).isEqualTo("--link");
    assertThat(link.depth()).isOne();
    assertThat(desktop.tokens().getLast().depth()).isEqualTo(3);
    assertThat(desktop.tokens().getLast().computed()).isEqualTo("red");
    var inherited = report(page, "#probe", "--link");
    assertThat(inherited.tokens()).containsExactly(desktop.tokens().getLast());
    session.width(390);
    var mobile = report(page, "#probe", "color");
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
    var local = report(page, "#probe", "color");
    assertThat(local.computed()).isEqualTo("rgb(0, 128, 128)");
    assertThat(local.tokens().getFirst().declaration()).isNull();
    var missing = report(page, "#probe", "margin-top");
    assertThat(missing.tokens().getFirst().depth()).isEqualTo(-1);
    var cycle = report(page, "#probe", "padding-top");
    assertThat(cycle.tokens()).hasSize(2);
    assertThat(cycle.warnings()).contains("Cyclic token reference: --a");
  }
}
