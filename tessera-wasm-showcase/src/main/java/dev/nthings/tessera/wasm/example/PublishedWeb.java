package dev.nthings.tessera.wasm.example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.CompiledPage;
import dev.nthings.tessera.compiler.CompiledSite;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.GraalWebImage;
import dev.nthings.tessera.compiler.OutputMode;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.compiler.SiteWriter;
import dev.nthings.tessera.components.Field;
import dev.nthings.tessera.components.Forms;
import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.core.ElementRef;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.InputType;
import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.DocumentElement;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmBundle;
import java.nio.file.Path;
import java.util.List;

/// Publishes the showcase with the public document API: the home and guide pages, plus one page per
/// feature that mounts only that feature's views from the two Web Image entries the build produces.
/// The browser suite serves exactly these pages, and [#embedded(Path)], one page that needs no
/// other file.
public final class PublishedWeb {
  private PublishedWeb() {}

  public static void main(String[] args) {
    var build = Path.of(args[0]);
    SiteWriter.writeToDirectory(compile(build, "/assets/demo"), build.resolve("published-web"));
  }

  /// Compiles the site from the entries built in `build`, publishing bundle files under
  /// `assetBase`.
  public static CompiledSite compile(Path build, String assetBase) {
    var demo = demo(build);
    var second = second(build);
    var counter = mount("counter", "counter", second, p().text("Counter is unavailable."));
    return Compiler.forSite()
        .withOutputMode(OutputMode.external(assetBase))
        .compile(
            SiteDefinition.of(
                page(
                    "/",
                    "Published Web Images",
                    mount("app", "app", demo, a("/guide/", "Open the static guide")),
                    mount(
                        "notes",
                        "notes",
                        demo,
                        Field.of("Fallback notes", Forms.input("notes", InputType.TEXT))),
                    counter),
                page("/guide", "Static guide", a("/", "Return to the static home"), counter),
                page(
                    "/broken",
                    "Failed initial render",
                    mount("broken", "broken", demo, a("/", "Return to the static home")),
                    counter),
                page(
                    "/forms",
                    "Forms",
                    mount("forms", "forms", demo, p("The profile form is loading.")),
                    mount("defaults", "defaults", demo, p("The defaults form is loading.")),
                    mount("shipping", "shipping", demo, p("Shipping is loading."))),
                page("/forms/static", "Static forms", DefaultsDemo.staticForm()),
                page("/lists", "Lists", mount("lists", "lists", demo, p("Loading."))),
                page(
                    "/lists/static",
                    "Static lists",
                    KeyedListDemo.content(List.of("a", "b", "c"), true, false)),
                page("/tabs", "Tabs", mount("tabs", "tabs", demo, p("Loading."))),
                page("/tabs/static", "Static tabs", TabsDemo.mailboxes(TabsDemo.MAILBOXES)),
                page("/dialogs", "Dialogs", mount("dialogs", "dialogs", demo, p("Loading."))),
                page("/compose", "Composition", mount("compose", "compose", demo, p("Loading."))),
                page("/search", "Search", mount("search", "search", demo, p("Loading."))),
                page("/events", "Events", mount("events", "events", demo, p("Loading."))),
                page("/services", "Services", mount("services", "services", demo, p("Loading."))),
                page(
                    "/lifecycle",
                    "Lifecycle",
                    mount("toolbar", "toolbar", demo, p("Loading.")),
                    mount("lifetime", "lifetime", demo, p("Loading.")),
                    mount("closure", "closure", demo, p("Loading.")),
                    mount("activity", "activity", demo, p("Loading."))),
                page(
                    "/handoff",
                    "Handoff",
                    mount("handoff", "handoff", demo, HandoffDemo.fallback())),
                page(
                    "/failures",
                    "Failures",
                    p("A note owned by the page").id(ElementRef.page("page-note")),
                    mount("schedule", "schedule", demo, p("Loading.")),
                    mount("collisions", "collisions", demo, p("Loading.")),
                    counter),
                page(
                    "/failures/shadowed",
                    "Shadowed ids",
                    mount("claim", "claim", demo, p("The claim is loading.")),
                    p("A footer owned by the page").id(ElementRef.page("page-footer")))));
  }

  /// Compiles one inline page that holds both entries built in `build`, and a page script that
  /// imports a vendored module. It works without a server, such as in a sandboxed frame.
  public static CompiledPage embedded(Path build) {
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
          return DocumentElement.of(Elements.main(h1("Embedded application")))
              .child(p("Waiting").id(ElementRef.page("greeting")))
              .children(
                  mount("compose", "compose", demo(build), p("Loading.")),
                  mount("counter", "counter", second(build), p("Loading.")));
        };
    return Compiler.forPage().compile(PageDocument.of("Embedded application", body));
  }

  private static WasmBundle demo(Path build) {
    return GraalWebImage.read(
        build.resolve("tessera-demo.js"), build.resolve("tessera-demo.js.wasm"));
  }

  private static WasmBundle second(Path build) {
    return GraalWebImage.read(
        build.resolve("tessera-second.js"), build.resolve("tessera-second.js.wasm"));
  }

  private static DocumentContent mount(
      String host, String view, WasmBundle bundle, IntoElement fallback) {
    return Documents.wasmMount(host, view, bundle, fallback);
  }

  private static SiteRoute page(String path, String title, DocumentContent... content) {
    var document = DocumentElement.of(Elements.main(h1(title))).children(content);
    return SiteRoute.of(path, PageDocument.of(title, document));
  }
}
