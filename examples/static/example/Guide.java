package example;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;

/// Runnable two-page site example using only public library APIs.
public final class Guide implements SiteProject {
  @Override
  public Compiler compiler() {
    return Compiler.forSite().withTheme(theme());
  }

  public static Theme theme() {
    return Theme.defaults()
        .with(Tokens.ACCENT_PRIMARY, CssColor.lightDark("#15753a", "#3fb465"))
        .with(Tokens.DENSITY, CssNumber.of(0.9))
        .with(Tokens.RADIUS_XL, rem(1));
  }

  @Override
  public SiteDefinition definition() {
    return SiteDefinition.of(
            SiteRoute.of(
                    "/",
                    "My Tessera site",
                    fragment(
                        Image.of("assets/logo.svg", "Site logo").dimensions(64, 64),
                        new MetricCard("builds", "Successful builds", "128"),
                        a("guide/?source=home#installation", "Read the installation guide")))
                .withLabel("Home"),
            SiteRoute.of(
                "/guide",
                "Guide",
                fragment(
                    TableOfContents.of("On this page"),
                    Section.of("installation", "Installation")
                        .child(p("Build with JDK 25 and Maven.")),
                    Section.of("publishing", "Publishing")
                        .child(p("Upload the generated directory to a static host.")))))
        .withLayout(Guide::layout)
        .withAssets(
            Asset.text(
                "/assets/logo.svg",
                "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 64 64\">"
                    + "<rect width=\"64\" height=\"64\" rx=\"12\" fill=\"seagreen\"/></svg>"));
  }

  /// The menu, the search and the heading around the body of every page.
  private static Content layout(SiteRoute page, List<SiteRoute> pages) {
    var search =
        SiteNavigation.searchPalette(pages, "Pages")
            .scopeId("guide-search")
            .index("/search-index.json");
    var menu = nav().styles(Layout.cluster(Tokens.SPACE_4)).ariaLabel("Site navigation");
    for (var other : pages) {
      menu.child(
          a(other.path(), other.navigation().label())
              .onlyIf(other == page, link -> link.ariaCurrent(AriaCurrent.PAGE)));
    }
    return Elements.main(
            menu.child(search.triggerButton()),
            h1(page.document().title()),
            div(page.document().body()).styles(Layout.stack(Tokens.SPACE_4)),
            Documents.deferred(search, 10))
        .p(Tokens.SPACE_8);
  }

  /// Scoped component with a stable id, styled through shared tokens.
  public record MetricCard(String id, String title, String value) implements Scope {
    @Override
    public String scopeId() {
      return id;
    }

    @Override
    public void configureScope(ScopeStyle scope) {
      scope.root(s ->
          s.p(Tokens.SPACE_5)
              .rounded(Tokens.RADIUS_XL)
              .bg(Tokens.SURFACE_CARD)
              .border(Border.hairline(Tokens.BORDER_SUBTLE)));
    }

    @Override
    public TagElement expand(ViewContext context) {
      return div(h2(title), p(value));
    }
  }

  public static void main(String[] args) {
    var output = Path.of(args.length == 0 ? "target/guide" : args[0]);
    var guide = new Guide();
    SiteWriter.writeToDirectory(guide.compiler().compile(guide.definition()), output);
    System.out.println("Wrote guide example to " + output.toAbsolutePath());
  }
}
