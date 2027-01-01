package dev.nthings.tessera.starlight;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.net.URI;
import java.util.ArrayList;

/// The English Starlight splash and documentation pages.
public final class StarlightSite implements SiteProject {
  @Override
  public SiteDefinition definition() {
    var routes = new ArrayList<SiteRoute>();
    routes.add(
        SiteRoute.of("/", "Starlight", new StarlightHome())
            .withDocumentTitle("Starlight 🌟 Build documentation sites with Astro")
            .withGroup("Home")
            .withDescription(
                "Starlight helps you build beautiful, high-performance documentation websites with"
                    + " Astro."));

    for (var item : StarlightNav.localPages()) {
      var gettingStarted = item.href().equals("/getting-started/");
      var body = gettingStarted ? GettingStartedPage.body() : stubBody(item);
      var description =
          gettingStarted
              ? "Learn how to start building your next documentation site with Starlight by Astro."
              : item.label() + " is listed in the Starlight sidebar for this rebuild.";
      routes.add(
          SiteRoute.of(item.href(), item.label(), body)
              .withDescription(description)
              .withGroup("Docs"));
    }

    routes.add(
        SiteRoute.notFound(
                "Not found",
                Elements.div(
                    h1("Page not found"),
                    p("The rebuilt site includes the homepage and Getting Started."),
                    a("/", "Home")))
            .withDescription("This page is not part of the Starlight rebuild."));

    return SiteDefinition.of(routes)
        .withLayout(StarlightChrome::wrap)
        .withTitleSuffix(" | Starlight")
        .withAssets(StarlightAssets.all())
        .withIcon(StarlightAssets.file("/assets/favicon.svg"))
        .withBaseUrl(
            URI.create(
                System.getenv().getOrDefault("RECONSTRUCTION_URL", "http://127.0.0.1:8088")));
  }

  @Override
  public Compiler compiler() {
    return Compiler.forSite()
        .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
        .withTheme(StarlightTheme.theme())
        .withDocumentStyles(StarlightStyles::apply);
  }

  private static TagElement stubBody(StarlightNav.Item item) {
    return Elements.div()
        .attr("class", "stub-page")
        .child(
            p(
                "This rebuild copies the Starlight homepage and Getting Started page. The rest of the docset is linked from the sidebar so navigation stays intact."))
        .child(
            p().child(dev.nthings.tessera.core.Elements.text("Read the live "))
                .child(a(StarlightNav.liveUrl(item.href())).text(item.label()))
                .child(dev.nthings.tessera.core.Elements.text(" page on starlight.astro.build.")));
  }
}
