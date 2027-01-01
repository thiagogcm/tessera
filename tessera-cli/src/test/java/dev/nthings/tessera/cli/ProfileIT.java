package dev.nthings.tessera.cli;

import static dev.nthings.tessera.cli.JsonReply.at;
import static dev.nthings.tessera.cli.JsonReply.integer;
import static dev.nthings.tessera.cli.JsonReply.list;
import static dev.nthings.tessera.cli.JsonReply.object;
import static dev.nthings.tessera.cli.JsonReply.text;
import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Browser profiling")
class ProfileIT extends CommandLineSuite {
  public static final class Signal implements SiteProject {
    @Override
    public SiteDefinition definition() {
      var wave =
          ScriptModule.of(
              "wave",
              "/wave.js",
              List.of(
                  Asset.text(
                      "/wave.js",
                      """
                      self.onmessage = ({data}) => {
                        const started = performance.now();
                        const offset = data.index * 150 + data.batch * data.steps;
                        const y = Float32Array.from({length: 150}, (_, i) => 72 + Math.sin((offset + i) / 20) * 60);
                        postMessage({...data, elapsedMs: performance.now() - started, fields: {y}}, [y.buffer]);
                      };
                      """)));
      var chart =
          PageScript.of(
              "chart",
              """
              import {startWorker} from 'tessera:workers';
              const canvas = document.querySelector("canvas");
              const plot = canvas.getContext("2d");
              const lanes = [startWorker('wave'), startWorker('wave')];
              await Promise.all(lanes.map(task => task.ready));
              let batch = 0;
              let remaining;
              function sample() {
                ++batch;
                remaining = lanes.length;
                plot.clearRect(0, 0, canvas.width, canvas.height);
                lanes.forEach(({worker}, index) => worker.postMessage({
                  tessera: 'numeric', group: 1, batch, index, partitions: lanes.length, steps: 2
                }));
              }
              for (const {worker} of lanes) {
                worker.onmessage = ({data}) => {
                  data.fields.y.forEach((value, i) => plot.fillRect(i + 150 * data.index, value, 2, 2));
                  if (--remaining === 0) {
                    canvas.dataset.ready = 'yes';
                    requestAnimationFrame(sample);
                  }
                };
              }
              sample();
              """);
      DocumentComponent page =
          context -> {
            context.contributeWorker(wave);
            context.contributeScript(chart);
            return Elements.main(Elements.h1("Signal"), Elements.canvas().ariaLabel("Amplitude"));
          };
      return SiteDefinition.of(
          SiteRoute.of("/", PageDocument.of("Signal", page)),
          SiteRoute.of("/about", "About", Elements.h1("About")));
    }
  }

  @BothEngines
  @DisplayName("a two-worker chart advances once per batch, with hundreds of writes in one frame")
  void chart(String engine) throws Exception {
    project(Signal.class);
    var id = text(run(0, "build", "--reuse"), "data.snapshot.id");
    var profile =
        run(
            0,
            "profile",
            "/",
            "--snapshot",
            id,
            "--engine",
            engine,
            "--ready",
            "canvas[data-ready]",
            "--warmup",
            "100ms",
            "--duration",
            "1s");
    assertThat(text(profile, "data.snapshot.id")).isEqualTo(id);
    var metrics = object(profile, "data.metrics");
    var batches = integer(metrics, "groups.0.batches.count");
    assertThat(batches).isPositive();
    assertThat(integer(metrics, "groups.0.steps")).isEqualTo(batches * 2);
    assertThat(integer(metrics, "canvasWrites.count"))
        .isBetween(1, integer(metrics, "animation.count") + 1);
    assertThat(integer(metrics, "writesAfterBatch.count")).isBetween(1, batches);
    assertThat(list(metrics, "workers")).hasSize(2);
    for (var worker : list(metrics, "workers")) {
      assertThat(integer(worker, "outputBytes"))
          .isEqualTo(600 * integer(worker, "roundTripMs.count"));
      assertThat(integer(worker, "computeMs.count")).isGreaterThanOrEqualTo(batches);
    }
  }

  @Test
  @DisplayName("an idle route has rendering opportunities and no submitted drawings")
  void staticPage() throws Exception {
    project(Signal.class);
    var report = run(0, "profile", "/about/", "--reuse", "--duration", "500ms", "--warmup", "0ms");
    var metrics = object(report, "data.metrics");
    assertThat(integer(metrics, "animation.count")).isPositive();
    assertThat(integer(metrics, "canvasWrites.count")).isZero();
    assertThat(at(metrics, "canvasWrites.intervalsMs").isJsonNull()).isTrue();
    assertThat(list(metrics, "workers")).isEmpty();
  }
}
