package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.compiler.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.compiler.FontFace;
import dev.nthings.tessera.compiler.NavigationMetadata;
import dev.nthings.tessera.compiler.PageDocument;
import dev.nthings.tessera.compiler.SearchMetadata;
import dev.nthings.tessera.compiler.SiteDefinition;
import dev.nthings.tessera.compiler.SiteRoute;
import dev.nthings.tessera.compiler.SiteWriter;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.document.DocumentComponent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/// Compiles the Mealie homepage and introduction page into a static directory.
public final class MealieSite {
  private MealieSite() {}

  public static SiteDefinition createDefinition() {
    var home =
        SiteRoute.of(
                "/",
                PageDocument.of("Home - Mealie", new MealieChrome(false, MealieHome.content()))
                    .withDescription(
                        "Self-hosted recipe management and meal planning documentation."))
            .withSearch(SearchMetadata.of("Home").category("Home"));
    DocumentComponent introduction =
        context -> MealieDocs.introduction(context.address().orElseThrow());
    var intro =
        SiteRoute.of(
                "/documentation/getting-started/introduction",
                PageDocument.of(
                        "Introduction - Mealie",
                        new MealieChrome(true, introduction))
                    .withDescription("About the Mealie project, features, and contributing."))
            .withNavigation(NavigationMetadata.of("Introduction").group("docs"))
            .withSearch(SearchMetadata.of("Introduction").category("Docs"));
    var notFound =
        SiteRoute.notFound(
            PageDocument.of(
                "Not found",
                new MealieChrome(
                    false,
                    Elements.main(
                            h1("Page not found"),
                            p("This rebuild includes the homepage and introduction page."),
                            a("/", "Home"))
                        .id(dev.nthings.tessera.core.ElementRef.page("content")))));
    return SiteDefinition.of(home, intro, notFound)
        .withAssets(assets())
        .withFonts(fonts())
        .withIcon(Asset.file("/assets/img/favicon.png", MealiePaths.resource("assets/img/favicon.png")));
  }

  public static void main(String[] args) {
    var output = Path.of(args.length == 0 ? "target/site" : args[0]);
    SiteWriter.writeToDirectory(
        Compiler.forSite()
            .withTheme(MealieTheme.theme())
            .withDocumentStyles(
                document ->
                    document
                        .root(s -> s.scrollPaddingBlockStart(CssLength.px(120)))
                        .select("body", s -> s.bg(MealieUi.canvas()))
                        .select("a", s -> s.textColor(dev.nthings.tessera.css.Tokens.ACCENT_TEXT))
                        .select(".introduction h1", s -> s.fontSize(CssLength.px(28))
                            .lineHeight(1.25).mb(CssLength.px(34)))
                        .select(".introduction h2", s -> s.fontSize(CssLength.px(22))
                            .lineHeight(1.35).mt(CssLength.px(38)).mb(CssLength.px(14)))
                        .select(".introduction p", s -> s.mb(CssLength.px(12)))
                        .select(".introduction ul, .introduction ol", s -> s.ps(CssLength.px(28)))
                        .select(".introduction li", s -> s.mb(CssLength.px(7)))
                        .select(
                            "header button",
                            s ->
                                s.bg(CssColor.transparent())
                                    .textColor(MealieTheme.WHITE)
                                    .border(Border.none())
                                    .shadow(
                                        dev.nthings.tessera.css.Shadow.drop(
                                            CssLength.zero(),
                                            CssLength.zero(),
                                            CssColor.transparent())))
                        .select(
                            "#mealie-nav::backdrop",
                            s ->
                                s.bg(
                                        CssColor.lightDark(
                                            CssColor.srgb(0xffffff, 0.7),
                                            CssColor.srgb(0x0b0c0f, 0.54)))
                                    .backdropFilter(CssFilter.blur(CssLength.px(4)))))
            .compile(createDefinition()),
        output);
    System.out.println("Wrote Mealie rebuild to " + output.toAbsolutePath());
  }

  private static List<Asset> assets() {
    var assets = new ArrayList<Asset>();
    addTree(assets, "assets");
    return assets;
  }

  private static void addTree(List<Asset> assets, String relative) {
    var root = MealiePaths.resource(relative);
    try (Stream<Path> walk = Files.walk(root)) {
      walk.filter(Files::isRegularFile)
          .forEach(
              file -> {
                var logical =
                    "/" + MealiePaths.resources().relativize(file).toString().replace('\\', '/');
                if (!logical.equals("/assets/img/favicon.png")) {
                  assets.add(Asset.file(logical, file));
                }
              });
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<FontFace> fonts() {
    return List.of(
        face("Roboto", "fonts/roboto-400.ttf", 400, true),
        face("Roboto", "fonts/roboto-500.ttf", 500, false),
        face("Roboto", "fonts/roboto-700.ttf", 700, true),
        face("Roboto Mono", "fonts/roboto-mono-400.ttf", 400, false),
        face("Roboto Mono", "fonts/roboto-mono-700.ttf", 700, false));
  }

  private static FontFace face(String family, String path, int weight, boolean preload) {
    var published = "/" + path;
    var face = FontFace.of(family, Asset.file(published, MealiePaths.resource(path))).withWeight(weight);
    return preload ? face.withPreload() : face;
  }
}
