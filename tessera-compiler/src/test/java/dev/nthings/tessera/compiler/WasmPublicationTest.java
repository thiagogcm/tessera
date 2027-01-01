package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.button;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.core.Elements.section;
import static dev.nthings.tessera.core.Elements.template;
import static dev.nthings.tessera.core.Elements.textarea;
import static dev.nthings.tessera.document.Documents.wasmMount;
import static dev.nthings.tessera.document.Documents.wasmStart;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.components.Button;
import dev.nthings.tessera.components.ColorSchemeToggle;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.HtmlTag;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.RenderedPage;
import dev.nthings.tessera.support.Snapshots;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Wasm publication")
class WasmPublicationTest {
  private static final byte[] EMPTY_MODULE = {0, 'a', 's', 'm', 1, 0, 0, 0};

  private static WasmBundle bundle() {
    return new WasmBundle("reader", "run();".getBytes(StandardCharsets.UTF_8), EMPTY_MODULE);
  }

  @Test
  @DisplayName("an image without a WebAssembly header is rejected")
  void rejectsInvalidImages() {
    assertThatIllegalArgumentException()
        .isThrownBy(() -> new WasmBundle("reader", new byte[0], new byte[] {1}));
  }

  @Test
  @DisplayName("the inspected tree names the bundle files that the compiler publishes")
  void inspectsPublishedMount() {
    var bundle = bundle().withDependency("index", Asset.text("/index.json", "{}"));
    var document = PageDocument.of("Reader", wasmMount("reader", "reader", bundle, p("Fallback")));
    var compiler = Compiler.forPage().withOutputMode(OutputMode.external("/assets"));

    var host = RenderedPage.of(compiler.compile(document)).elementById("reader");
    assertThat(Inspector.of(compiler).tree(document).body().toString())
        .contains(host.attr("data-tessera-image"));
  }

  /// The URL and integrity `host` declares for its launcher and its image.
  private static Map<String, String> declared(Element host) {
    var declared = new LinkedHashMap<String, String>();
    declared.put(host.attr("data-tessera-entry"), host.attr("data-tessera-integrity"));
    declared.put(host.attr("data-tessera-image"), host.attr("data-tessera-image-integrity"));
    return declared;
  }

  private static String sha384(byte[] content) throws NoSuchAlgorithmException {
    return "sha384-"
        + Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-384").digest(content));
  }

  @Test
  @DisplayName("every published resource verifies against the integrity the page declares for it")
  void publishesVerifiableResources() throws Exception {
    var view = "edit\"<&=view";
    var id = "editor\"<&";
    var compiled =
        Compiler.forPage()
            .withOutputMode(OutputMode.external("/assets/nested/"))
            .compile(PageDocument.of("Mount", wasmMount(id, view, bundle(), p("Fallback"))));
    var page = RenderedPage.of(compiled);
    var host = page.elementById(id);
    Map<String, Asset> assets =
        compiled.assets().stream()
            .collect(Collectors.toMap(asset -> asset.path().value(), asset -> asset));

    assertThat(host.attr("data-tessera-view")).isEqualTo(view);
    assertThat(host.text()).isEqualTo("Fallback");
    assertThat(assets.keySet()).allMatch(path -> path.startsWith("/assets/nested/"));
    assertThat(assets.get(host.attr("data-tessera-image")).contentType())
        .isEqualTo("application/wasm");
    var declared = declared(host);
    var bootstrap = page.element("script[integrity]");
    assertThat(bootstrap).hasAttribute("crossorigin", "anonymous");
    declared.put(bootstrap.attr("src"), bootstrap.attr("integrity"));
    assertThat(declared).hasSize(3);
    for (var entry : declared.entrySet()) {
      assertThat(assets).containsKey(entry.getKey());
      assertThat(sha384(assets.get(entry.getKey()).content())).isEqualTo(entry.getValue());
    }
    assertThat(compiled.headers()).containsKey("Content-Security-Policy");
  }

