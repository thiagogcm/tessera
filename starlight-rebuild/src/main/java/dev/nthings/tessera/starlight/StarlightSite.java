package dev.nthings.tessera.starlight;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SitePreviewServer;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.compiler.SiteWriter;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentElement;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/// Builds the English Starlight rebuild and optionally serves it.
public final class StarlightSite {

  private StarlightSite() {}

  public static SiteDefinition createDefinition() {
    var routes = new ArrayList<SiteRoute>();
    routes.add(
        SiteRoute.of(
                "/",
                PageDocument.of(
                        "Starlight 🌟 Build documentation sites with Astro",
                        new StarlightChrome(
                            true,
                            false,
                            "Starlight 🌟 Build documentation sites with Astro",
                            "Starlight helps you build beautiful, high-performance documentation websites with Astro.",
                            StarlightHome.body(),
                            null,
                            null,
                            null,
                            null))
                    .withDescription(
                        "Starlight helps you build beautiful, high-performance documentation websites with Astro."))
            .withSearch(
                dev.nthings.tessera.compiler.SearchMetadata.of("Starlight").category("Home")));

    var local = StarlightNav.localPages();
    for (var i = 0; i < local.size(); i++) {
      var item = local.get(i);
      var previous = i > 0 ? local.get(i - 1) : null;
      var next = i + 1 < local.size() ? local.get(i + 1) : null;
      var gettingStarted = item.href().equals("/getting-started/");
      var body = gettingStarted ? GettingStartedPage.body() : stubBody(item);
      var description =
          gettingStarted
              ? "Learn how to start building your next documentation site with Starlight by Astro."
              : item.label() + " is listed in the Starlight sidebar for this rebuild.";
      var title = gettingStarted ? "Getting Started | Starlight" : item.label() + " | Starlight";
      routes.add(
          SiteRoute.of(
                  item.href(),
                  PageDocument.of(
                          title,
                          new StarlightChrome(
                              false,
                              true,
                              item.label(),
                              description,
                              body,
                              previous == null ? null : previous.href(),
                              previous == null ? null : previous.label(),
                              next == null ? null : next.href(),
                              next == null ? null : next.label()))
                      .withDescription(description))
              .withSearch(
                  dev.nthings.tessera.compiler.SearchMetadata.of(item.label()).category("Docs")));
    }

    routes.add(
        SiteRoute.notFound(
            PageDocument.of(
                "Not found | Starlight",
                new StarlightChrome(
                    false,
                    false,
                    "Not found",
                    "This page is not part of the Starlight rebuild.",
                    DocumentElement.of(
                        Elements.div()
                            .child(h1("Page not found"))
                            .child(p("The rebuilt site includes the homepage and Getting Started."))
                            .child(a("/").text("Home"))),
                    null,
                    null,
                    null,
                    null))));

    return SiteDefinition.of(routes)
        .withAssets(StarlightAssets.all())
        .withIcon(Asset.of(StarlightAssets.FAVICON, StarlightAssets.bytesOfFavicon()))
        .withBaseUrl(URI.create("http://127.0.0.1:8088"));
  }

  public static Compiler compiler() {
    return Compiler.forSite().withTheme(StarlightTheme.theme()).withDocumentStyles(StarlightStyles::apply);
  }

  public static void main(String[] args) throws InterruptedException {
    var output = Path.of("target/site");
    var serve = false;
    var port = 8088;
    for (var i = 0; i < args.length; i++) {
      switch (args[i]) {
        case "--serve" -> {
          serve = true;
          if (i + 1 < args.length && !args[i + 1].startsWith("--")) {
            port = Integer.parseInt(args[++i]);
          }
        }
        default -> output = Path.of(args[i]);
      }
    }
    var compiled = compiler().compile(createDefinition());
    SiteWriter.writeToDirectory(compiled, output);
    System.out.println("Wrote Starlight rebuild to " + output.toAbsolutePath());
    if (serve) {
      try (var server = SitePreviewServer.start(compiled, port)) {
        System.out.println("Serving Starlight rebuild at " + server.baseUrl());
        Thread.currentThread().join();
      }
    }
  }

  private static DocumentElement stubBody(StarlightNav.Item item) {
    return DocumentElement.of(
        Elements.div()
            .attr("class", "stub-page")
            .child(
                p(
                    "This rebuild copies the Starlight homepage and Getting Started page. The rest of the docset is linked from the sidebar so navigation stays intact."))
            .child(
                p()
                    .child(dev.nthings.tessera.core.Elements.text("Read the live "))
                    .child(a(StarlightNav.liveUrl(item.href())).text(item.label()))
                    .child(dev.nthings.tessera.core.Elements.text(" page on starlight.astro.build."))));
  }
}
