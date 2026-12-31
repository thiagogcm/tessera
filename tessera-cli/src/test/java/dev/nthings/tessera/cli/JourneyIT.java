package dev.nthings.tessera.cli;

import static dev.nthings.tessera.cli.JsonReply.at;
import static dev.nthings.tessera.cli.JsonReply.flag;
import static dev.nthings.tessera.cli.JsonReply.integer;
import static dev.nthings.tessera.cli.JsonReply.list;
import static dev.nthings.tessera.cli.JsonReply.number;
import static dev.nthings.tessera.cli.JsonReply.object;
import static dev.nthings.tessera.cli.JsonReply.strings;
import static dev.nthings.tessera.cli.JsonReply.text;
import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Journeys")
class JourneyIT extends CommandLineSuite {
  public static final class JourneyPage implements SiteProject {
    @Override
    public SiteDefinition definition() {
      DocumentComponent controls =
          context -> {
            context.contributeScript(
                PageScript.of(
                    "controls",
                    """
                    fetch("/lookup?terms=a|b");
                    const main = document.querySelector("main");
                    main.innerHTML = `
                      <div style="height:45px;overflow:auto">
                        <div style="height:100px"></div>
                        <button id="inside" popovertarget="menu" aria-label="Private action">Open</button>
                      </div>
                      <div id="menu" popover>Private menu</div>
                      <input id="query" type="search">
                      <input id="start" type="range" value="20">
                      <input id="end" type="range" value="80">
                      <div style="height:500px"></div>
                      <img alt="Private image" src="data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg'
                         width='40' height='20'/%3E">
                      <a href="https://example.org/private" aria-current="Private state">Private text</a>
                    `;
                    """));
            return Elements.main(Elements.h1("Loading"));
          };
      return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Journey", controls)));
    }
  }

  private String journeyPage() throws Exception {
    project(JourneyPage.class);
    return text(run(0, "prepare", "--reuse"), "data.snapshot.id");
  }

  @BothEngines
  @DisplayName(
      "a clipped target differs from one below the viewport, and only reveal scrolls to them")
  void revealsOnRequest(String engine) throws Exception {
    var id = journeyPage();
    var plan =
        """
        {"width":568,"height":260,"density":2,"steps":[
          {"action":"measure","selector":"#inside"},
          {"action":"measure","selector":"img"},
          {"action":"reveal","selector":"#inside"},
          {"action":"waitState","selector":"#inside","state":"inViewport","value":"true"},
          {"action":"measure","selector":"#inside"},
          {"action":"focus","selector":"#inside"},
          {"action":"press","key":"Enter"},
          {"action":"waitState","selector":"#menu","state":"open","value":"true"},
          {"action":"press","key":"Escape"},
          {"action":"waitState","selector":"#menu","state":"open","value":"false"},
          {"action":"preferences","scheme":"dark"},
          {"action":"waitAccessible","selector":"#inside","role":"button","name":"Private action"},
          {"action":"waitState","selector":"#inside","state":"focused","value":"true"},
          {"action":"reveal","selector":"img"},
          {"action":"waitDecoded","selector":"img"},
          {"action":"measure","selector":"a"},
          {"action":"waitState","selector":"main > div:first-child","state":"scrolled","value":"true"}
        ]}
        """;
    var shots = directory.resolve("screenshots");
    var response =
        journey(0, id, "/", plan, "--engine", engine, "--run", "--screenshots", shots.toString());
    assertThat(response.toString()).doesNotContain("Private", "example.org", "data:image", "iVBOR");
    var data = object(response, "data");
    var steps = list(data, "steps");
    var clipped = measurement(steps, 1);
    assertThat(flag(clipped, "intersectsViewport")).isTrue();
    assertThat(flag(clipped, "clipped")).isTrue();
    assertThat(flag(clipped, "inViewport")).isFalse();
    assertThat(containerY(clipped)).isZero();
    var below = measurement(steps, 2);
    assertThat(flag(below, "intersectsViewport")).isFalse();
    assertThat(number(below, "bounds.height")).isPositive();
    assertThat(number(below, "scroll.page.y")).isZero();
    var shown = measurement(steps, 5);
    assertThat(flag(shown, "inViewport")).isTrue();
    assertThat(flag(shown, "clipped")).isFalse();
    assertThat(containerY(shown)).isPositive();
    assertThat(flag(measurement(steps, 12), "accessible")).isTrue();
    assertThat(flag(measurement(steps, 15), "decoded")).isTrue();
    var last = measurement(steps, 16);
    assertThat(flag(last, "inViewport")).isTrue();
    assertThat(number(last, "scroll.page.y")).isPositive();
    assertThat(text(data, "engine")).isEqualTo(engine);
    assertThat(text(data, "engineVersion")).isNotBlank();
    assertThat(text(data, "snapshot.id")).isEqualTo(id);
    assertThat(integer(data, "width")).isEqualTo(568);
    assertThat(integer(data, "height")).isEqualTo(260);
    assertThat(number(data, "density")).isEqualTo(2);
    assertThat(integer(steps, "15.step")).isEqualTo(16);
    assertThat(text(steps, "15.preferences.scheme")).isEqualTo("dark");
    assertThat(shots.resolve(text(last, "screenshot"))).isNotEmptyFile();
  }

