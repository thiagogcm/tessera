package example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.div;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.h2;
import static dev.nthings.tessera.core.Elements.nav;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.components.Image;
import dev.nthings.tessera.components.Section;
import dev.nthings.tessera.core.AriaCurrent;
import dev.nthings.tessera.core.Content;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.core.Scope;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.core.ViewContext;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssNumber;
import dev.nthings.tessera.css.Layout;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.components.TableOfContents;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteNavigation;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;
import java.util.List;

/// Runnable two-page site example using only public library APIs.
public final class Guide implements SiteProject {
  @Override
  public Compiler compiler() {
    return Compiler.forSite().withTheme(theme());
  }

  public static Theme theme() {
    return Theme.defaults()
        .with(
            Tokens.ACCENT_PRIMARY,
            CssColor.lightDark(CssColor.oklch(50, 0.16, 150), CssColor.oklch(72, 0.16, 150)))
        .with(Tokens.DENSITY, CssNumber.of(0.9))
        .with(Tokens.RADIUS_XL, CssLength.rem(1));
  }

  @Override
  public SiteDefinition definition() {
    return SiteDefinition.of(
            SiteRoute.of(
                    "/",
                    "My Tessera site",
                    Elements.fragment(
                        Image.of("assets/logo.svg", "Site logo").dimensions(64, 64),
                        new MetricCard("builds", "Successful builds", "128"),
                        a("guide/?source=home#installation", "Read the installation guide")))
                .withLabel("Home"),
            SiteRoute.of(
                "/guide",
                "Guide",
                Elements.fragment(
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