  @Test
  @DisplayName("a mount page's policy allows its import map and style by hash")
  void policyAllowsInlineContentByHash() throws NoSuchAlgorithmException {
    var script =
        PageScript.of("chart-view", "import \"chart\";")
            .withImports(ScriptModule.of("chart", "export {};"));
    DocumentComponent page =
        context -> {
          context.contributeScript(script);
          return main()
              .child(ColorSchemeToggle.of())
              .child(wasmMount("one", "a", bundle(), p("Fallback")));
        };
    var compiled =
        Compiler.forPage()
            .withOutputMode(OutputMode.external("/assets"))
            .compile(PageDocument.of("Mount", page));

    var rendered = RenderedPage.of(compiled);
    var inline = rendered.elements("script:not([src])");
    assertThat(inline.eachAttr("type")).containsExactly("importmap");
    assertThat(compiled.headers().get("Content-Security-Policy"))
        .contains(
            "script-src 'self' " + hashSource(inline.getFirst().data()) + " 'wasm-unsafe-eval'")
        .contains("style-src 'self' " + hashSource(rendered.element("style").data()) + ";");
  }

  @Test
  @DisplayName("a mount page's policy allows authored scripts and styles, but no data block")
  void policyAllowsAuthoredInlineContent() throws NoSuchAlgorithmException {
    DocumentComponent content =
        context -> {
          context.contributeHead(
              dev.nthings.tessera.core.Elements.el(HtmlTag.STYLE).text("p{color:red}"));
          return main()
              .children(
                  wasmMount("one", "a", bundle(), p("Fallback")),
                  Documents.script("module", "console.log('</script>');\r\n"),
                  Documents.script("application/ld+json", "{}"));
        };
    var document = PageDocument.of("Mount", content);
    var site =
        Compiler.forSite()
            .compile(SiteDefinition.of(SiteRoute.of("/", document)))
            .page("/")
            .headers();
    var page = Compiler.forPage().withOutputMode(OutputMode.external("/assets")).compile(document);

    assertThat(site.get("Content-Security-Policy"))
        .isEqualTo(page.headers().get("Content-Security-Policy"))
        // The browser hashes the text after it normalizes the line ends.
        .contains(
            "script-src 'self' "
                + hashSource("console.log('<\\/script>');\n")
                + " 'wasm-unsafe-eval'")
        .contains(hashSource("p{color:red}"));
  }

  @Test
  @DisplayName("inspecting a page accepts what its compiler accepts")
  void inspectsAPageWithADependency() {
    var bundle = bundle().withDependency("index", Asset.text("/index.txt", "words"));
    var document = PageDocument.of("Mount", wasmMount("one", "a", bundle, p("Fallback")));
    var compiler = Compiler.forPage().withOutputMode(OutputMode.external("/assets"));

    assertThat(compiler.compile(document).assets()).hasSize(5);
    assertThat(Inspector.of(compiler).tree(document).body()).hasSize(1);
  }

  private static String hashSource(String text) throws NoSuchAlgorithmException {
    var digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
    return "'sha256-" + Base64.getEncoder().encodeToString(digest) + "'";
  }