  @Test
  @DisplayName("the name of a descendant is not the name of the target")
  void namesTheTargetItself() throws Exception {
    var id = journeyPage();
    var plan =
        """
        {"timeoutMs":1000,"steps":[
          {"action":"waitAccessible","selector":"main > div:first-child","role":"button","name":"Private action"}
        ]}
        """;
    var response = journey(4, id, "/", plan, "--run");
    assertThat(response.toString()).doesNotContain("Private", "example.org", "data:image");
    assertThat(text(response, "error.message")).contains("waitAccessible");
  }

  @BothEngines
  @DisplayName("a comparison finds a lost selection while the value and focus still match")
  void findsALostSelection(String engine) throws Exception {
    var id = journeyPage();
    var plan =
        """
        {"steps":[
          {"action":"fill","selector":"#query","value":"Private query"},
          {"action":"press","key":"Home"},
          {"action":"press","key":"Shift+End"},
          {"action":"checkpoint","name":"privateName","selector":"#query",
              "properties":["focused","value","selection"]},
          {"action":"checkpoint","name":"left","selector":"#start","properties":["value"]},
          {"action":"checkpoint","name":"right","selector":"#end","properties":["value"]},
          {"action":"preferences","scheme":"dark"},
          {"action":"compare","name":"left"},
          {"action":"compare","name":"right"},
          {"action":"compare","name":"privateName"},
          {"action":"press","key":"ArrowRight"},
          {"action":"compare","name":"privateName"},
          {"action":"reload"}
        ]}
        """;
    var response = journey(4, id, "/", plan, "--engine", engine, "--run");
    assertThat(response.toString())
        .doesNotContain("Private", "privateName", "#query", "example.org");
    var steps = list(response, "data.steps");
    assertThat(steps.size()).isEqualTo(12);
    assertThat(flag(measurement(steps, 8), "equal.value")).isTrue();
    assertThat(flag(measurement(steps, 9), "equal.value")).isTrue();
    assertThat(flag(measurement(steps, 10), "equal.selection")).isTrue();
    var lost = measurement(steps, 12);
    assertThat(integer(lost, "checkpointStep")).isEqualTo(4);
    var equal = object(lost, "equal");
    assertThat(flag(equal, "focused")).isTrue();
    assertThat(flag(equal, "value")).isTrue();
    assertThat(flag(equal, "selection")).isFalse();
    var error = object(response, "error");
    assertThat(text(error, "message")).contains("step 12", "checkpoint step 4", "selection");
    var next = list(error, "next.0");
    assertThat(next.toString()).doesNotContain("--run", "--screenshots");
    var reviewed = object(follow(next), "data");
    assertThat(list(reviewed, "steps").size()).isZero();
    assertThat(text(reviewed, "snapshot.id")).isEqualTo(id);
  }

