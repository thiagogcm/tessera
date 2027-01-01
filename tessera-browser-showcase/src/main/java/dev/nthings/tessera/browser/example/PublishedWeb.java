package dev.nthings.tessera.browser.example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.core.BuiltinCommand;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.PopoverMode;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmActivation;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.page.CompiledPage;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.webimage.GraalWebImage;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/// Publishes the showcase with the public document API: the home and guide pages, plus one page per
/// feature that mounts only that feature's views from the two Web Image entries the build produces,
/// and the greeting, bytes, sound and image those views request. The browser suite serves exactly
/// these files, and [#embedded(Path, boolean)], one page that needs no other file.
public final class PublishedWeb implements SiteProject {
  private static final String MARK =
      """
      <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 2 2" fill="#2563eb">
        <path d="M0 0h1v1H0zM1 1h1v1H1z"/>
      </svg>
      """;

  @Override
  public SiteDefinition definition() {
    var build = Path.of("tessera-browser-showcase", "target");
    return definition(Boolean.getBoolean("tessera.sources") ? build.resolve("inspection") : build);
  }

  @Override
  public Compiler compiler() {
    return compiler("/assets/demo");
  }

  private static Compiler compiler(String assetBase) {
    return Compiler.forSite().withOutputMode(OutputMode.external(assetBase));
  }

  public static void main(String[] args) {
    var build = Path.of(args[0]);
    SiteWriter.writeToDirectory(
        compile(build, "/assets/demo", Boolean.parseBoolean(args[1])),
        build.resolve("published-web"));
  }

  /// Compiles the site from the entries built in `build`, publishing bundle files under
  /// `assetBase`.
  public static CompiledSite compile(Path build, String assetBase, boolean sources) {
    return compiler(assetBase).withSources(sources).compile(definition(build));
  }

  /// Compiles the same site to be published at `baseUrl`, which can have a path.
  public static CompiledSite compile(Path build, URI baseUrl, boolean sources) {
    return compiler("/assets/demo")
        .withSources(sources)
        .compile(definition(build).withBaseUrl(baseUrl));
  }

  private static SiteDefinition definition(Path build) {
    var demo = image(build, "tessera-demo");
    var second = image(build, "tessera-second");
    var rates = image(build, "rates").worker();
    DocumentComponent savings =
        context -> {
          context.contributeWorker(rates);
          return mount("savings", demo, p("Loading projections."));
        };
    var about = p("The application runs locally.").popover(PopoverMode.AUTO);
    var counter = mount("counter", second, p().text("Counter is unavailable."));
    return SiteDefinition.of(
            page(
                "/",
                "Published Web Images",
                mount("app", demo, a("/guide/", "Open the static guide")),
                mount(
                    "notes",
                    demo,
                    Field.of("Fallback notes", Forms.input("notes", InputType.TEXT))),
                counter),
            page("/guide", "Static guide", a("/", "Return to the static home"), counter),
            page(
                "/forms",
                "Forms",
                mount("forms", demo, p("The profile form is loading.")),
                mount("defaults", demo, p("The defaults form is loading.")),
                mount("shipping", demo, p("Shipping is loading."))),
            page("/forms/static", "Static forms", Documents.still(new DefaultsDemo().form())),
            page("/lists", "Lists", mount("lists", demo, p("Loading."))),
            page("/lists/static", "Static lists", KeyedListDemo.content()),
            page("/tables", "Service health", mount("tables", demo, new TableDemo().report())),
            page("/tables/static", "Service health", Documents.still(new TableDemo().report())),
            page(
                "/tables/explore",
                "Service explorer",
                Documents.wasmMount(
                    "tables", "tables", demo, WasmActivation.PRESS, new TableDemo().explorer()),
                a("/tables/static/", "Read the static report")),
            page("/tabs", "Tabs", mount("tabs", demo, p("Loading."))),
            page("/tabs/static", "Static tabs", TabsDemo.mailboxes(TabsDemo.MAILBOXES)),
            page("/dialogs", "Dialogs", mount("dialogs", demo, p("Loading."))),
            page("/compose", "Composition", mount("compose", demo, p("Loading."))),
            page("/search", "Search", mount("search", demo, p("Loading."))),
            page(
                "/waterfall",
                "Checkout trace",
                mount("waterfall", demo, WaterfallDemo.fallback("waterfall"))),
            page(
                "/waterfall/compare",
                "Compare ranges",
                Documents.wasmMount("first", "waterfall", demo, WaterfallDemo.fallback("first")),
                Documents.wasmMount("second", "waterfall", demo, WaterfallDemo.fallback("second"))),
            page("/waterfall/static", "Checkout trace", WaterfallDemo.fallback("waterfall")),
            application(
                "/monitor", "Checkout monitor", mount("monitor", demo, ServiceDemo.fallback())),
            application("/monitor/static", "Checkout monitor", ServiceDemo.fallback()),
            application("/build", "Release build", mount("build", demo, BuildDemo.fallback())),
            application("/build/static", "Release build", BuildDemo.fallback()),
            page("/orbits", "Orbital paths", mount("orbits", demo, p("Loading orbits."))),
            page("/events", "Events", mount("events", demo, p("Loading."))),
            page("/services", "Services", mount("services", demo, p("Loading."))),
            page("/queue", "Lunch counter", mount("queue", demo, p("Loading."))),
            page("/controls", "Controls", mount("controls", demo, ControlsDemo.fallback())),
            page("/controls/live", "Live controls", mount("controls", demo, p("Loading."))),
            page("/threads", "Threads", mount("threads", demo, p("Loading."))),
            SiteRoute.of("/workers", sampler(demo)),
            page("/savings", "Savings projections", savings),
            page(
                "/activation",
                "Activation",
                Documents.wasmMount(
                    "app",
                    "app",
                    demo,
                    WasmActivation.PRESS,
                    Elements.section(
                        p("Pressing Start downloads the application."),
                        Elements.button("About the download")
                            .command(about.ref(), BuiltinCommand.TOGGLE_POPOVER),
                        about,
                        Documents.wasmStart("Start"),
                        Elements.div()
                            .id(ElementRef.scoped("progress"))
                            .blockSize(CssLength.px(4))
                            .inlineSize(WasmBundle.PROGRESS))),
                Elements.div().blockSize(CssLength.dvh(300)),
                Documents.wasmMount(
                    "counter",
                    "counter",
                    second,
                    WasmActivation.VISIBLE,
                    p("The counter is not running yet."))),
            page(
                "/lifecycle",
                "Lifecycle",
                mount("toolbar", demo, p("Loading.")),
                mount("lifetime", demo, p("Loading.")),
                mount("activity", demo, p("Loading."))),
            page("/handoff", "Handoff", mount("handoff", demo, new HandoffDemo().render())))
        .withAssets(
            List.of(
                Asset.text("/greeting.txt", "hello from tessera"),
                Asset.of("/bytes.bin", everyByte()),
                Asset.text(ControlsDemo.MARK, MARK),
                new Asset(OutputPath.of("/tone.wav"), "audio/wav", silence())));
  }

