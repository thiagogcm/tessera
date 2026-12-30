package example;

import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.page.PageDocument;
import java.util.List;

public class Workers {
  // For an existing build use ScriptModule.directory("sum", directory, "job.js").
  public static final ScriptModule SUM =
      ScriptModule.of(
          "sum",
          "/job.js",
          List.of(
              Asset.text(
                  "/job.js",
                  """
                  import { sum } from './math.js';
                  self.onmessage = event => postMessage(String(sum(new Uint8Array(event.data))));
                  """),
              Asset.text("/math.js", "export const sum = xs => xs.reduce((a, b) => a + b, 0);")));

  static final PageScript CLIENT =
      PageScript.of(
          "total",
          """
          import { startWorker } from 'tessera:workers';
          const task = startWorker("sum");
          const total = document.querySelector("p");
          task.worker.onmessage = event => {
            total.textContent = "Total " + event.data;
            task.terminate();
          };
          try {
            await task.ready;
            task.worker.postMessage(new Uint8Array([2, 3]).buffer);
          } catch (error) {
            total.textContent = error.message;
          }
          """);

  public static PageDocument page() {
    DocumentComponent component =
        context -> {
          context.contributeWorker(SUM);
          context.contributeScript(CLIENT);
          return Elements.main(p("Computing…"));
        };
    return PageDocument.of("Total", component);
  }

  public static void main(String[] args) {
    var inline = Compiler.forPage().compile(page());
    assert inline.assets().isEmpty();
    var page = Compiler.forPage().withOutputMode(OutputMode.external("/assets")).compile(page());
    page.assets().forEach(asset -> System.out.println(asset.url()));
    assert page.assets().stream().anyMatch(asset -> asset.url().endsWith("/math.js"));
  }
}
