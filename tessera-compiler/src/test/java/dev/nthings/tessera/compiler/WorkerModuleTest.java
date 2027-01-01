package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.diagnostic.SourceLocation;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.page.PublishedWorker;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.support.Diagnostics;
import dev.nthings.tessera.support.Json;
import dev.nthings.tessera.support.RenderedPage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Dedicated module workers")
class WorkerModuleTest {
  private static final PageScript START =
      PageScript.of(
              "start",
              """
              import {startWorker} from 'tessera:workers';
              const job = startWorker('sum');
              job.worker.onmessage = event => {
                document.querySelector('p').textContent = event.data;
                job.terminate();
              };
              await job.ready;
              job.worker.postMessage([2, 3]);
              """)
          .withImports(ScriptModule.of("page-only", "export default 1;"));

  private static PageDocument page(ScriptModule... workers) {
    DocumentComponent component =
        context -> {
          for (var worker : workers) {
            context.contributeWorker(worker);
          }
          context.contributeScript(START);
          return main(p("Computing"));
        };
    return PageDocument.of("Sum", component);
  }

  @Test
  @DisplayName(
      "only the reachable tree is published, preserving relative paths and changing URLs with the"
          + " data")
  void publishesWorker(@TempDir Path root) throws IOException {
    Files.createDirectories(root.resolve("lib"));
    Files.writeString(
        root.resolve("job.js"),
        "import {sum} from './lib/index.js'; onmessage=e=>postMessage(sum(e.data));");
    Files.writeString(root.resolve("lib/index.js"), "export {sum} from '../add.js';");
    Files.writeString(
        root.resolve("add.js"),
        "export const sum = xs => xs.reduce((a,b)=>a+b); export const data = new URL('lib/a.wasm',"
            + " import.meta.url);");
    Files.writeString(root.resolve("private.js"), "import 'node:fs';");
    var wasm = root.resolve("lib/a.wasm");
    Files.write(wasm, new byte[] {1, 2});
    var first = ScriptModule.directory("sum", root, "job.js");
    Files.write(wasm, new byte[] {3, 4});
    var second = ScriptModule.directory("sum", root, "job.js");
    var site =
        Compiler.forSite()
            .compile(
                SiteDefinition.of(
                    SiteRoute.of("/", page(first, first)),
                    SiteRoute.of("/other/", page(second)),
                    SiteRoute.of("/plain/", PageDocument.of("Plain", main(p("Plain"))))));
    var home = RenderedPage.of(site, "/");
    var plain = RenderedPage.of(site, "/plain/");
    assertThat(plain.elements("script[type=importmap],script[data-tessera-worker]")).isEmpty();
    var entry = entry(home);
    assertThat(entry).endsWith("/job.js").isNotEqualTo(entry(RenderedPage.of(site, "/other/")));
    var base = entry.substring(0, entry.lastIndexOf('/'));
    assertThat(site.assets())
        .containsKeys(entry, base + "/lib/index.js", base + "/add.js")
        .doesNotContainKey(base + "/private.js");
    assertThat(site.assets().get(base + "/lib/a.wasm").content()).containsExactly(1, 2);
    var imports = Json.parse(home.element("script[type=importmap]").data()).get("imports");
    assertThat(site.assets())
        .containsKeys(imports.get("tessera:workers").string(), imports.get("page-only").string());

    var ids = List.of("sum:lib/a.wasm", "sum:add.js", "sum:lib/index.js", "sum:job.js");
    assertThat(site.pages().values().stream().flatMap(page -> page.workers().stream()))
        .extracting(PublishedWorker::page, PublishedWorker::name, w -> w.resources().keySet())
        .containsExactly(
            tuple("/index.html", "sum", Set.copyOf(ids)),
            tuple("/other/index.html", "sum", Set.copyOf(ids)));
    var published = site.page("/").workers().getFirst();
    assertThat(published.resources())
        .containsEntry("sum:job.js", entry)
        .containsEntry("sum:lib/a.wasm", base + "/lib/a.wasm")
        .doesNotContainEntry(
            "sum:lib/a.wasm",
            site.page("/other").workers().getFirst().resources().get("sum:lib/a.wasm"));
    assertThat(published.bytes())
        .isEqualTo(
            published.resources().values().stream()
                .mapToLong(path -> site.assets().get(path).byteLength())
                .sum());
    assertThat(site.page("/plain/").workers()).isEmpty();
    assertThat(site.sizes().toText())
        .contains("/index.html  sum  " + published.bytes() + " bytes", "sum:job.js  " + entry);
  }

