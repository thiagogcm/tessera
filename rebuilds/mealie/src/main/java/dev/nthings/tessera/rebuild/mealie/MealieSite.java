package dev.nthings.tessera.rebuild.mealie;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;
import static dev.nthings.tessera.core.Elements.p;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.site.FontFace;
import dev.nthings.tessera.site.NavigationMetadata;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.SearchMetadata;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.compiler.SiteProject;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.Border;
import dev.nthings.tessera.css.CssColor;
import dev.nthings.tessera.css.CssFilter;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.css.CssShadow;
import dev.nthings.tessera.css.ScopeStyle;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.document.DocumentComponent;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/// Compiles the Mealie homepage and introduction page into a static directory.
public final class MealieSite implements SiteProject {
  static final Path RESOURCES = Path.of("src/main/resources");

  @Override
  public SiteDefinition definition() {
    var home =
        SiteRoute.of(
                "/",
                PageDocument.of("Home - Mealie", new MealieChrome(false, MealieHome.content()))
                    .withDescription(
                        "Self-hosted recipe management and meal planning documentation."))
            .withSearch(SearchMetadata.of("Home").withCategory("Home"));
    DocumentComponent introduction = MealieDocs::introduction;
    var intro =
        SiteRoute.of(
                "/documentation/getting-started/introduction",
                PageDocument.of(
                        "Introduction - Mealie",
                        new MealieChrome(true, introduction))
                    .withDescription("About the Mealie project, features, and contributing."))
            .withNavigation(NavigationMetadata.of("Introduction").withGroup("docs"))
            .withSearch(SearchMetadata.of("Introduction").withCategory("Docs"));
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
                        .id(dev.nthings.tessera.core.ElementRef.page("content")).tabIndex(-1))));
    return SiteDefinition.of(home, intro, notFound)
        .withAssets(assets())
        .withFonts(fonts())
        .withIcon(Asset.file("/assets/img/favicon.png", RESOURCES.resolve("assets/img/favicon.png")));
  }

  @Override
  public Compiler compiler() {
    return Compiler.forSite()
        .withTheme(MealieTheme.theme())
        .withDocumentStyles(
            document ->
                document
                    .root(s -> s.scrollPaddingBlockStart(
                        CssLength.fluid(CssLength.px(56), CssLength.dvh(20), CssLength.px(120))))
                    .select("body", s -> s.bg(MealieUi.canvas()))
                    .select("a", s -> s.textColor(Tokens.ACCENT_TEXT))
                    .styles(MealieSite::introduction)
                    .styles(MealieSite::header));
  }

  private static void introduction(ScopeStyle document) {
    document
        .select(".introduction h1", s -> s.fontSize(CssLength.px(28.125))
            .lineHeight(1.3).mb(CssLength.px(35)))
        .select(".introduction h2", s -> s.fontSize(CssLength.px(22.5))
            .lineHeight(1.4).mt(CssLength.px(36)).mb(CssLength.px(14)))
        .select(".introduction p", s -> s.mb(CssLength.px(15)))
        .select(".introduction ul, .introduction ol", s -> s.ps(CssLength.px(28)))
        .select(".introduction li", s -> s.mb(CssLength.px(9)));
  }

  private static void header(ScopeStyle document) {
    document
        .select(
            "header button",
            s ->
                s.bg(CssColor.transparent())
                    .textColor(MealieTheme.WHITE)
                    .border(Border.none())
                    .shadow(CssShadow.none()))
        .select(
            "#mealie-nav::backdrop",
            s ->
                s.bg(
                        CssColor.lightDark(
                            CssColor.srgb(0xffffff, 0.7),
                            CssColor.srgb(0x0b0c0f, 0.54)))
                    .backdropFilter(CssFilter.blur(CssLength.px(4))));
  }

  private static List<Asset> assets() {
    var assets = new ArrayList<Asset>();
    addTree(assets, "assets");
    assets.add(font("OFL.txt"));
    return assets;
  }

  private static void addTree(List<Asset> assets, String relative) {
    var root = RESOURCES.resolve(relative);
    try (Stream<Path> walk = Files.walk(root)) {
      walk.filter(Files::isRegularFile)
          .forEach(
              file -> {
                var logical =
                    "/" + RESOURCES.relativize(file).toString().replace('\\', '/');
                if (!logical.equals("/assets/img/favicon.png")) {
                  assets.add(Asset.file(logical, file));
                }
              });
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<FontFace> fonts() {
    var faces = new ArrayList<FontFace>();
    for (int weight : List.of(400, 500, 700)) {
      addWeight(faces, "Roboto", "roboto-" + weight, weight, weight != 500);
    }
    for (int weight : List.of(400, 700)) {
      addWeight(faces, "Roboto Mono", "roboto-mono-" + weight, weight, false);
    }
    return faces;
  }

  private static void addWeight(
      List<FontFace> faces, String family, String name, int weight, boolean preload) {
    var latin = font(name + "-latin.woff2");
    var face = FontFace.of(family, latin).withWeight(weight)
        .withUnicodeRange("U+0000-00FF", "U+2000-25FF");
    faces.add(preload ? face.withPreload(latin) : face);
    // Remaining ranges from the original fonts. Emoji in the feature list use the system font.
    faces.add(FontFace.of(family, font(name + ".ttf")).withWeight(weight)
        .withUnicodeRange("U+0100-1FFF", "U+EE00-FB04", "U+FEFF-FFFF"));
  }

  private static Asset font(String file) {
    return Asset.file("/fonts/" + file, RESOURCES.resolve("fonts").resolve(file));
  }
}
