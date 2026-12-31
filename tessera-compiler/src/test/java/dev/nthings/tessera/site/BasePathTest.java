package dev.nthings.tessera.site;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.el;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.document.Documents.rawHtml;
import static dev.nthings.tessera.document.Documents.wasmMount;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.ImageSources;
import dev.nthings.tessera.components.SearchPalette;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.css.Background;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssImage;
import dev.nthings.tessera.css.ImageLayer;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.document.components.SocialMeta;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.support.Json;
import dev.nthings.tessera.support.RenderedPage;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.assertj.core.groups.Tuple;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// A site published at `https://user.example/project/`. Its author writes every URL from the site
/// root, as on a site with its own origin.
@DisplayName("A site under the path of its base URL")
class BasePathTest {
  private static final String[] FILES = {
    "/small.png", "/large.png", "/movie.mp4", "/poster.png", "/texture.png", "/og.png"
  };

  private static CompiledSite site;

  @BeforeAll
  static void compile() {
    site = compile("https://user.example/project/", OutputMode.Stylesheets.SHARED);
  }

  private static CompiledSite compile(String baseUrl, OutputMode.Stylesheets stylesheets) {
    return Compiler.forSite()
        .withOutputMode(OutputMode.external("/assets", stylesheets))
        .compile(definition().withBaseUrl(URI.create(baseUrl)));
  }