  @Test
  @DisplayName("a panel scrolls apart from the page")
  void separatesPanelAndPageScroll() throws Exception {
    var id = journeyPage();
    var plan =
        """
        {"steps":[
          {"action":"checkpoint","name":"place","selector":"main > div:first-child",
              "properties":["scroll","pageScroll"]},
          {"action":"reveal","selector":"#inside"},
          {"action":"compare","name":"place"}
        ]}
        """;
    var result = journey(4, id, "/", plan, "--run");
    var steps = list(result, "data.steps");
    var equal = object(measurement(steps, 3), "equal");
    assertThat(flag(equal, "scroll")).isFalse();
    assertThat(flag(equal, "pageScroll")).isTrue();
  }

  @Test
  @DisplayName("a comparison spans a reload")
  void comparesAcrossReloads() throws Exception {
    var id = journeyPage();
    var plan =
        """
        {"steps":[
          {"action":"focus","selector":"#start"},
          {"action":"press","key":"ArrowRight"},
          {"action":"checkpoint","name":"start","selector":"#start","properties":["value","focused"]},
          {"action":"reload"},
          {"action":"focus","selector":"#end"},
          {"action":"compare","name":"start"}
        ]}
        """;
    var result = journey(4, id, "/", plan, "--run");
    var equal = object(measurement(list(result, "data.steps"), 6), "equal");
    assertThat(flag(equal, "value")).isFalse();
    assertThat(flag(equal, "focused")).isFalse();
  }

  /// Runs `plan` on a page of snapshot `id`.
  private JsonObject journey(int exit, String id, String route, String plan, String... options)
      throws Exception {
    var file = Files.writeString(directory.resolve("tour.json"), plan);
    var command =
        new ArrayList<>(List.of("journey", route, "--snapshot", id, "--plan", file.toString()));
    command.addAll(List.of(options));
    return run(exit, command.toArray(String[]::new));
  }

  private static JsonObject measurement(JsonArray steps, int step) {
    return steps.get(step - 1).getAsJsonObject().getAsJsonObject("measurement");
  }

  private static double containerY(JsonObject measurement) {
    return number(measurement, "scroll.containers.0.y");
  }

  @Test
  @DisplayName("a failed plan is corrected against the same snapshot without running its actions")
  void correctsAPlan() throws Exception {
    var reference = object(run(0, "api", "journey"), "data");
    var plan = object(reference, "example");
    project(Home.class);
    var snapshot = object(run(0, "prepare", "--reuse"), "data.snapshot");
    var id = text(snapshot, "id");
    var target = object(plan, "steps.1");
    target.addProperty("selector", "h1, h2");
    var failed = journey(4, id, "/", plan.toString(), "--engine", "firefox", "--run");
    var error = object(failed, "error");
    assertThat(text(error, "message")).contains("step 2", "matched 2");
    var next = list(error, "next.0");
    var reviewed = object(follow(next), "data");
    assertThat(list(reviewed, "steps").size()).isZero();
    assertThat(object(reviewed, "snapshot")).isEqualTo(snapshot);
    assertThat(text(reviewed, "engine")).isEqualTo("firefox");
    target.addProperty("selector", "a");
    Files.writeString(directory.resolve("tour.json"), plan.toString());
    var command = new ArrayList<>(strings(next));
    command.add("--run");
    var result = object(invoke(0, command), "data");
    assertThat(text(result, "steps.1.measurement.control.tag")).isEqualTo("a");
    assertThat(result.toString()).doesNotContain("example.org", "Private");
  }

  public static final class Home implements SiteProject {
    @Override
    public SiteDefinition definition() {
      var page =
          Elements.main(
              Elements.h1("Home"), Elements.h2(Elements.a("https://example.org/", "Private")));
      return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Home", page)));
    }
  }

  public static final class Search implements SiteProject {
    @Override
    public SiteDefinition definition() {
      var launcher =
          """
          globalThis.GraalVM = {
            Config: class {},
            async run(args, config) {
              await WebAssembly.instantiate(config.tesseraWasmBytes);
              const index = await fetch("/private/words%20list.txt");
              document.querySelector("output").textContent = await index.text();
            }
          };
          """;
      var bundle =
          new WasmBundle(
                  "search",
                  launcher.getBytes(StandardCharsets.UTF_8),
                  new byte[] {0, 'a', 's', 'm', 1, 0, 0, 0})
              .withDependency("index", Asset.text("/private/words list.txt", "ready"));
      var host =
          Documents.wasmMount(
              "find", "search", bundle, WasmActivation.PRESS, Documents.wasmStart("Search"));
      return SiteDefinition.of(
          SiteRoute.of("/", PageDocument.of("Home", Elements.h1("Home"))),
          SiteRoute.of(
              "/search", PageDocument.of("Search", Documents.fragment(host, Elements.output()))));
    }
  }

