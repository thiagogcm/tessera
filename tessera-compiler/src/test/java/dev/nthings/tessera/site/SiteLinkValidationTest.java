package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.el;
import static dev.nthings.tessera.core.Elements.form;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatNoException;
import static dev.nthings.tessera.support.HtmlAssertions.tuple;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Card;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.DesignToken;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.ImageLayer;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.State;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Diagnostics.Found;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

@DisplayName("Site link validation")
class SiteLinkValidationTest {
  private static final String[] PATHS = {
    "/", "/setup", "/guide", "/guides/start", "/guides/café", "/about.html"
  };

  @Test
  @DisplayName("a suggestion names the one published target that fits")
  void suggestsOnlyUnambiguousPublishedTargetsAndUsesTheResolvedDestination() {
    var broken =
        site(
                "/",
                div(
                    a("/gudie?lang=en").text("Transposed"),
                    a("/old#instal").text("Redirect"),
                    a("/guides/caf%C3%A9#caf%C3%A9+intor").text("Encoded"),
                    a("/assets/manual%20v2.pdf").text("Asset"),
                    a("/unrelated").text("Unknown")))
            .withRedirect("/old", "/guide");
    var failure =
        assertThrows(CompilationException.class, () -> Compiler.forSite().compile(broken));
    var fixes = failure.diagnostics().stream().map(d -> d.fix()).toList();
    assertThat(fixes).hasSize(5);
    assertThat(fixes.get(0)).contains("'/guide'");
    assertThat(fixes.get(1)).contains("'install'");
    assertThat(fixes.get(2)).contains("'café+intro'");
    assertThat(fixes.get(3)).contains("'/assets/manual v1.pdf'");
    assertThat(fixes.get(4)).doesNotContain("Did you mean");
  }

  @Test
  @DisplayName("a fragment suggestion needs exactly one id that fits")
  void suggestsLocalIdsOnlyWhenOneSpellingFits() {
    var page =
        PageDocument.of(
            "Guide",
            main(
                p("A").id(ElementRef.page("start")),
                p("B").id(ElementRef.page("stark")),
                a("#START").text("Case"),
                a("#star").text("Ambiguous"),
                a("#staart").text("Deletion")));
    var failure = assertThrows(CompilationException.class, () -> Compiler.forPage().compile(page));
    var issues = failure.diagnostics();
    assertThat(issues).hasSize(3);
    assertThat(issues.getFirst().fix()).contains("'start'");
    assertThat(issues.get(1).fix()).doesNotContain("Did you mean");
    assertThat(issues.getLast().fix()).contains("'start'");
  }

  @Test
  @DisplayName("absolute links to the own origin and fragments behind a redirect are checked")
  void validatesSameOriginUrlsAndRedirectFragments() {
    var compiler = Compiler.forSite();
    for (var href : List.of("https://EXAMPLE.com:443/missing", "//example.com/missing")) {
      assertThat(Diagnostics.rules(() -> compiler.compile(site("/", a(href).text("link")))))
          .contains("missing-route-or-asset");
    }
    var redirected = site("/", a("/old#absent").text("link")).withRedirect("/old", "/guide/");
    assertThat(Diagnostics.rules(() -> compiler.compile(redirected)))
        .contains("missing-route-fragment");
    compiler.compile(site("/", a("https://example.com:444/missing").text("external")));
    compiler.compile(site("/", a("/old#install").text("link")).withRedirect("/old", "/guide/"));
  }

  /// A docs site whose route at `source` also holds `link`: `/guide` has an `install` anchor and
  /// `/guides/café` a `café+intro` anchor, and one PDF is registered.
  private static SiteDefinition site(String source, Content link) {
    var routes = new ArrayList<SiteRoute>();
    for (var path : PATHS) {
      var body = main();
      if (path.equals("/guide")) {
        body.id(ElementRef.page("install"));
      } else if (path.equals("/guides/café")) {
        body.id(ElementRef.page("café+intro"));
      }
      if (path.equals(source)) {
        body.child(link);
      }
      routes.add(SiteRoute.of(path, PageDocument.of(path, body)));
    }
    return SiteDefinition.of(routes)
        .withBaseUrl(URI.create("https://example.com"))
        .withAssets(List.of(Asset.of("/assets/manual v1.pdf", new byte[] {1})));
  }