  private static String entry(RenderedPage page) {
    var declarations = page.elements("script[data-tessera-worker=sum]");
    assertThat(declarations).hasSize(1);
    return Json.parse(declarations.getFirst().data()).string();
  }

  @Test
  @DisplayName("two different workers under one name on a page conflict")
  void rejectsConflicts() {
    var document =
        page(ScriptModule.of("sum", "postMessage(1)"), ScriptModule.of("sum", "postMessage(2)"));
    assertThat(Diagnostics.rules(() -> Compiler.forPage().compile(document)))
        .containsExactly("script-module-conflict");
  }

  @Test
  @DisplayName("adding importers never multiplies the inline binary or publishes unrelated sources")
  void embedsSharedPayloadOnce() {
    var binary = new byte[48 * 1024];
    var sources = new ArrayList<Asset>();
    sources.add(Asset.of("/data.bin", binary));
    sources.add(
        Asset.text("/read.js", "export const path = new URL('data.bin', import.meta.url);"));
    sources.add(Asset.text("/draft.js", "import 'not-for-publication';"));
    var entry = new StringBuilder();
    for (var i = 0; i < 32; i++) {
      sources.add(Asset.text("/plot" + i + ".js", "import './read.js';"));
      entry.append("import './plot").append(i).append(".js';");
    }
    sources.add(Asset.text("/job.js", entry + "self.onmessage = () => postMessage('done');"));
    var compiled = Compiler.forPage().compile(page(ScriptModule.of("sum", "/job.js", sources)));
    assertThat(compiled.assets()).isEmpty();
    assertThat(compiled.workers()).isEmpty();
    assertThat(compiled.html())
        .containsOnlyOnce(Base64.getEncoder().encodeToString(binary))
        .doesNotContain("not-for-publication")
        .hasSizeLessThan(binary.length * 2);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "import '../sum.js/.';",
        "import 'page-only';",
        "import '../job.js';",
        "import '../../outside.js';",
        "import './missing.js';",
        "import '/lib.js';",
        "import 'https://example.org/lib.js';",
        "import(name);",
        "import('../sum.js');",
        "fetch(new URL('./missing.wasm', import.meta.url));",
        "import.meta.resolve('./lib.js');",
        "new URL(name, import.meta.url);"
      })
  @DisplayName("invalid nested imports point to the same dependency in both modes")
  void reportsInvalidGraph(String expression) {
    var worker =
        ScriptModule.of(
            "sum",
            "/job.js",
            List.of(
                Asset.text("/job.js", "import './lib/add.js';"),
                Asset.text("/sum.js", "export const add = (a,b)=>a+b;"),
                Asset.text("/lib/add.js", "// worker dependency\n" + expression)));
    var document = page(worker);
    var compiler = Compiler.forPage().withOutputMode(OutputMode.external("/assets"));
    var error = assertThrows(CompilationException.class, () -> compiler.compile(document));
    var inline =
        assertThrows(CompilationException.class, () -> Compiler.forPage().compile(document));
    assertThat(inline.diagnostics()).isEqualTo(error.diagnostics());
    assertThat(error.diagnostics())
        .singleElement()
        .satisfies(issue -> {
          assertThat(issue.rule()).isEqualTo("invalid-worker-module");
          assertThat(issue.location().source())
              .extracting(SourceLocation::file, SourceLocation::line)
              .containsExactly("sum/lib/add.js", 2);
          assertThat(issue.message()).contains("job.js → lib/add.js");
        });
  }
}