  @BothEngines
  @DisplayName("a simulated failure and its retry are both recorded")
  void retriesAFailedResource(String engine) throws Exception {
    project(Search.class);
    var id = text(run(0, "build", "--reuse"), "data.snapshot.id");
    var plan =
        """
        {"steps":[
          {"action":"failOnce","resource":"search.image","status":503},
          {"action":"activate","selector":"button"},
          {"action":"waitRequest","resource":"search.image","status":503},
          {"action":"activate","selector":"button:text-is('Retry')"},
          {"action":"waitRequest","resource":"search.image","status":200},
          {"action":"waitRequest","resource":"search.index","status":200},
          {"action":"waitText","selector":"output","text":"ready"}]}
        """;
    var rejected = journey(2, id, "/", plan);
    assertThat(text(rejected, "error.message")).contains("step 1");
    var report = object(journey(0, id, "/search/", plan, "--engine", engine, "--run"), "data");
    assertThat(report.toString()).doesNotContain("/private/", "/wasm/", "words", "ready");
    var images =
        list(report, "network").asList().stream()
            .map(JsonElement::getAsJsonObject)
            .filter(event ->
                list(event, "resources").asList().stream()
                    .anyMatch(name -> name.getAsString().equals("search.image")))
            .toList();
    assertThat(images).extracting(event -> integer(event, "status")).containsExactly(503, 200);
    var failure = images.getFirst();
    assertThat(flag(failure, "simulated")).isTrue();
    assertThat(integer(failure, "publishedBytes")).isEqualTo(8);
    assertThat(at(failure, "encodedBodyBytes").isJsonNull()).isTrue();
    assertThat(integer(failure, "startedStep")).isBetween(2, 3);
    assertThat(integer(failure, "completedStep")).isBetween(integer(failure, "startedStep"), 3);
    assertThat(images.getLast().get("encodedBodyBytes").getAsInt()).isEqualTo(8);
  }

  public static final class Total implements SiteProject {
    // (module (func (export "add") (param i32 i32) (result i32) local.get 0 local.get 1 i32.add))
    private static final String ADD =
        "0061736d0100000001070160027f7f017f030201000707010361646400000a09010700200020016a0b";

    @Override
    public SiteDefinition definition() {
      var worker =
          ScriptModule.of(
              "sum",
              "/job.js",
              List.of(
                  Asset.text(
                      "/job.js",
                      """
                      const url = new URL('./lib/add.wasm', import.meta.url);
                      const {instance} = await WebAssembly.instantiateStreaming(fetch(url));
                      self.onmessage = event => postMessage(instance.exports.add(...event.data));
                      """),
                  Asset.of("/lib/add.wasm", HexFormat.of().parseHex(ADD))));
      var client =
          PageScript.of(
              "total",
              """
              import {startWorker} from 'tessera:workers';
              const output = document.querySelector('output');
              document.querySelector('button').onclick = async () => {
                const task = startWorker('sum');
                task.worker.onmessage = event => { output.textContent = 'Total ' + event.data; };
                try {
                  await task.ready;
                  task.worker.postMessage([2, 3]);
                } catch {
                  output.textContent = 'Try again';
                }
              };
              """);
      DocumentComponent page =
          context -> {
            context.contributeWorker(worker);
            context.contributeScript(client);
            return Elements.main(Elements.button("Add"), Elements.output());
          };
      return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Total", page)));
    }
  }

