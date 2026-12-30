package dev.nthings.tessera.showcase;

import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.css.Animation;
import dev.nthings.tessera.css.CssDuration;
import dev.nthings.tessera.css.Easing;
import dev.nthings.tessera.css.Keyframes;
import dev.nthings.tessera.css.ViewTransition;
import dev.nthings.tessera.inspect.SourceTracking;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/// The list of pages drives routes, navigation, search and pagers.
public final class ShowcaseSite implements SiteProject {

  /// Uses the same transition styles for the published site and browser tests.
  @Override
  public Compiler compiler() {
    var hero =
        ViewTransition.forKey(OverviewPage.DOCS_HERO)
            .timing(CssDuration.ms(420), Easing.easeInOut())
            .incoming(Animation.of(Keyframes.FADE_IN, CssDuration.ms(280), Easing.easeOut()));
    return Compiler.forSite()
        .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
        .withDocumentStyles(hero);
  }

  /// Builds every page anew, so [SourceTracking] records the lines that built its elements.
  @Override
  public SiteDefinition definition() {
    var pages =
        new ArrayList<>(
            List.of(
                LayoutPage.page(),
                NavigationPage.page(),
                OverlaysPage.page(),
                FormsPage.page(),
                DataPage.page(),
                DocsPage.page(),
                MotionPage.page()));
    pages.addFirst(OverviewPage.page(List.copyOf(pages)));
    var routes =
        pages.stream()
            .map(page ->
                SiteRoute.of(
                    page.path(),
                    PageDocument.of("Tessera — " + page.navLabel(), new Shell(pages, page))
                        .withDescription(page.summary())))
            .toList();
    return SiteDefinition.of(routes)
        .withBaseUrl(URI.create("http://localhost:8188"))
        .withAssets(Art.assets());
  }
}
