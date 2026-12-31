package dev.nthings.tessera.showcase.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static org.assertj.core.api.Assertions.assertThat;

import com.microsoft.playwright.Route;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.page.PageDocument;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Published module workers")
class WorkerIT {
  // (module (func (export "add") (param i32 i32) (result i32) local.get 0 local.get 1 i32.add))
  private static final byte[] SUM =
      HexFormat.of()
          .parseHex(
              "0061736d0100000001070160027f7f017f030201000707010361646400000a09010700200020016a0b");

  private static final String OPERAND =
      """
      export {add} from './lib/math.js';
      export const input = {value: 0};
      """;

  static PageDocument sum() {
    var worker =
        ScriptModule.of(
            "sum",
            "/job.js",
            List.of(
                Asset.text(
                    "/job.js",
                    """
                    // A literal </ScRiPt> and <!-- in source must survive inline publication.
                    import * as a from './left.js';
                    import * as b from './right.js';
                    if (a.add !== b.add) throw new Error("Loaded the same Wasm helper twice");
                    self.onmessage = event => {
                      [a.input.value, b.input.value] = event.data;
                      postMessage(a.add(a.input.value, b.input.value));
                    };
                    """),
                Asset.text("/left.js", OPERAND),
                Asset.text("/right.js", OPERAND),
                Asset.text(
                    "/lib/math.js",
                    """
                    const url = new URL('./sum.wasm', import.meta.url);
                    const {instance} = await WebAssembly.instantiateStreaming(fetch(url));
                    export const {add} = instance.exports;
                    """),
                Asset.of("/lib/sum.wasm", SUM)));
    var client =
        PageScript.of(
            "total",
            """
            import {startWorker} from 'tessera:workers';
            const task = startWorker("sum");
            task.worker.onmessage = event => {
              document.querySelector('p').textContent = "Total " + event.data;
              task.terminate();
            };
            await task.ready;
            task.worker.postMessage([2, 3]);
            """);
    DocumentComponent component =
        context -> {
          context.contributeWorker(worker);
          context.contributeScript(client);
          return main(p("Computing"));
        };
    return PageDocument.of("Total", component);
  }

  @BrowserTest
  @DisplayName("two independent operands share one nested Wasm module")
  void calculates(Session session) {
    var page = session.open("/fixtures/worker/");
    assertThat(page.locator("p")).hasText("Total 5");
  }

  @BrowserTest
  @DisplayName("an inline worker uses the generated policy and runs again from an offline file")
  void calculatesOffline(Session session, @TempDir Path root) throws IOException {
    var compiled = Compiler.forPage().compile(sum());
    var page = session.page();
    var url = session.url("/inline-sum/");
    var headers = new HashMap<>(compiled.headers());
    headers.put("Content-Type", "text/html; charset=utf-8");
    page.route(
        url,
        route ->
            route.fulfill(new Route.FulfillOptions().setHeaders(headers).setBody(compiled.html())));
    var requests = new ArrayList<String>();
    session
        .context()
        .onRequest(request -> {
          if (request.url().startsWith("http")) {
            requests.add(request.url());
          }
        });
    page.navigate(url);
    assertThat(page.locator("p")).hasText("Total 5");
    var file = Files.writeString(root.resolve("sum.html"), compiled.html());
    session.context().setOffline(true);
    page.navigate(file.toUri().toString());
    assertThat(page.locator("p")).hasText("Total 5");
    assertThat(requests).containsExactly(url);
  }
}