  private static SiteDefinition definition() {
    DocumentComponent home =
        context -> {
          context.contributeWorker(ScriptModule.of("sum", "postMessage(1)"));
          context.contributeScript(
              PageScript.of("start", "import {go} from 'page-only'; go();")
                  .withImports(ScriptModule.of("page-only", "export const go = () => {};")));
          return main(
              a("/guide/?tab=2#top").text("Guide"),
              a("guide/").text("Relative"),
              a("/").text("Home"),
              a("#local").text("Here"),
              a("https://user.example/other/").text("Another project"),
              a("https://cdn.example/file.js").text("Elsewhere"),
              Image.of("/small.png", "Plot")
                  .dimensions(10, 10)
                  .sources(
                      ImageSources.widths(
                          "50vw",
                          new ImageSources.Width("/small.png", 400),
                          new ImageSources.Width("/large.png", 800))),
              el(HtmlTag.VIDEO).attr("src", "/movie.mp4").attr("poster", "/poster.png"),
              el(HtmlTag.FORM).attr("action", "/api/save"),
              SearchPalette.of(),
              div()
                  .id(ElementRef.page("local"))
                  .background(
                      Background.over(
                          CssColor.white(), ImageLayer.of(CssImage.url("/texture.png")))));
        };
    var guide =
        Elements.fragment(
            SocialMeta.of("Guide").withImage("/og.png"),
            main(
                p("Guide"),
                rawHtml(
                    "<a href='/#local'>Plot</a><a href=&#47;guide/?by=o&#39;neil&copy=2>Guide</a>"
                        + "<a href='/&#x2f;cdn.example/?a=1&b=2'>CDN</a><img alt=\"\" src=/small.png"
                        + " srcset=\"/small.png 1x, /large.png 2x\">")),
            wasmMount(
                "chart",
                "chart",
                new WasmBundle(
                    "chart",
                    "run();".getBytes(StandardCharsets.UTF_8),
                    new byte[] {0, 'a', 's', 'm', 1, 0, 0, 0}),
                p("Loading")));
    var assets = new ArrayList<Asset>();
    for (var file : FILES) {
      assets.add(Asset.of(file, new byte[] {1}));
    }
    return SiteDefinition.of(
            SiteRoute.of("/", PageDocument.of("Home", home)),
            SiteRoute.of("/guide", PageDocument.of("Guide", guide)))
        .withAssets(assets)
        .withIcon(Asset.text("/icon.svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"/>"))
        .withFonts(FontFace.of("Inter", Asset.of("/fonts/inter.woff2", new byte[] {1, 2})))
        .withDynamicRoutes("/api/save")
        .withRedirect("/old", "/guide/");
  }

  /// Every URL that `page` names in an element, each candidate of a source set on its own.
  private static List<String> urls(RenderedPage page) {
    var urls = new ArrayList<String>();
    for (var name :
        List.of(
            "href",
            "src",
            "poster",
            "action",
            "data-search-index",
            "data-tessera-entry",
            "data-tessera-image")) {
      page.elements("[" + name + "]").forEach(element -> urls.add(element.attr(name)));
    }
    for (var element : page.elements("[srcset]")) {
      for (var candidate : element.attr("srcset").split(", *")) {
        urls.add(candidate.split(" ")[0]);
      }
    }
    return urls;
  }

  /// The file or page a URL under the base path requests.
  private static void assertPublished(CompiledSite site, String url) {
    assertThat(url).startsWith("/project/");
    var path = url.substring("/project".length()).split("[?#]")[0];
    var route = path.length() > 1 && path.endsWith("/") ? path.replaceAll("/$", "") : path;
    assertThat(
            site.assets().containsKey(path)
                || site.pages().containsKey(route)
                || path.equals("/api/save"))
        .as(url)
        .isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"/", "/guide"})
  @DisplayName("each URL of the site that a page names leads to a published file under the path")
  void publishesPageUrls(String route) {
    var page = RenderedPage.of(site, route);

    var local =
        urls(page).stream()
            .filter(url -> !url.matches("(https:|//|#).*"))
            .filter(url -> !url.equals("guide/"))
            .toList();
    assertThat(local).hasSizeGreaterThan(4).allSatisfy(url -> assertPublished(site, url));
    assertThat(page.element("html").attr("data-base-path")).isEqualTo("/project");
  }

  @Test
  @DisplayName("a link keeps its query and fragment, and one that names no site path is unchanged")
  void keepsOtherUrls() {
    assertThat(RenderedPage.of(site, "/").elements("main > a"))
        .extracting(link -> link.attr("href"))
        .containsExactly(
            "/project/guide/?tab=2#top",
            "guide/",
            "/project/",
            "#local",
            "https://user.example/other/",
            "https://cdn.example/file.js");
  }

  @Test
  @DisplayName("URLs in raw HTML gain the path by what their character references stand for")
  void publishesEncodedRawUrls() {
    assertThat(RenderedPage.of(site, "/guide").elements("main a"))
        .extracting(link -> link.attr("href"))
        .containsExactly(
            "/project/#local", "/project/guide/?by=o'neil&copy=2", "//cdn.example/?a=1&b=2");
  }

  @ParameterizedTest
  @ValueSource(strings = {"SHARED", "ROUTE"})
  @DisplayName("images and fonts in the stylesheets are requested under the path")
  void publishesStylesheetUrls(String stylesheets) {
    var compiled =
        compile("https://user.example/project", OutputMode.Stylesheets.valueOf(stylesheets));
    var css = compiled.page("/").css();

    var urls =
        Pattern.compile("url\\(\"([^\"]*)\"\\)")
            .matcher(css)
            .results()
            .map(found -> found.group(1).replace("\\2f", "/").replace("\\2e", "."))
            .distinct();
    assertThat(urls)
        .containsExactlyInAnyOrder("/project/fonts/inter.woff2", "/project/texture.png");
  }

  @Test
  @DisplayName("scripts load their modules and workers under the path")
  void publishesScriptUrls() {
    var page = RenderedPage.of(site, "/");
    var imports = Json.parse(page.element("script[type=importmap]").data()).get("imports");
    var worker = Json.parse(page.element("script[data-tessera-worker=sum]").data()).string();

    assertPublished(site, imports.get("page-only").string());
    assertPublished(site, imports.get("tessera:workers").string());
    assertPublished(site, worker);
  }

  @Test
  @DisplayName("search results, redirects and speculation rules lead under the path")
  void publishesGeneratedFiles() {
    var index = Json.parse(site.searchIndexJson()).list();
    assertThat(index)
        .extracting(entry -> entry.get("url").string())
        .containsExactly("/project/", "/project/guide/");
    assertThat(site.assets().get("/_redirects").textContent())
        .isEqualTo("/old /project/guide/ 301\n");
    var rules = Json.parse(RenderedPage.of(site, "/").element("[type=speculationrules]").data());
    var where = rules.get("prerender").list().getFirst().get("where").get("and").list();
    assertThat(where.getFirst().get("href_matches").string()).isEqualTo("/project/*");
    assertThat(where.getLast().get("not").get("href_matches").list())
        .extracting(Json.Node::string)
        .containsExactly("/project/api/save");
    var header = site.headers().get("/guide").get("Speculation-Rules");
    assertPublished(site, header.replace("\"", ""));
  }

  @Test
  @DisplayName("canonical, sitemap and preview image URLs are absolute under the path")
  void publishesAbsoluteUrls() {
    var guide = RenderedPage.of(site, "/guide");

    assertThat(guide.element("link[rel=canonical]").attr("href"))
        .isEqualTo("https://user.example/project/guide/");
    assertThat(guide.element("meta[property=og:image]").attr("content"))
        .isEqualTo("https://user.example/project/og.png");
    assertThat(site.sitemapXml())
        .contains(
            "<loc>https://user.example/project/</loc>",
            "<loc>https://user.example/project/guide/</loc>");
  }

  @Test
  @DisplayName("files and host rules keep their paths from the site root")
  void keepsFilePaths() {
    assertThat(site.basePath()).isEqualTo("/project");
    assertThat(site.pages().keySet()).containsExactly("/", "/guide");
    assertThat(site.assets().keySet())
        .contains(FILES)
        .noneMatch(path -> path.startsWith("/project"));
    assertThat(site.headersFile()).contains("\n/guide/\n").doesNotContain("\n/project");
  }

  @Test
  @DisplayName("a site at the root of its origin names no base path")
  void leavesRootSitesAlone() {
    var root = compile("https://root.example/", OutputMode.Stylesheets.SHARED);

    assertThat(root.basePath()).isEmpty();
    assertThat(root.pages().get("/")).doesNotContain("data-base-path", "/project");
    assertThat(RenderedPage.of(root, "/").element("main > a").attr("href"))
        .isEqualTo("/guide/?tab=2#top");
  }

  private static List<Tuple> problems(Content... links) {
    var definition =
        SiteDefinition.of(
                SiteRoute.of("/", PageDocument.of("Home", main().children(links))),
                SiteRoute.of("/guide", PageDocument.of("Guide", main(p("Guide")))))
            .withBaseUrl(URI.create("https://user.example/project"));
    var failure =
        assertThrows(CompilationException.class, () -> Compiler.forSite().compile(definition));
    return failure.diagnostics().stream()
        .map(found -> tuple(found.rule(), found.fix().contains("Leave out /project")))
        .toList();
  }

  @Test
  @DisplayName("a link that already has the path is told to leave it out")
  void reportsARepeatedPath() {
    assertThat(problems(a("/project/guide/").text("Guide"), a("/project").text("Home")))
        .containsExactly(
            tuple("missing-route-or-asset", true), tuple("missing-route-or-asset", true));
  }

  @Test
  @DisplayName("a missing page, and a relative link that climbs out of the site, are reported")
  void reportsLinksThatLeadNowhere() {
    assertThat(
            problems(
                a("/missing/").text("Missing"),
                a("https://user.example/project/missing/").text("Missing by its full URL"),
                a("../other/").text("Out")))
        .containsOnly(tuple("missing-route-or-asset", false))
        .hasSize(3);
  }

  @Test
  @DisplayName("the current page is recognized by its full URL")
  void recognizesTheCurrentPage() {
    DocumentComponent probe =
        context -> {
          var address = context.address().orElseThrow();
          return main(
              p(String.valueOf(address.isCurrent("/guide/"))),
              p(String.valueOf(address.isCurrent("https://user.example/project/guide/"))),
              p(String.valueOf(address.isCurrent("https://user.example/guide/"))),
              img("/small.png", "Plot").dimensions(1, 1));
        };
    var compiled =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(SiteRoute.of("/guide", PageDocument.of("Guide", probe)))
                    .withAssets(Asset.of("/small.png", new byte[] {1}))
                    .withBaseUrl(URI.create("https://user.example/project")));

    assertThat(RenderedPage.of(compiled, "/guide").elements("p"))
        .extracting(Element::text)
        .containsExactly("true", "true", "false");
  }
}
