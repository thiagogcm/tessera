package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatIllegalArgumentException;
import static dev.nthings.tessera.support.HtmlAssertions.assertThatNoException;
import static dev.nthings.tessera.support.HtmlAssertions.tuple;
import static dev.nthings.tessera.support.SiteFixtures.widget;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Json;
import dev.nthings.tessera.support.RenderedPage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Vendored script modules")
class ScriptModuleTest {

  private static final ScriptModule CHART =
      ScriptModule.of("chart", "export function draw() { return 1; }");
  private static final ScriptModule DATES =
      ScriptModule.of("@acme/dates", "export const today = () => new Date();");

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
    var imports = imports(home);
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
    var imports = imports(RenderedPage.of(compiled));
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
            "import { a } from \"tessera-module:chart:/chunks/a.js\";"
                + " import(\"tessera-module:chart:/chunks/a.js\"); import 'other';");
    assertThat(embedded(imports.get("tessera-module:chart:/chunks/a.js").string()))
        .isEqualTo(
            "import \"chart\"; export const a = new URL("
                + "\"data:application/octet-stream;base64,AQI=\", import.meta.url);");
  }

  @Test
  @DisplayName("files of two embedded modules never share a name")
  void separatesEmbeddedModules() {
    var lib =
        ScriptModule.of(
            "lib",
            "/index.js",
            List.of(Asset.text("/index.js", "import './sub/c.js'"), Asset.text("/sub/c.js", "1")));
    var sub =
        ScriptModule.of(
            "lib/sub",
            "/index.js",
            List.of(Asset.text("/index.js", "import './c.js'"), Asset.text("/c.js", "2")));
    var script = PageScript.of("both", "import 'lib'; import 'lib/sub';").withImports(lib, sub);
    var map =
        RenderedPage.of(PageDocument.of("Home", widget(script)))
            .element("script[type=importmap]")
            .data();

    var names = Pattern.compile("\"([^\"]+)\":\"data:").matcher(map).results().toList();
    assertThat(names).extracting(name -> name.group(1)).hasSize(4).doesNotHaveDuplicates();
  }

  @Test
  @DisplayName(
      "an embedded module finds an escaped file name and keeps a data URL with line breaks")
  void resolvesFileUrls() {
    var data = "new URL(`data:image/svg+xml,<svg>\n</svg>`, import.meta.url);";
    var module =
        ScriptModule.of(
            "chart",
            "/index.js",
            List.of(
                Asset.text("/index.js", data + "new URL('./a%20%2B+b.txt', import.meta.url);"),
                Asset.text("/a ++b.txt", "text")));

    assertThat(embedded(inlineImports(module).get("chart").string()))
        .isEqualTo(
            data + "new URL(\"data:text/plain;charset=utf-8;base64,dGV4dA==\", import.meta.url);");
  }

  @Test
  @DisplayName("the import map encodes the URL of a published module")
  void encodesPublishedUrl() {
    var module =
        ScriptModule.of("chart", "/a%20b.js", List.of(Asset.text("/a%20b.js", "export {};")));
    var page = externalPage(chartImport(module));

    var url = importPath(chartImport(module));
    assertThat(url).endsWith("/a%2520b.js");
    assertThat(page.assets()).extracting(Asset::url).contains(url);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      quoteCharacter = '~',
      value = {
        "import(name) | 3 | literal",
        "new URL(path(file), import.meta.url) | 3 | literal",
        "import './missing.js' | 10 | /missing.js",
        "import '../../outside.js' | 10 | inside",
        "const u = import.meta.url | 13 | base",
        "const u = import.meta?.url | 13 | base",
        "import.meta['resolve']('./sum.js') | 3 | directly",
        "import './sum.js/.' | 10 | /sum.js/",
        "if (!window) import.meta.resolve('./sum.js') | 16 | directly"
      })
  @DisplayName("inline errors identify unsupported expressions without evaluating branches")
  void reportsUnembeddableModules(String expression, int column, String remedy, @TempDir Path root)
      throws IOException {
    Files.writeString(root.resolve("main.js"), "// import './ignored.js'\r\n  " + expression + ";");
    Files.writeString(root.resolve("sum.js"), "export default 5;");
    var module = ScriptModule.directory("chart", root, "main.js");
    var error = assertThrows(CompilationException.class, () -> inlineImports(module));
    assertThat(error.diagnostics())
        .singleElement()
        .satisfies(issue -> {
          assertThat(issue.rule()).isEqualTo("unembeddable-module");
          assertThat(issue.location().source())
              .isEqualTo(SourceLocation.diagnostic("chart/main.js", 2, column));
          assertThat(issue.message()).contains(expression.substring(column - 3));
          assertThat(issue.fix()).contains(remedy).doesNotContain("external");
        });
    assertThatNoException().isThrownBy(() -> externalPage(chartImport(module)));
  }

  @Test
  @DisplayName("a script named only by URL reports its own imports and missing files separately")
  void diagnosesNestedUrl(@TempDir Path root) throws IOException {
    Files.createDirectories(root.resolve("lib"));
    Files.writeString(root.resolve("main.js"), "import './lib/a.js'; import './lib/b.js';");
    var url = "export default new URL('../job.js', import.meta.url);";
    Files.writeString(root.resolve("lib/a.js"), url);
    Files.writeString(root.resolve("lib/b.js"), url);
    Files.writeString(
        root.resolve("job.js"),
        "// standalone\rimport {sum} from './sum.js';\nfetch(new URL('./missing.wasm',import.meta.url));");
    Files.writeString(root.resolve("sum.js"), "export const sum = (a, b) => a + b;");
    var module = ScriptModule.directory("chart", root, "main.js");
    var error = assertThrows(CompilationException.class, () -> inlineImports(module));
    assertThat(error.diagnostics()).hasSize(2);
    var standalone = error.diagnostics().getFirst();
    assertThat(standalone.location().source())
        .isEqualTo(SourceLocation.diagnostic("chart/job.js", 2, 19));
    assertThat(standalone.message())
        .contains("loaded by URL", "'./sum.js'", "main.js → lib/a.js → job.js → sum.js")
        .doesNotContain("worker");
    assertThat(standalone.fix()).contains("external").doesNotContain("literal");
    var missing = error.diagnostics().getLast();
    assertThat(missing.location().source())
        .isEqualTo(SourceLocation.diagnostic("chart/job.js", 3, 15));
    assertThat(missing.message()).contains("main.js → lib/a.js → job.js → missing.wasm");
    assertThat(missing.fix()).contains("missing.wasm").doesNotContain("external");
  }

  @Test
  @DisplayName("large computed imports have bounded excerpts")
  void limitsComputedImport() {
    var module = ScriptModule.of("chart", "import(select(" + "option,".repeat(2_000) + "last));");
    var error = assertThrows(CompilationException.class, () -> inlineImports(module));
    assertThat(error.getMessage())
        .contains("import(select(")
        .doesNotContain("last")
        .hasSizeLessThan(600);
  }

  private static PageScript chartImport(ScriptModule module) {
    return PageScript.of("consumer", "import 'chart';").withImports(module);
  }

  private static Json.Node inlineImports(ScriptModule module) {
    return imports(RenderedPage.of(PageDocument.of("Home", widget(chartImport(module)))));
  }

  private static Json.Node imports(RenderedPage page) {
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
  @DisplayName("a module directory keeps its relative paths, and any changed file gets a new path")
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
    return imports(RenderedPage.of(externalPage(script))).get("chart").string();
  }

  private static PageScript otherChart() {
    return PageScript.of("other-chart", "import \"chart\";")
        .withImports(ScriptModule.of("chart", "export {};"));
  }

  @Test
  @DisplayName("two sources under one module name on a page are reported where the second is used")
  void reportsConflictingModules() {
    var page = PageDocument.of("Home", widget(chartScript(), otherChart()));

    assertThat(Diagnostics.of(() -> Compiler.forPage().compile(page)))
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
    var path = imports(RenderedPage.of(site, route)).get("chart").string();
    return site.assets().get(path).textContent();
  }

  @ParameterizedTest
  @ValueSource(strings = {"", "./chart", "/chart", "../chart", "https://cdn.example/x.js", "a b"})
  @DisplayName("a module name must be a bare specifier")
  void rejectsNonBareNames(String name) {
    assertThatIllegalArgumentException().isThrownBy(() -> ScriptModule.of(name, ""));
  }
}
