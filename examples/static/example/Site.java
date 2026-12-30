package example;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.h1;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.FontStack;
import dev.nthings.tessera.css.Theme;
import dev.nthings.tessera.css.Tokens;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.FontFace;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.nio.file.Path;

public class Site {
  public static void main(String[] args) {
    var home = PageDocument.of("Home", Elements.main(h1("Home"), a("/guide").text("Guide")));
    var guide = PageDocument.of("Guide", Elements.main(h1("Guide"), a("/").text("Home")));
    var routes = SiteDefinition.of(SiteRoute.of("/", home), SiteRoute.of("/guide", guide));

    // Pass a local directory of subset files to self-host the body font.
    var compiler = Compiler.forSite();
    if (args.length > 0) {
      var fonts = Path.of(args[0]);
      var latin = Asset.file("/fonts/latin.woff2", fonts.resolve("latin.woff2"));
      var backup = Asset.file("/fonts/latin.woff", fonts.resolve("latin.woff"));
      var greek = Asset.file("/fonts/greek.woff2", fonts.resolve("greek.woff2"));
      routes =
          routes.withFonts(
              FontFace.of("Inter", latin, backup).withUnicodeRange("U+0-FF").withPreload(latin),
              FontFace.of("Inter", greek).withUnicodeRange("U+370-3FF", "U+1F??"));
      var families = FontStack.of(FontStack.named("Inter"), FontStack.Generic.SYSTEM_UI);
      compiler = compiler.withTheme(Theme.defaults().with(Tokens.FONT_BODY, families));
    }
    var publication = compiler.compileWithSizes(routes);
    var site = publication.output();
    System.out.println("Largest published files");
    publication.sizes().files().stream()
        .limit(3)
        .forEach(file -> System.out.println(file.bytes() + "  " + file.path()));
    assert site.page("/").html().contains("href=\"/guide\"");
    assert site.page("/guide").html().contains("href=\"/\"");
  }
}