  static Stream<Arguments> resolvableLinks() {
    return Stream.of(
        argumentSet("an absolute route", "/", "/guide"),
        argumentSet("an index.html alias with an anchor", "/", "/guide/index.html#install"),
        argumentSet(
            "an encoded directory URL",
            "/guides/start",
            "/guides/caf%C3%A9/?mode=full#caf%C3%A9%2Bintro"),
        argumentSet(
            "an encoded sibling", "/guides/start", "../caf%C3%A9?mode=full#caf%C3%A9%2Bintro"),
        argumentSet("a query on the current page", "/guides/start", "?q=a+b"),
        argumentSet(
            "an encoded asset with a query",
            "/guides/start",
            "../../assets/manual%20v1.pdf?download=1"),
        argumentSet("an asset with a fragment", "/", "/assets/manual%20v1.pdf#page=2"),
        argumentSet("the generated sitemap", "/", "/sitemap.xml"),
        argumentSet("the generated search index", "/guide", "../search-index.json"),
        argumentSet("the top of another page", "/", "/guide#top"),
        argumentSet("the top of another page in capitals", "/", "/guides/caf%C3%A9/#TOP"),
        argumentSet("a relative path climbing above the root", "/guide", "../../setup"));
  }

  @ParameterizedTest
  @MethodSource("resolvableLinks")
  @DisplayName("links that resolve to a published page, anchor or file compile")
  void acceptsResolvableLinks(String source, String href) {
    var site = site(source, a(href).text("Read"));

    assertThatNoException().isThrownBy(() -> Compiler.forSite().compile(site));
  }

  static Stream<Arguments> brokenLinks() {
    return Stream.of(
        argumentSet(
            "an unknown route",
            "/",
            a("/does-not-exist").text("Read"),
            "missing-route-or-asset",
            "a"),
        argumentSet(
            "a path relative to the page's directory URL",
            "/guides/start",
            a("setup").text("Read"),
            "missing-route-or-asset",
            "a"),
        argumentSet(
            "an .html page written as a directory",
            "/",
            a("/about.html/").text("Read"),
            "missing-route-or-asset",
            "a"),
        argumentSet(
            "a missing anchor",
            "/",
            a("/guide#missing").text("Read"),
            "missing-route-fragment",
            "a"),
        argumentSet(
            "an encoded missing anchor behind a query",
            "/",
            a("/guide?mode=full#not%2Bhere").text("Read"),
            "missing-route-fragment",
            "a"),
        argumentSet(
            "a missing second resolution behind an external fallback",
            "/guide",
            img("https://cdn.example.org/a", "Coast")
                .dimensions(12, 12)
                .attr("srcset", "https://cdn.example.org/a?size=1,2 1x, /missing.webp 2x"),
            "missing-route-or-asset",
            "img"),
        argumentSet(
            "a missing preloaded image candidate",
            "/guide",
            el(HtmlTag.LINK)
                .attr("rel", "preload")
                .attr("as", "image")
                .attr("imagesrcset", "/guide 400w, /missing.webp 800w"),
            "missing-route-or-asset",
            "link"),
        argumentSet(
            "an unregistered image",
            "/guide",
            img("/assets/logo.svg", "Logo").dimensions(1, 1),
            "missing-route-or-asset",
            "img"),
        argumentSet(
            "a form sent to an undeclared endpoint",
            "/",
            form().attr("action", "/api/search").child(button("Search")),
            "missing-route-or-asset",
            "form"),
        argumentSet(
            "a button that sends its form elsewhere",
            "/",
            form().child(button("Save draft").attr("formaction", "/drafts")),
            "missing-route-or-asset",
            "button"));
  }