  @BothEngines
  @DisplayName("a file of a worker fails once under its name and the page recovers")
  void retriesAFileOfAWorker(String engine) throws Exception {
    project(Total.class);
    var built = object(run(0, "build", "--reuse", "--sizes"), "data");
    var plan =
        """
        {"steps":[
          {"action":"failOnce","resource":"sum:lib/add.wasm","status":503},
          {"action":"activate","selector":"button"},
          {"action":"waitText","selector":"output","text":"Try again"},
          {"action":"activate","selector":"button"},
          {"action":"waitRequest","resource":"sum:lib/add.wasm","status":200},
          {"action":"waitText","selector":"output","text":"Total 5"}]}
        """;
    var id = text(built, "snapshot.id");
    var report = object(journey(0, id, "/", plan, "--engine", engine, "--run"), "data");
    assertThat(strings(list(report, "resources"))).contains("sum:job.js", "sum:lib/add.wasm");
    assertThat(object(built, "sizes.workers.0.resources").keySet())
        .containsExactlyInAnyOrder("sum:job.js", "sum:lib/add.wasm");
    assertThat(list(report, "network").asList())
        .filteredOn(event -> strings(list(event, "resources")).contains("sum:lib/add.wasm"))
        .extracting(event -> integer(event, "status"))
        .containsExactly(503, 200);
  }

  public static final class Brush implements SiteProject {
    @Override
    public SiteDefinition definition() {
      var script =
          PageScript.of(
              "brush",
              """
              const main = document.querySelector('main');
              main.innerHTML = `
                <div id="surface" style="touch-action:none;height:200px"><b>From</b>
                  <i style="position:absolute;right:20px">To</i></div>
                <p style="height:900px"><u>Up</u>
                  <s style="position:relative;top:300px">Down</s></p>
                <output>Idle</output>`;
              const surface = main.firstElementChild;
              const output = main.querySelector('output');
              let active = null;
              let commits = 0;
              surface.onpointerdown = event => {
                active = event.pointerId;
                surface.setPointerCapture(active);
              };
              surface.onpointermove = event => {
                if (event.pointerId === active) output.textContent = 'Preview ' + event.pointerType;
              };
              surface.onpointerup = event => {
                if (event.pointerId !== active) return;
                active = null;
                output.textContent = 'Committed ' + ++commits + ' at ' + innerWidth;
              };
              surface.onpointercancel = () => { active = null; output.textContent = 'Cleared'; };
              main.querySelector('p').onpointercancel = () => { output.textContent = 'Scrolled'; };
              """);
      DocumentComponent page =
          context -> {
            context.contributeScript(script);
            return Elements.main(Elements.h1("Loading"));
          };
      return SiteDefinition.of(SiteRoute.of("/", PageDocument.of("Brush", page)));
    }
  }

  @Test
  @DisplayName("a touch survives a rotation until it is cancelled or released")
  void rotatesDuringATouch() throws Exception {
    project(Brush.class);
    var id = text(run(0, "prepare", "--reuse"), "data.snapshot.id");
    var plan =
        """
        {"width":390,"height":844,"steps":[
          {"action":"pointerDown","selector":"b","pointer":"touch"},
          {"action":"pointerMove","selector":"i"},
          {"action":"waitText","selector":"output","text":"Preview touch"},
          {"action":"viewport","width":844,"height":390},
          {"action":"pointerCancel"},
          {"action":"waitText","selector":"output","text":"Cleared"},
          {"action":"pointerDown","selector":"b","pointer":"touch"},
          {"action":"viewport","width":390,"height":844},
          {"action":"pointerMove","selector":"i"},
          {"action":"pointerUp"},
          {"action":"waitText","selector":"output","text":"Committed 1 at 390"},
          {"action":"pointerDown","selector":"s","pointer":"touch"},
          {"action":"pointerMove","selector":"u"},
          {"action":"waitText","selector":"output","text":"Scrolled"}
        ]}
        """;
    var refused = journey(2, id, "/", plan, "--engine", "firefox");
    assertThat(text(refused, "error.message")).contains("chromium");

    var data = object(journey(0, id, "/", plan, "--run"), "data");
    var steps = list(data, "steps");
    assertThat(integer(data, "width")).isEqualTo(390);
    assertThat(integer(steps, "2.viewport.width")).isEqualTo(390);
    assertThat(integer(steps, "3.viewport.width")).isEqualTo(844);
    assertThat(text(measurement(steps, 1), "pointer")).isEqualTo("touch");
  }

