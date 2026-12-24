package dev.nthings.tessera.support;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.custom;
import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.CompiledSite;
import dev.nthings.tessera.compiler.NavigationMetadata;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SearchMetadata;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.PageScript;
import java.util.ArrayList;
import java.util.List;

/// Route sets built fresh per call, so tests cannot affect each other.
public final class SiteFixtures {

  private static final String LOGO_PATH = "/assets/logo.png";

  private SiteFixtures() {}

  /// An image whose bytes are not valid UTF-8, so any transcoding on the way out changes them.
  public static Asset logo() {
    return Asset.of(
        LOGO_PATH, new byte[] {(byte) 0x89, 'P', 'N', 'G', 0, (byte) 0xFF, (byte) 0xC3, 0x28});
  }

  /// A `<main>` with a custom element that contributes `scripts` to its page.
  public static DocumentComponent widget(PageScript... scripts) {
    return context -> {
      for (var script : scripts) {
        context.contributeScript(script);
      }
      return main().child(custom("test-widget"));
    };
  }

  /// URL path of the shared stylesheet of a site compiled with external output.
  public static String stylesheetPath(CompiledSite site) {
    return site.assets().keySet().stream()
        .filter(path -> path.endsWith(".css"))
        .findFirst()
        .orElseThrow(() -> new AssertionError("No stylesheet published"));
  }

  /// A small documentation site: a home page showing [#logo()], a directory route, a nested route
  /// and an `.html` route, all linked from home, followed by the routes `more`.
  public static SiteDefinition docsSite(SiteRoute... more) {
    var home =
        main()
            .children(
                img(LOGO_PATH, "Logo").dimensions(16, 16),
                a("/guide").text("Guide"),
                a("guide/install/").text("Install"),
                a("/notes.html").text("Notes"));
    var routes = new ArrayList<SiteRoute>();
    routes.add(SiteRoute.of("/", PageDocument.of("Home", home)));
    routes.add(SiteRoute.of("/guide", PageDocument.of("Guide", main().text("Guide"))));
    routes.add(SiteRoute.of("/guide/install", PageDocument.of("Install", main().text("Install"))));
    routes.add(SiteRoute.of("/notes.html", PageDocument.of("Notes", main().text("Notes"))));
    routes.addAll(List.of(more));
    return SiteDefinition.of(routes).withAssets(List.of(logo()));
  }

  /// Three documentation routes; the untitled FAQ falls back to its document title.
  public static List<SiteRoute> documentationRoutes() {
    return List.of(
        SiteRoute.of(
                "/",
                PageDocument.of("Home", main().child(Section.of("features", "Features").child(p())))
                    .withDescription("Static HTML/CSS compiler"))
            .withNavigation(NavigationMetadata.of("Tessera Home"))
            .withSearch(SearchMetadata.of("Tessera Home")),
        SiteRoute.of(
                "/guide",
                PageDocument.of(
                    "Guide",
                    main()
                        .children(
                            Section.of("quickstart", "Quick Start").child(p()),
                            Section.of("config", "Configuration").level(3).child(p()))))
            .withNavigation(NavigationMetadata.of("Getting Started"))
            .withSearch(SearchMetadata.of("Getting Started")),
        SiteRoute.of("/faq", PageDocument.of("FAQ", main(p("Q&A")))));
  }
}