  /// The same worker and UI as the hosted calculator, packaged in a standalone file.
  public static CompiledPage embeddedSampler(Path build, boolean sources) {
    return Compiler.forPage().withSources(sources).compile(sampler(image(build, "tessera-demo")));
  }

  private static PageDocument sampler(WasmBundle demo) {
    var latency = ScriptModule.fromResource("latency", PublishedWeb.class, "latency.js");
    DocumentComponent calculator =
        context -> {
          context.contributeWorker(latency);
          return mount("workers", demo, p("Loading the sampler."));
        };
    var shell =
        Elements.main(
                h1("Response times"),
                p("Estimate a 95% bootstrap interval for the mean. "
                        + "Separate times with spaces and use whole milliseconds from 0 to 255.")
                    .textColor(Tokens.TEXT_MUTED)
                    .mb(CssLength.px(16)))
            .maxInlineSize(CssLength.rem(44))
            .mx(CssLength.auto())
            .px(CssLength.px(18))
            .py(CssLength.rem(2));
    return PageDocument.of("Response times", shell.child(calculator));
  }

  /// Compiles one inline page that holds both entries built in `build`, and a page script that
  /// imports a vendored module. It works without a server, such as in a sandboxed frame.
  public static CompiledPage embedded(Path build, boolean sources) {
    var greeting = ScriptModule.of("greeting", "export const greeting = 'Loaded from the page';");
    var script =
        PageScript.of(
                "greeting-view",
                """
                import { greeting } from "greeting";
                document.getElementById("greeting").textContent = greeting;\
                """)
            .withImports(greeting);
    DocumentComponent body =
        context -> {
          context.contributeScript(script);
          return Elements.main(h1("Embedded application"))
              .child(p("Waiting").id(ElementRef.page("greeting")))
              .children(
                  Documents.wasmMount(
                      "compose",
                      "compose",
                      image(build, "tessera-demo"),
                      WasmActivation.PRESS,
                      Documents.wasmStart("Open orders")),
                  mount("counter", image(build, "tessera-second"), p("Loading.")));
        };
    return Compiler.forPage()
        .withSources(sources)
        .compile(PageDocument.of("Embedded application", body));
  }

  /// The Web Image the build wrote to `build` as `name`.
  private static WasmBundle image(Path build, String name) {
    return GraalWebImage.read(build.resolve(name + ".twi"));
  }

  /// A host named after the view it mounts.
  private static Content mount(String view, WasmBundle bundle, Content fallback) {
    return Documents.wasmMount(view, view, bundle, fallback);
  }

  /// Every value a byte can have, often enough that the browser delivers them in several parts.
  private static byte[] everyByte() {
    var bytes = new byte[20_000];
    for (var i = 0; i < bytes.length; i++) {
      bytes[i] = (byte) i;
    }
    return bytes;
  }

  /// Two seconds of 8 kHz, 8-bit mono PCM silence.
  private static byte[] silence() {
    var samples = 16_000;
    var wav = ByteBuffer.allocate(44 + samples).order(ByteOrder.LITTLE_ENDIAN);
    wav.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36 + samples);
    wav.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16);
    wav.putShort((short) 1).putShort((short) 1).putInt(8_000).putInt(8_000);
    wav.putShort((short) 1).putShort((short) 8);
    wav.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(samples);
    Arrays.fill(wav.array(), wav.position(), wav.capacity(), (byte) 128);
    return wav.array();
  }

  private static SiteRoute page(String path, String title, Content... content) {
    return SiteRoute.of(path, title, Elements.main(h1(title)).children(content));
  }

  /// A page whose content brings its own heading.
  private static SiteRoute application(String path, String title, Content content) {
    return SiteRoute.of(path, title, Elements.main().child(content));
  }
}