  @BothEngines
  @DisplayName("a mouse stays pressed while the viewport changes and releases once")
  void resizesDuringADrag(String engine) throws Exception {
    project(Brush.class);
    var id = text(run(0, "prepare", "--reuse"), "data.snapshot.id");
    var plan =
        """
        {"width":390,"height":844,"steps":[
          {"action":"pointerDown","selector":"b","pointer":"mouse"},
          {"action":"pointerMove","selector":"i"},
          {"action":"waitText","selector":"output","text":"Preview mouse"},
          {"action":"viewport","width":844,"height":390},
          {"action":"pointerUp"},
          {"action":"waitText","selector":"output","text":"Committed 1 at 844"},
          {"action":"pointerDown","selector":"b","pointer":"mouse"},
          {"action":"pointerMove","selector":"output"}
        ]}
        """;
    var failed = journey(4, id, "/", plan, "--engine", engine, "--run");
    assertThat(text(failed, "error.message")).contains("step 8", "844x390", "visible target");
  }

  @Test
  @DisplayName("a journey that times out keeps the transfers it measured")
  void keepsMeasuredTransfers() throws Exception {
    project(Search.class);
    var id = text(run(0, "prepare", "--reuse"), "data.snapshot.id");
    var plan =
        """
        {"timeoutMs":1000,"steps":[
          {"action":"activate","selector":"button"},
          {"action":"waitRequest","resource":"search.image","status":200},
          {"action":"waitText","selector":"output","text":"never"}]}
        """;
    var report = journey(4, id, "/search/", plan, "--run");
    assertThat(text(report, "error.message")).contains("waitText");
    assertThat(list(report, "data.network").asList())
        .filteredOn(event -> text(event, "type").equals("wasm"))
        .singleElement()
        .satisfies(image ->
            assertThat(at(image, "encodedBodyBytes")).isEqualTo(at(image, "publishedBytes")));
  }

  /// A copy of the packaged CLI as its small ZIP holds it.
  private static Path withoutBrowserTools(Path full, Path copy) throws IOException {
    for (var folder : List.of("bin", "lib", "examples")) {
      try (var files = Files.walk(full.resolve(folder))) {
        for (var file : files.filter(Files::isRegularFile).toList()) {
          var target = copy.resolve(full.relativize(file));
          Files.createDirectories(target.getParent());
          Files.copy(file, target, StandardCopyOption.COPY_ATTRIBUTES);
        }
      }
    }
    return copy;
  }

  @Test
  @DisplayName("a plan is checked without the browser tools, and only running it asks for them")
  void validatesWithoutBrowserTools() throws Exception {
    var id = journeyPage();
    installation = withoutBrowserTools(installation, directory.resolve("small"));
    var plan =
        """
        {"steps":[{"action":"waitAccessible","selector":"main","role":"main","name":"Page"}]}
        """;

    var checked = object(journey(0, id, "/", plan), "data");
    assertThat(strings(list(checked, "actions"))).containsExactly("waitAccessible");
    var invalid = journey(2, id, "/", plan.replace("\"main\",\"name", "\"mian\",\"name"));
    assertThat(text(invalid, "error.message")).contains("step 1", "Unknown role");
    var refused = journey(4, id, "/", plan, "--run");
    assertThat(text(refused, "error.code")).isEqualTo("browser.tools");
  }

  @Test
  @DisplayName("a journey without its browser suggests the installation")
  void suggestsTheInstallation() throws Exception {
    var id = journeyPage();
    environment.put("PLAYWRIGHT_BROWSERS_PATH", directory.resolve("browsers").toString());
    var plan =
        """
        {"steps":[{"action":"measure","selector":"main"}]}
        """;
    var error = object(journey(4, id, "/", plan, "--run"), "error");
    assertThat(text(error, "code")).isEqualTo("browser.missing");
    assertThat(list(error, "next").toString()).contains("install", "chromium");
  }

  @Test
  @DisplayName("a plan with an address outside the site is refused before its first action")
  void refusesAnOffSiteFailure() throws Exception {
    project(Home.class);
    var id = text(run(0, "prepare", "--reuse"), "data.snapshot.id");
    var plan =
        """
        {"steps":[{"action":"activate","selector":"a"},
          {"action":"failOnce","path":"//example.org/private","status":503}]}
        """;
    var rejected = journey(2, id, "/", plan, "--run");
    assertThat(text(rejected, "error.message")).contains("step 2").doesNotContain("private");
  }
}