  @Test
  @DisplayName("an inline page holds each bundle resource once and links no file")
  void inlinePageHoldsItsBundles() throws Exception {
    var body =
        main()
            .child(wasmMount("one", "a", bundle(), p("Home")))
            .child(wasmMount("two", "b", bundle(), p("More")));
    var compiled = Compiler.forPage().compile(PageDocument.of("Mount", body));
    var page = RenderedPage.of(compiled);

    assertThat(compiled.assets()).isEmpty();
    assertThat(page.elements("[src], link[rel=stylesheet]")).isEmpty();
    assertThat(page.element("script[type=module]").data()).contains("WebAssembly");
    var embedded = new LinkedHashMap<String, String>();
    for (var block : page.elements("script[data-tessera-embedded]")) {
      assertThat(block).hasAttribute("type", "application/gzip");
      try (var content =
          new GZIPInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(block.data())))) {
        embedded.put(block.attr("data-tessera-embedded"), sha384(content.readAllBytes()));
      }
    }
    assertThat(embedded).containsExactlyInAnyOrderEntriesOf(declared(page.elementById("two")));
    assertThat(compiled.headers().get("Content-Security-Policy"))
        .contains("connect-src 'self' data: blob:");
  }

  @Test
  @DisplayName("shared bundles publish once and the deployment policy applies only to mount pages")
  void deduplicatesAcrossPagesAndKeepsPolicyLocal() {
    var home =
        main()
            .child(wasmMount("one", "a", bundle(), p().text("Home")))
            .child(wasmMount("two", "b", bundle(), p().text("More")));
    var site =
        Compiler.forSite()
            .withOutputMode(OutputMode.external("/"))
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Mount", home)),
                    SiteRoute.of(
                        "/share",
                        PageDocument.of("Share", wasmMount("one", "a", bundle(), p("Share")))),
                    SiteRoute.of("/plain", PageDocument.of("Plain", main().text("Plain")))));

    assertThat(site.assets().keySet()).filteredOn(path -> path.startsWith("/wasm/")).hasSize(3);
    assertThat(site.page("/").headers()).containsKey("Speculation-Rules");
    assertThat(site.page("/share").headers()).containsKey("Speculation-Rules");
    assertThatThrownBy(() -> site.page("/").headers().clear())
        .isInstanceOf(UnsupportedOperationException.class);
    var rulesHeader = site.page("/").headers().get("Speculation-Rules");
    assertThat(rulesHeader).isNotNull();
    assertThat(site.assets()).containsKey(rulesHeader.replace("\"", ""));
    var mounted = RenderedPage.of(site, "/");
    assertThat(mounted.elements("script[integrity]")).hasSize(1);
    assertThat(mounted.elements("script[type=speculationrules]")).isEmpty();
    assertThat(RenderedPage.of(site, "/plain").elements("script[type=speculationrules]"))
        .hasSize(1);
  }

  private static CompiledSite siteWithPolicy(String name, String policy) {
    var headers = new LinkedHashMap<String, String>();
    headers.put(name, policy);
    var mount = wasmMount("one", "a", bundle(), p("Fallback"));
    return Compiler.forSite()
        .compile(
            SiteDefinition.of(
                    SiteRoute.of("/plain", PageDocument.of("Plain", main().text("Plain"))),
                    SiteRoute.of("/editor", PageDocument.of("Editor", mount)),
                    SiteRoute.of("/viewer", PageDocument.of("Viewer", mount)))
                .withHeaders(headers));
  }

  @ParameterizedTest
  @ValueSource(strings = {"Content-Security-Policy", "content-security-policy"})
  @DisplayName("the site's own policy is the only one a mount page gets")
  void sitePolicyReplacesTheGeneratedOne(String name) {
    var policy =
        "default-src 'self'; script-src 'self' 'wasm-unsafe-eval' https://analytics.example";
    var site = siteWithPolicy(name, policy);

    assertThat(site.headersFile()).startsWith("/*\n  " + name + ": " + policy + "\n");
    assertThat(site.headersFile().toLowerCase(Locale.ROOT))
        .containsOnlyOnce("content-security-policy");
    // The page still holds no inline rules, so the header must keep naming their file.
    assertThat(site.page("/editor").headers()).containsOnlyKeys("Speculation-Rules");
    assertThat(site.warnings()).isEmpty();
  }

  @Test
  @DisplayName("a policy that only reports leaves the generated one in place")
  void reportOnlyPolicyKeepsTheGeneratedOne() {
    var site = siteWithPolicy("Content-Security-Policy-Report-Only", "default-src 'none'");

    assertThat(site.page("/editor").headers()).containsKey("Content-Security-Policy");
    assertThat(site.warnings()).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "default-src 'self'",
        "default-src *; script-src 'self' 'unsafe-inline'",
        "default-src 'wasm-unsafe-eval'; script-src 'self'",
        "script-src 'self'; script-src 'wasm-unsafe-eval'",
        "script-src 'wasm-unsafe-eval', default-src 'self'",
        "script-src"
      })
  @DisplayName("a site policy that blocks WebAssembly is reported once as a warning")
  void warnsAboutPoliciesThatBlockWasm(String policy) {
    assertThat(siteWithPolicy("Content-Security-Policy", policy).warnings())
        .singleElement()
        .satisfies(warning -> {
          assertThat(warning.rule()).isEqualTo("wasm-policy");
          assertThat(warning.severity()).isEqualTo(Diagnostic.Severity.WARNING);
          assertThat(warning.message()).contains("\"/editor\" and on 1 more");
        });
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "img-src 'self'",
        "default-src 'self' 'wasm-unsafe-eval'",
        "Script-Src 'self' 'WASM-unsafe-eval'; default-src 'none'",
        "script-src 'self' 'unsafe-eval'"
      })
  @DisplayName("a site policy that lets WebAssembly run gets no warning")
  void acceptsPoliciesThatAllowWasm(String policy) {
    assertThat(siteWithPolicy("Content-Security-Policy", policy).warnings()).isEmpty();
  }

  @Test
  @DisplayName("fallback content takes the ids the live root renders in the same host")
  void fallbackIdsMatchTheLiveRoot() {
    var content =
        main()
            .children(
                Field.of("Notes", Forms.input("notes", InputType.TEXT)),
                p("Intro").id(ElementRef.scoped("intro")),
                p("Pinned").id(ElementRef.page("pinned")));
    var page =
        RenderedPage.of(
            Compiler.forPage()
                .compile(PageDocument.of("Mount", wasmMount("notes", "notes", bundle(), content))));
    var fallbackIds =
        page.elementById("notes").select("[id]").stream()
            .map(Element::id)
            .filter(id -> !id.equals("notes"))
            .toList();

    assertThat(fallbackIds)
        .contains("notes--intro", "pinned")
        .containsExactlyInAnyOrderElementsOf(Snapshots.render(content, "notes").ids());
  }

  @Test
  @DisplayName("a view shows its state without handlers, as a fallback and on a static page")
  void showsTheInitialStateOfAView() {
    Supplier<Content> view =
        () ->
            section(
                Button.of("Save").onClick(() -> {}),
                button("Close"),
                Forms.input("name", InputType.TEXT).ariaLabel("Name").bindValue("Ada", _ -> {}),
                Forms.input("news", InputType.CHECKBOX)
                    .ariaLabel("News")
                    .bindChecked(true, _ -> {}),
                Documents.late(_ -> button("Clear").onClick(() -> {})));
    var page =
        RenderedPage.of(
            Compiler.forPage()
                .compile(
                    PageDocument.of(
                        "Profile",
                        main(
                            wasmMount("profile", "profile", bundle(), view.get()),
                            div(Documents.still(view.get())).id(ElementRef.page("static"))))));

    for (var id : List.of("profile", "static")) {
      var shown = page.elementById(id);
      assertThat(shown.select("button[disabled]").eachText()).containsExactly("Save", "Clear");
      assertThat(shown.selectFirst("input[name=name]")).hasAttribute("value", "Ada");
      assertThat(shown.selectFirst("input[name=news]").hasAttr("checked")).isTrue();
    }
  }

  static Stream<Arguments> misplacedMounts() {
    var bundle = bundle();
    var mount = wasmMount("host", "view", bundle, p().text("Fallback"));
    return Stream.of(
        argumentSet(
            "a mount nested in another mount's fallback",
            wasmMount("outer", "view", bundle, wasmMount("inner", "view", bundle, p().text("x"))),
            "wasm-mount-placement"),
        argumentSet("a mount inside a template", template().child(mount), "wasm-mount-placement"),
        argumentSet(
            "a mount inside a textarea",
            textarea().ariaLabel("Text").child(mount),
            "wasm-mount-placement"),
        argumentSet(
            "a fallback action that cannot launch Java",
            wasmMount("host", "view", bundle, WasmActivation.PRESS, button("About")),
            "wasm-activation"),
        argumentSet(
            "an unlabeled image in the fallback",
            wasmMount("view", "view", bundle, img("/cover.svg", "").removeAttr("alt")),
            "image-alt"));
  }

  @ParameterizedTest
  @MethodSource("misplacedMounts")
  @DisplayName("mount placement and fallback content are validated")
  void validatesMountPlacementAndFallback(Content content, String rule) {
    assertThat(
            Diagnostics.rules(() -> Compiler.forPage().compile(PageDocument.of("Mount", content))))
        .contains(rule);
  }

  @Test
  @DisplayName("a host declares its activation and the size the progress is measured against")
  void declaresActivation() {
    var fallback = p("Loading").inlineSize(WasmBundle.PROGRESS).id(ElementRef.scoped("progress"));
    var page =
        RenderedPage.of(
            Compiler.forPage()
                .withOutputMode(OutputMode.external("/assets/"))
                .compile(
                    PageDocument.of(
                        "Mounts",
                        main()
                            .children(
                                wasmMount("first", "view", bundle(), fallback),
                                wasmMount(
                                    "second",
                                    "view",
                                    bundle(),
                                    WasmActivation.PRESS,
                                    wasmStart("Start"))))));

    assertThat(page.elementById("first").hasAttr("data-tessera-activation")).isFalse();
    assertThat(page.elementById("second")).hasAttribute("data-tessera-activation", "press");
    assertThat(page.elementById("second"))
        .hasAttribute("data-tessera-image-size", Integer.toString(EMPTY_MODULE.length));
    assertThat(page.css())
        .contains(
            "@property --tessera-progress{syntax:\"<percentage>\";inherits:true;initial-value:0%}",
            "inline-size:var(--tessera-progress)");
  }
}
