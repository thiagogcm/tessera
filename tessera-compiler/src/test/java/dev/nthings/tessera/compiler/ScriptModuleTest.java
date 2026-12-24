package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.custom;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatNoException;
import static dev.nthings.tessera.support.HtmlAssertions.tuple;

import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Json;
import dev.nthings.tessera.support.RenderedPage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Vendored script modules")
class ScriptModuleTest {

  private static final ScriptModule CHART =
      ScriptModule.of("chart", "export function draw() { return 1; }");
  private static final ScriptModule DATES =
      ScriptModule.of("@acme/dates", "export const today = () => new Date();");

  private static DocumentComponent widget(PageScript script) {
    return context -> {
      context.contributeScript(script);
      return main().child(custom("test-chart"));
    };
  }

  private static PageScript chartScript() {
    return PageScript.of("test-chart", "import { draw } from \"chart\"; draw();")
        .withImports(CHART, DATES);
  }

  @Test
  @DisplayName("an imported module is published hashed and resolved by the page's import map")
  void publishesModulesAndImportMap() {
    var site =
        Compiler.forSite()
            .withOutputMode(OutputMode.external("/static"))
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("Home", widget(chartScript()))),
                    SiteRoute.of("/plain", PageDocument.of("Plain", main(p("Plain"))))));

    var home = RenderedPage.of(site, "/");
    var map = home.element("script[type=importmap]");
    var imports = Json.parse(map.data()).get("imports");
    var chartPath = imports.get("chart").string();
    assertThat(chartPath).matches("/static/modules/chart-[a-z0-9]+/index\\.js");
    assertThat(site.assets().get(chartPath).textContent())
        .isEqualTo(CHART.files().getFirst().textContent());
    assertThat(site.assets().get(chartPath).contentType()).startsWith("text/javascript");
    assertThat(site.assets().get(imports.get("@acme/dates").string()).textContent())
        .isEqualTo(DATES.files().getFirst().textContent());
    assertThat(home.html().indexOf("type=\"importmap\""))
        .isLessThan(home.html().indexOf("type=\"module\""));
    assertThat(RenderedPage.of(site, "/plain").elements("script[type=importmap]")).isEmpty();
  }

  @Test
  @DisplayName("inline output holds every module in the import map and publishes no file")
  void inlineOutputEmbedsModules() {
    var compiled = Compiler.forPage().compile(PageDocument.of("Home", widget(chartScript())));

    assertThat(compiled.assets()).isEmpty();
    var imports =
        Json.parse(RenderedPage.of(compiled).element("script[type=importmap]").data())
            .get("imports");
    assertThat(embedded(imports.get("chart").string()))
        .isEqualTo(CHART.files().getFirst().textContent());
    assertThat(embedded(imports.get("@acme/dates").string()))
        .isEqualTo(DATES.files().getFirst().textContent());
    assertThat(compiled.headers().get("Content-Security-Policy"))
        .contains("script-src 'unsafe-inline' 'wasm-unsafe-eval' data: blob:");
  }

  @Test
  @DisplayName("an embedded module names its other files through the import map or a data URL")
  void inlineOutputRewritesReferences(@TempDir Path root) throws IOException {
    Files.createDirectories(root.resolve("chunks"));
    Files.writeString(
        root.resolve("main.js"),
        "import { a } from './chunks/a.js'; import('./chunks/a.js'); import 'other';");
    Files.writeString(
        root.resolve("chunks/a.js"),
        "import '../main.js'; export const a = new URL('../data.bin', import.meta.url);");
    Files.write(root.resolve("data.bin"), new byte[] {1, 2});
    var imports = inlineImports(ScriptModule.directory("chart", root, "main.js"));

    assertThat(embedded(imports.get("chart").string()))
        .isEqualTo(
            "import { a } from \"tessera-module:chart/chunks/a.js\";"
                + " import(\"tessera-module:chart/chunks/a.js\"); import 'other';");
    assertThat(embedded(imports.get("tessera-module:chart/chunks/a.js").string()))
        .isEqualTo(
            "import \"chart\"; export const a = new URL("
                + "\"data:application/octet-stream;base64,AQI=\", import.meta.url);");
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "const name = './a.js'; import(name);",
        "import './missing.js';",
        "import '../../outside.js';",
        "fetch(import.meta.url);",
        "new Worker(new URL('./worker.js', import.meta.url));"
      })
  @DisplayName("a module that loads files inline output cannot resolve is reported")
  void reportsUnembeddableModules(String source, @TempDir Path root) throws IOException {
    Files.writeString(root.resolve("main.js"), source);
    Files.writeString(root.resolve("worker.js"), "import './main.js';");
    var module = ScriptModule.directory("chart", root, "main.js");

    assertThat(Diagnostics.rules(() -> inlineImports(module)))
        .containsExactly("unembeddable-module");
    assertThatNoException().isThrownBy(() -> externalPage(chartImport(module)));
  }

  private static PageScript chartImport(ScriptModule module) {
    return PageScript.of("consumer", "import 'chart';").withImports(module);
  }

  private static Json.Node inlineImports(ScriptModule module) {
    var page = RenderedPage.of(PageDocument.of("Home", widget(chartImport(module))));
    return Json.parse(page.element("script[type=importmap]").data()).get("imports");
  }

  private static String embedded(String url) {
    assertThat(url).startsWith("data:text/javascript;charset=utf-8;base64,");
    return new String(
        Base64.getDecoder().decode(url.substring(url.indexOf(',') + 1)), StandardCharsets.UTF_8);
  }

  private static CompiledPage externalPage(PageScript script) {
    return Compiler.forPage()
        .withOutputMode(OutputMode.external("/assets"))
        .compile(PageDocument.of("Home", widget(script)));
  }

  @Test
  @DisplayName("a changed module source is published at a new path")
  void cacheBustsChangedModules() {
    var changed =
        PageScript.of("test-chart", "import { draw } from \"chart\";")
            .withImports(ScriptModule.of("chart", "export function draw() { return 2; }"));

    assertThat(importPath(changed)).isNotEqualTo(importPath(chartScript()));
  }

  @Test
  void preservesRelativeImportsAndVersionsBinaryDependencies(@TempDir Path root)
      throws IOException {
    Files.createDirectories(root.resolve("chunks"));
    Files.writeString(root.resolve("main.mjs"), "import './chunks/lazy.js';");
    Files.writeString(
        root.resolve("chunks/lazy.js"),
        "export default new URL('../image.wasm', import.meta.url);");
    var image = root.resolve("image.wasm");
    Files.write(image, new byte[] {0, -1});
    var script = PageScript.of("consumer", "import 'chart';");
    var first = script.withImports(ScriptModule.directory("chart", root, "main.mjs"));
    Files.write(image, new byte[] {1});
    var second = script.withImports(ScriptModule.directory("chart", root, "main.mjs"));
    var entry = importPath(first);
    assertThat(entry).endsWith("/main.mjs").isNotEqualTo(importPath(second));
    var page = externalPage(first);
    var base = entry.substring(0, entry.lastIndexOf('/') + 1);
    assertThat(page.assets())
        .extracting(asset -> asset.path().value())
        .filteredOn(path -> path.startsWith("/assets/modules/"))
        .containsExactlyInAnyOrder(entry, base + "chunks/lazy.js", base + "image.wasm");
    var wasm =
        page.assets().stream()
            .filter(asset -> asset.path().value().endsWith(".wasm"))
            .findFirst()
            .orElseThrow();
    assertThat(wasm.content()).containsExactly(0, -1);
    assertThat(wasm.contentType()).isEqualTo("application/wasm");
    assertThatIllegalArgumentException()
        .isThrownBy(() -> ScriptModule.directory("chart", root, "../main.mjs"));
  }

  private static String importPath(PageScript script) {
    var page = RenderedPage.of(externalPage(script));
    return Json.parse(page.element("script[type=importmap]").data())
        .get("imports")
        .get("chart")
        .string();
  }

  private static PageScript otherChart() {
    return PageScript.of("other-chart", "import \"chart\";")
        .withImports(ScriptModule.of("chart", "export {};"));
  }

  @Test
  @DisplayName("two sources under one module name on a page are reported where the second is used")
  void reportsConflictingModules() {
    DocumentComponent both =
        context -> {
          context.contributeScript(chartScript());
          context.contributeScript(otherChart());
          return main(p("x"));
        };

    assertThat(Diagnostics.of(() -> Compiler.forPage().compile(PageDocument.of("Home", both))))
        .extracting(Diagnostics.Found::rule, Diagnostics.Found::components)
        .containsExactly(tuple("script-module-conflict", List.of("Component")));
  }

  @Test
  @DisplayName("pages of a site may use different sources under one module name")
  void pagesUseTheirOwnModules() {
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", PageDocument.of("A", widget(chartScript()))),
                    SiteRoute.of("/b", PageDocument.of("B", widget(otherChart())))));

    assertThat(chartSource(site, "/")).isEqualTo(CHART.files().getFirst().textContent());
    assertThat(chartSource(site, "/b")).isEqualTo("export {};");
  }

  private static String chartSource(CompiledSite site, String route) {
    var map = RenderedPage.of(site, route).element("script[type=importmap]").data();
    return site.assets().get(Json.parse(map).get("imports").get("chart").string()).textContent();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "./chart", "/chart", "../chart", "https://cdn.example/x.js", "a b"})
  @DisplayName("a module name must be a bare specifier")
  void rejectsNonBareNames(String name) {
    assertThatIllegalArgumentException().isThrownBy(() -> ScriptModule.of(name, ""));
  }
}
