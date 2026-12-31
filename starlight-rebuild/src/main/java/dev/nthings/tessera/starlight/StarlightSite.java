package dev.nthings.tessera.starlight;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.site.NavigationMetadata;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.document.DocumentElement;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;

/// The English Starlight splash and documentation pages.
public final class StarlightSite implements SiteProject {
  @Override
  public SiteDefinition definition() {
    var routes = new ArrayList<SiteRoute>();
    // Document components expand after registration, when the complete route table is available.
    var navigation = Collections.unmodifiableList(routes);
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
                            new StarlightHome(),
                            navigation))
                    .withDescription(
                        "Starlight helps you build beautiful, high-performance documentation websites with Astro."))
            .withSearch(
                dev.nthings.tessera.site.SearchMetadata.of("Starlight").withCategory("Home")));

    for (var item : StarlightNav.localPages()) {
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
                              navigation))
                      .withDescription(description))
              .withNavigation(NavigationMetadata.of(item.label()).withGroup("Docs"))
              .withSearch(
                  dev.nthings.tessera.site.SearchMetadata.of(item.label()).withCategory("Docs")));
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
                    navigation))));

    return SiteDefinition.of(routes)
        .withAssets(StarlightAssets.all())
        .withIcon(StarlightAssets.file("/assets/favicon.svg"))
        .withBaseUrl(URI.create(
            System.getenv().getOrDefault("RECONSTRUCTION_URL", "http://127.0.0.1:8088")));
  }

  @Override
  public Compiler compiler() {
    return Compiler.forSite()
        .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
        .withTheme(StarlightTheme.theme())
        .withDocumentStyles(StarlightStyles::apply);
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