  @ParameterizedTest
  @MethodSource("brokenLinks")
  @DisplayName("a link that resolves to nothing is reported at its route and element")
  void reportsBrokenLinks(String source, Content link, String rule, String tag) {
    var site = site(source, link);

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route, Found::tag)
        .containsExactly(tuple(rule, source, tag));
  }

  @Test
  @DisplayName("a form can go to a page, a declared endpoint or another origin")
  void acceptsFormTargets() {
    var forms =
        div(
            form().attr("action", "/guide").child(button("Search")),
            form().attr("action", "/api/search?scope=docs").child(button("Search")),
            form().attr("action", "https://forms.example.org/send").child(button("Send")));
    var site = site("/", forms).withDynamicRoutes("/api/search");

    assertThatNoException().isThrownBy(() -> Compiler.forSite().compile(site));
  }

  @Test
  @DisplayName("an unregistered favicon contributed to the head is reported")
  void reportsBrokenHeadLinks() {
    DocumentComponent icon =
        context -> {
          context.contributeHead(el(HtmlTag.LINK).attr("rel", "icon").attr("href", "/favicon.ico"));
          return main().text("Home");
        };
    var site = SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", icon)));

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route, Found::tag)
        .containsExactly(tuple("missing-route-or-asset", "/", "link"));
  }

  @Test
  @DisplayName("broken links on several routes are all reported")
  void collectsBrokenLinksAcrossRoutes() {
    var site =
        SiteDefinition.of(
            SiteRoute.of("/", PageDocument.of("Home", main(a("/gone", "Gone")))),
            SiteRoute.of("/docs", PageDocument.of("Docs", main(a("/#missing", "Back")))));

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route)
        .containsExactlyInAnyOrder(
            tuple("missing-route-or-asset", "/"), tuple("missing-route-fragment", "/docs"));
  }

  @Test
  @DisplayName("ids and named anchors in raw HTML are targets on their page and on others")
  void acceptsRawTargets() {
    var legacy =
        Documents.rawHtml(
            "<A NAME='setup'></A><h2 id=q&amp;a>Q&amp;A</h2><svg><g id=\"key\"/></svg>"
                + "<h2 id=\"café-€5\">Café</h2><a href=\"#caf&eacute;-&#128;5\">Coffee</a>"
                + "<a href='?a=1&copy=2&gta=3#caf&eacute-&#x20AC;5'>Coffee, sorted</a>");
    var site =
        SiteDefinition.of(
            SiteRoute.of(
                "/",
                PageDocument.of(
                    "Home", main().children(a("#setup").text("Setup"), legacy, a("#key", "Key")))),
            SiteRoute.of(
                "/docs",
                PageDocument.of("Docs", main(a("/#setup", "Setup"), a("/#q%26a", "Questions")))));

    assertThatNoException().isThrownBy(() -> Compiler.forSite().compile(site));
  }

  static Stream<Arguments> rawLinks() {
    return Stream.of(
        argumentSet("a missing route", "<p><a class=x href='/gone'>Read</a>", "a"),
        argumentSet(
            "an unquoted image after a tag that never closes", "<br><img src=/gone.png>", "img"),
        argumentSet(
            "one image of a source set",
            "<img alt=\"\" srcset=\"/assets/manual%20v1.pdf 1x, /gone.png 2x\">",
            "img"),
        argumentSet("a form target", "<form\n  method=get action=\"/gone\"></form>", "form"));
  }

  @ParameterizedTest
  @MethodSource("rawLinks")
  @DisplayName("a broken link in raw HTML is reported at its element")
  void reportsBrokenRawLinks(String html, String tag) {
    var site = site("/", Documents.rawHtml(html));

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route, Found::tag)
        .containsExactly(tuple("missing-route-or-asset", "/", tag));
  }

  @Test
  @DisplayName("raw HTML keeps loose external URLs, scripts and markup that is not on the page")
  void ignoresWhatRawHtmlDoesNotLinkOnTheSite() {
    var html =
        """
        <!-- <a href="/gone"> > -->
        <script>document.write('<a href="/gone">')</script>
        <template><template><i id="a"></i></template><img src="/gone.png"></template>
        <textarea><a href="/gone"></textarea>
        <a href="https://fonts.example.org/css?family=A|B">Fonts</a>
        <a href="javascript:history.back()">Back</a> 1 < 2
        """;
    var site = site("/", Documents.rawHtml(html));

    assertThat(Compiler.forSite().compile(site).page("/").html()).contains(html);
  }

  static Stream<Arguments> loadedImages() {
    return Stream.of(
        argumentSet("an asset with an encoded space", "/assets/manual%20v1.pdf?v=2#page"),
        argumentSet("an endpoint", "/api/tile"),
        argumentSet("a redirect", "/old-tile"),
        argumentSet("another origin", "//cdn.example.org/tile.png"),
        argumentSet("an unchecked URL relative to the stylesheet", "tile.png"),
        argumentSet("an unchecked data URL", "data:image/png;base64,iVBORw0KGgo="));
  }

  @ParameterizedTest
  @MethodSource("loadedImages")
  @DisplayName("a style image that something serves, or that is not root-relative, compiles")
  void acceptsStyleImages(String url) {
    var site =
        site("/guide", div().backgroundImage(CssImage.url(url)))
            .withDynamicRoutes("/api/tile")
            .withRedirect("/old-tile", "/api/tile");

    assertThatNoException().isThrownBy(() -> Compiler.forSite().compile(site));
  }

  static Stream<Arguments> brokenStyleImages() {
    var missing = CssImage.url("/assets/caf%C3%A9.png");
    var layer = ImageLayer.of(missing);
    var drift = Keyframes.named("drift").end(s -> s.backgroundImage(missing));
    return Stream.of(
        argumentSet("a background", div().backgroundImage(missing), "div"),
        argumentSet(
            "the dark side of a background",
            div().backgroundImage(CssImage.lightDark(CssImage.none(), missing)),
            "div"),
        argumentSet(
            "a layer among others",
            section(div().background(Background.over(CssColor.white(), layer.cover(), layer))),
            "div"),
        argumentSet("a mask on hover", p().on(State.HOVER, h -> h.mask(layer)), "p"),
        argumentSet(
            "a generated box", p().styles(Layout.backdrop(s -> s.backgroundImage(missing))), "p"),
        argumentSet(
            "a scope",
            Card.of("Tides")
                .scopeStyles(s -> s.select(":scope > *", c -> c.backgroundImage(missing))),
            "article"),
        argumentSet(
            "keyframes, which no element names",
            div().animation(Animation.of(drift, CssDuration.ms(200), Easing.linear())),
            ""));
  }

  @ParameterizedTest
  @MethodSource("brokenStyleImages")
  @DisplayName("an unregistered style image is reported once, at the element it styles")
  void reportsBrokenStyleImages(Content styled, String tag) {
    var site = site("/guide", styled);

    assertThat(Diagnostics.of(() -> Compiler.forSite().compile(site)))
        .extracting(Found::rule, Found::route, Found::tag)
        .containsExactly(tuple("missing-route-or-asset", "/guide", tag));
  }

  @Test
  @DisplayName("document styles are checked once for the whole site")
  void reportsBrokenDocumentImages() {
    var image = CssImage.url("/assets/paper.png");
    var compiler =
        Compiler.forSite()
            .withDocumentStyles(document -> document.select("body", s -> s.backgroundImage(image)));
    var site = site("/guide", div().backgroundImage(image));

    assertThat(Diagnostics.of(() -> compiler.compile(site)))
        .extracting(Found::rule, Found::route)
        .containsExactly(tuple("missing-route-or-asset", null));
  }

  @Test
  @DisplayName("images in theme tokens are checked, including the dark side of a pair")
  void reportsBrokenThemeImages() {
    var art = new DesignToken.Image("art", CssImage.none());
    var pair = CssImage.lightDark(CssImage.none(), CssImage.url("/assets/night.png"));
    var compiler = Compiler.forSite().withTheme(Theme.defaults().with(art, pair));
    var site = site("/guide", div().backgroundImage(art));

    assertThat(Diagnostics.of(() -> compiler.compile(site)))
        .extracting(Found::rule, Found::route)
        .containsExactly(tuple("missing-route-or-asset", null));
  }

  @Test
  @DisplayName("a style image URL is read as written, and authored CSS text is not checked")
  void readsStyleImagesAsWritten() {
    var spaced = site("/", div().backgroundImage(CssImage.url("/ a\\b.png")));
    assertThat(Diagnostics.rules(() -> Compiler.forSite().compile(spaced)))
        .containsExactly("invalid-url");
    var spelled = site("/", div().backgroundImage(CssImage.url("/face/&'2(1).png")));
    assertThatThrownBy(() -> Compiler.forSite().compile(spelled))
        .hasMessageContaining("\"/face/&'2(1).png\"");
    var authored = site("/", div().css("background-image", "url(\"/gone.png\")"));
    assertThatNoException().isThrownBy(() -> Compiler.forSite().compile(authored));
  }
}
