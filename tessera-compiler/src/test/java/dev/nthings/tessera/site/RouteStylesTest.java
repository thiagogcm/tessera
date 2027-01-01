package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.px;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.ContentTabs;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.RenderedPage;
import org.junit.jupiter.api.Test;

class RouteStylesTest {
  private static final Compiler COMPILER =
      Compiler.forSite()
          .withDocumentStyles(s -> s.select("body", body -> body.maxInlineSize(px(1072))))
          .withOutputMode(OutputMode.external("/dist", OutputMode.Stylesheets.ROUTE));

  private static SiteRoute article(String path, int size) {
    return SiteRoute.of(
        path,
        PageDocument.of(
            "Guide",
            main(
                h1("Guide").fontSize(px(37)),
                p("Read the guide").fontSize(px(size)),
                a("/").text("Home").on(State.FOCUS_VISIBLE, link -> link.fontSize(px(17))))));
  }

  @Test
  void sharesThePrefixAndKeepsLaterRepeatedRulesInOrder() {
    var site = COMPILER.compile(SiteDefinition.of(article("/", 19), article("/guide", 21)));
    var home = site.page("/").stylesheets();
    var guide = site.page("/guide/").stylesheets();
    assertThat(guide).hasSize(2).startsWith(home.getFirst()).doesNotContain(home.getLast());
    assertThat(site.assets().get(home.getFirst()).textContent())
        .contains("max-inline-size:1072px", "font-size:37px")
        .doesNotContain("font-size:17px", "font-size:19px", "font-size:21px");
    assertThat(site.css("/"))
        .containsSubsequence("font-size:19px", "font-size:17px")
        .doesNotContain("font-size:21px");
    assertThat(site.css("/guide/"))
        .containsSubsequence("font-size:17px", "font-size:21px")
        .doesNotContain("font-size:19px");
    var rendered = RenderedPage.of(site, "/guide/");
    assertThat(rendered.elements("link[rel=stylesheet]").eachAttr("href")).isEqualTo(guide);
    assertThat(site.headersFile()).contains("/dist/*", "immutable");
  }

  @Test
  void reusesIdenticalRouteFilesAndInvalidatesOnlyChangedContent() {
    var before =
        COMPILER.compile(
            SiteDefinition.of(article("/", 19), article("/first", 21), article("/second", 21)));
    var after =
        COMPILER.compile(
            SiteDefinition.of(article("/", 18), article("/first", 21), article("/second", 21)));
    assertThat(before.page("/first").stylesheets()).isEqualTo(before.page("/second").stylesheets());
    assertThat(after.page("/").stylesheets()).isNotEqualTo(before.page("/").stylesheets());
    assertThat(after.page("/second").stylesheets()).isEqualTo(before.page("/second").stylesheets());
    assertThat(after.page("/first").html()).isEqualTo(before.page("/first").html());
  }

  @Test
  void skipsEmptyFilesAndKeepsVerbatimNamesAvailableAcrossRoutes() {
    var tabs =
        ContentTabs.of("Languages")
            .scopeStyles(s -> s.stylesheet("@keyframes attention{from{opacity:0.25}}"))
            .tab("java", "Java", p("JVM"))
            .tab("js", "JavaScript", p("JS"));
    var site =
        COMPILER.compile(
            SiteDefinition.of(
                SiteRoute.of("/", PageDocument.of("Overview", main(h1("Home")))),
                SiteRoute.of(
                    "/languages",
                    PageDocument.of("Languages", main(tabs, p("Compare").fontSize(px(33)))))));
    assertThat(site.page("/").stylesheets()).hasSize(1);
    assertThat(site.css("/")).contains("@keyframes attention").doesNotContain("font-size:33px");
    var shared = site.page("/").stylesheets().getFirst();
    assertThat(site.page("/languages").stylesheets()).startsWith(shared).hasSize(2);
    var single = COMPILER.compile(SiteDefinition.of(article("/", 19)));
    assertThat(single.page("/").stylesheets()).hasSize(1);
  }
}
