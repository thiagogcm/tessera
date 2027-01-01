package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.custom;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.tuple;
import static dev.nthings.tessera.support.SiteFixtures.docsSite;
import static dev.nthings.tessera.support.SiteFixtures.logo;
import static dev.nthings.tessera.support.SiteFixtures.stylesheetPath;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.TransitionKey;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.CssBlocks;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Diagnostics.Found;
import dev.nthings.tessera.support.Json;
import dev.nthings.tessera.support.RenderedPage;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Site compilation")
class SiteCompilationTest {

  @Test
  @DisplayName("every page links one shared stylesheet holding every route's rules")
  void sharesOneStylesheetAcrossRoutes() {
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", main().p(CssLength.rem(2)))),
                    SiteRoute.of("/about", PageDocument.of("About", main().m(CssLength.rem(3))))));
    var stylesheet = site.assets().get(stylesheetPath(site)).textContent();

    for (var route : site.pages().keySet()) {
      var page = RenderedPage.of(site, route);
      assertThat(site.stylesheets().get(route)).containsExactly(stylesheetPath(site));
      assertThat(page.elements("link[rel=stylesheet]"))
          .singleElement()
          .satisfies(link -> assertThat(link).hasAttribute("href", stylesheetPath(site)));
      var generated = CssBlocks.generatedClass(page.element("main").className());
      assertThat(page.element("style").data()).doesNotContain(generated);
      assertThat(CssBlocks.classRule(stylesheet, generated)).isNotBlank();
    }
  }

  @Test
  @DisplayName("site theme tokens are declared in the shared stylesheet")
  void declaresThemeTokens() {
    var brand = new DesignToken.Color("brand-hue", CssColor.oklch(60, 0.2, 300));
    var site =
        Compiler.forSite()
            .withTheme(Theme.defaults().with(brand, brand.defaultValue()))
            .compile(SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main(p("x"))))));

    assertThat(site.assets().get(stylesheetPath(site)).textContent()).contains("--brand-hue:");
  }

  private static DocumentComponent widget(PageScript script) {
    return context -> {
      context.contributeScript(script);
      return main().child(custom("test-widget"));
    };
  }

  @Test
  @DisplayName("a route's page script is published once and loaded only by that route")
  void linksPageScriptsOnlyWhereUsed() {
    var script = PageScript.of("test-widget", "customElements.define('test-widget', class {});");
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", widget(script))),
                    SiteRoute.of("/plain", PageDocument.of("Plain", main().text("Plain")))));

    var loaded = RenderedPage.of(site, "/").element("script[type=module]");
    assertThat(site.assets().get(loaded.attr("src")).textContent()).isEqualTo(script.module());
    assertThat(RenderedPage.of(site, "/plain").elements("script[type=module]")).isEmpty();
  }

  @Test
  @DisplayName("a style change refreshes the stylesheet URL without invalidating unrelated scripts")
  void styleEditsOnlyInvalidateTheStylesheet() {
    var script = PageScript.of("test-widget", "customElements.define('test-widget', class {});");
    var first =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", widget(script))),
                    SiteRoute.of("/about", PageDocument.of("About", main().p(CssLength.rem(1))))));
    var restyled =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", widget(script))),
                    SiteRoute.of("/about", PageDocument.of("About", main().p(CssLength.rem(2))))));

    var home = RenderedPage.of(first, "/");
    var restyledHome = RenderedPage.of(restyled, "/");
    assertThat(restyledHome.element("link[rel=stylesheet]").attr("href"))
        .isNotEqualTo(home.element("link[rel=stylesheet]").attr("href"));
    assertThat(restyledHome.element("script[type=module]").attr("src"))
        .isEqualTo(home.element("script[type=module]").attr("src"));
  }

  private static SiteRoute pageAt(String path) {
    return SiteRoute.of(path, PageDocument.of(path, main(p("Welcome"))));
  }

  static Stream<Arguments> pathConflicts() {
    return Stream.of(
        argumentSet(
            "two routes at one normalized path",
            List.of(pageAt("/a"), pageAt("a/")),
            List.of(),
            tuple("duplicate-route", "/a")),
        argumentSet(
            "an asset at a route path",
            List.of(pageAt("/"), pageAt("/guide")),
            List.of(Asset.text("/guide", "x")),
            tuple("file-path-collision", "/guide")),
        argumentSet(
            "two assets at one path",
            List.of(pageAt("/")),
            List.of(logo(), Asset.text(logo().path().value(), "different content")),
            tuple("file-path-collision", null)),
        argumentSet(
            "identical bytes registered as two different media types",
            List.of(pageAt("/")),
            List.of(logo(), new Asset(logo().path(), "text/plain", logo().content())),
            tuple("file-path-collision", null)),
        argumentSet(
            "an asset at a generated file path",
            List.of(pageAt("/")),
            List.of(Asset.text("/search-index.json", "[]")),
            tuple("file-path-collision", null)),
        argumentSet(
            "an asset written over the home page",
            List.of(pageAt("/")),
            List.of(Asset.text("/index.html", "<p>static</p>")),
            tuple("file-path-collision", "/")),
        argumentSet(
            "an asset written over a directory route",
            List.of(pageAt("/"), pageAt("/guide")),
            List.of(Asset.text("/guide/index.html", "<p>static</p>")),
            tuple("file-path-collision", "/guide")),
        argumentSet(
            "an .html route written over a directory route",
            List.of(pageAt("/guide"), pageAt("/guide/index.html")),
            List.of(),
            tuple("file-path-collision", "/guide/index.html")),
        argumentSet(
            "a route below an .html route",
            List.of(pageAt("/notes.html"), pageAt("/notes.html/child")),
            List.of(),
            tuple("file-path-collision", "/notes.html/child")),
        argumentSet(
            "an .html route above a route placed first",
            List.of(pageAt("/notes.html/child"), pageAt("/notes.html")),
            List.of(),
            tuple("file-path-collision", "/notes.html")),
        argumentSet(
            "an asset below an .html route",
            List.of(pageAt("/notes.html")),
            List.of(Asset.text("/notes.html/icon.svg", "svg")),
            tuple("file-path-collision", null)),
        argumentSet(
            "an asset below another asset",
            List.of(pageAt("/")),
            List.of(Asset.text("/icons", "a"), Asset.text("/icons/b.svg", "b")),
            tuple("file-path-collision", null)),
        argumentSet(
            "an asset below a generated file",
            List.of(pageAt("/")),
            List.of(Asset.text("/_headers/sub", "a")),
            tuple("file-path-collision", null)),
        argumentSet(
            "an asset at the directory of generated files",
            List.of(pageAt("/")),
            List.of(Asset.text("/assets", "a")),
            tuple("file-path-collision", null)),
        argumentSet(
            "an asset at the marker of a published directory",
            List.of(pageAt("/")),
            List.of(Asset.text("/.tessera-site", "a")),
            tuple("file-path-collision", null)),
        argumentSet(
            "an asset below the marker of a published directory",
            List.of(pageAt("/")),
            List.of(Asset.text("/.tessera-site/sub", "a")),
            tuple("file-path-collision", null)),
        argumentSet(
            "two routes that differ only in letter case",
            List.of(pageAt("/about"), pageAt("/About")),
            List.of(),
            tuple("file-path-collision", "/About")),
        argumentSet(
            "two assets that differ only in letter case",
            List.of(pageAt("/")),
            List.of(Asset.text("/Logo.svg", "a"), Asset.text("/logo.svg", "b")),
            tuple("file-path-collision", null)));
  }

  @ParameterizedTest
  @MethodSource("pathConflicts")
  @DisplayName("conflicting routes and files identify the affected path")
  void reportsConflictingOutputPaths(List<SiteRoute> routes, List<Asset> assets, Tuple expected) {
    var site = SiteDefinition.of(routes).withAssets(assets);

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route)
        .containsExactly(expected);
  }

  @Test
  @DisplayName("generated files cannot go below an .html route")
  void rejectsOutputBelowAPage() {
    var compiler = Compiler.forSite().withOutputMode(OutputMode.external("/notes.html"));

    assertThat(Diagnostics.of(() -> compiler.compile(SiteDefinition.of(pageAt("/notes.html")))))
        .extracting(Found::rule, Found::route)
        .containsExactly(tuple("file-path-collision", null));
  }

  @Test
  @DisplayName("diagnostics identify the faulty elements on each affected page")
  void reportsErrorsAcrossPages() {
    var site =
        SiteDefinition.of(
            SiteRoute.of(
                "/profile", PageDocument.of("Profile", main(img("/avatar.png", "Avatar")))),
            SiteRoute.of("/settings", PageDocument.of("Settings", main(button()))));

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route, Found::tag)
        .containsExactlyInAnyOrder(
            tuple("image-dimensions", "/profile", "img"),
            tuple("role-name-required", "/settings", "button"));
  }

  private final TransitionKey key = TransitionKey.of("page-title", "morph");

  @Test
  @DisplayName("a transition key on a single route is reported at that route")
  void rejectsUnsharedTransitionKey() {
    var site =
        SiteDefinition.of(
            SiteRoute.of("/", PageDocument.of("Home", h1("Home").transitionKey(key))),
            SiteRoute.of("/about", PageDocument.of("About", h1("About"))));

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route)
        .containsExactly(tuple("unshared-transition-key", "/"));
  }

  @Test
  @DisplayName("a transition name shared with different classes does not pair the elements")
  void rejectsTransitionKeysWithDifferentClasses() {
    var site =
        SiteDefinition.of(
            SiteRoute.of("/", PageDocument.of("Home", h1("Home").transitionKey(key))),
            SiteRoute.of(
                "/about",
                PageDocument.of(
                    "About", h1("About").transitionKey(TransitionKey.of("page-title")))));

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route)
        .containsExactlyInAnyOrder(
            tuple("unshared-transition-key", "/"), tuple("unshared-transition-key", "/about"));
  }

  @Test
  @DisplayName("a shared transition key gives both pages' elements the same transition name")
  void pairsSharedTransitionKeys() {
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", h1("Home").transitionKey(key))),
                    SiteRoute.of(
                        "/about", PageDocument.of("About", h1("About").transitionKey(key)))));

    for (var route : List.of("/", "/about")) {
      var page = RenderedPage.of(site, route);
      assertThat(page.ruleOf(page.element("h1")))
          .contains("view-transition-name:page-title")
          .contains("view-transition-class:morph");
    }
  }

  @ParameterizedTest
  @EnumSource(LinkSpeculation.class)
  @DisplayName("pages declare same-site speculation rules for the chosen action")
  void declaresSpeculationRules(LinkSpeculation speculation) {
    var site = Compiler.forSite().compile(docsSite().withLinkSpeculation(speculation));
    var rules = RenderedPage.of(site, "/").elements("script[type=speculationrules]");

    if (speculation == LinkSpeculation.NONE) {
      assertThat(rules).isEmpty();
      return;
    }
    var declared = Json.parse(rules.getFirst().data());
    assertThat(rules).hasSize(1);
    assertThat(declared.keys()).containsExactly(speculation.name().toLowerCase(Locale.ROOT));
    var rule = declared.get(declared.keys().getFirst()).list().getFirst();
    assertThat(rule.get("where").get("href_matches").string()).isEqualTo("/*");
    assertThat(rule.get("eagerness").string()).isEqualTo("moderate");
  }

  @Test
  @DisplayName("speculation rules leave out dynamic routes and the redirects that lead to them")
  void neverSpeculatesOnDynamicRoutes() {
    var site =
        Compiler.forSite()
            .compile(
                docsSite()
                    .withDynamicRoutes("/logout", "/api/activity.json")
                    .withRedirect("/sign-out", "/logout")
                    .withRedirect("/old-guide", "/guide/"));
    var rules = RenderedPage.of(site, "/").element("script[type=speculationrules]");

    var where =
        Json.parse(rules.data()).get("prerender").list().getFirst().get("where").get("and").list();
    assertThat(where).hasSize(2);
    assertThat(where.getFirst().get("href_matches").string()).isEqualTo("/*");
    assertThat(where.getLast().get("not").get("href_matches").list())
        .extracting(Json.Node::string)
        .containsExactly("/logout", "/api/activity.json", "/sign-out");
  }

  @Test
  @DisplayName("a registered asset is published with its bytes and inferred content type")
  void publishesRegisteredAsset() {
    var file = Compiler.forSite().compile(docsSite()).assets().get(logo().path().value());

    assertThat(file.contentType()).isEqualTo("image/png");
    assertThat(file.content()).isEqualTo(logo().content());
  }

  @Test
  @DisplayName("the icon is published once and linked from every page")
  void linksTheIcon() {
    var icon = Asset.text("/favicon.svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"/>");
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                        SiteRoute.of("/", PageDocument.of("Home", main().text("Home"))),
                        SiteRoute.of("/about", PageDocument.of("About", main().text("About"))))
                    .withIcon(icon));

    assertThat(site.assets()).containsKey("/favicon.svg");
    for (var route : site.pages().keySet()) {
      assertThat(RenderedPage.of(site, route).element("head > link[rel=icon]"))
          .hasAttribute("href", "/favicon.svg")
          .hasAttribute("type", "image/svg+xml");
    }
  }

  @Test
  @DisplayName("document styles reach the html element and unowned elements in the base layer")
  void addsDocumentStyles() {
    var compiler =
        Compiler.forSite()
            .withDocumentStyles(document ->
                document
                    .root(s -> s.scrollPaddingBlockStart(CssLength.rem(5)))
                    .select("::selection", s -> s.bg(CssColor.srgb(0xc6e96b))));
    var css =
        compiler
            .compile(SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", main(p("Home"))))))
            .page("/")
            .css();

    assertThat(css)
        .contains(
            ":scope{scroll-padding-block-start:5rem}", "::selection{background-color:#c6e96b}");
    assertThat(
            Compiler.forPage()
                .withDocumentStyles(document -> document.select("body", s -> s.m(CssLength.zero())))
                .compile(PageDocument.of("Home", main(p("Home"))))
                .css())
        .contains("body{margin-inline:0px;margin-block:0px}");
  }
}
