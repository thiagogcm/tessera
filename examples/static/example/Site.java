package example;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;

public class Site {
  public static void main(String[] args) {
    var routes =
        SiteDefinition.of(
            SiteRoute.of("/", "Home", Elements.main(h1("Home"), a("/guide", "Guide"))),
            SiteRoute.of("/guide", "Guide", Elements.main(h1("Guide"), a("/", "Home"))));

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
    var site = compiler.compile(routes);
    System.out.println("Largest published files");
    site.sizes().files().stream()
        .limit(3)
        .forEach(file -> System.out.println(file.bytes() + "  " + file.path()));
    assert site.page("/").html().contains("href=\"/guide\"");
    assert site.page("/guide").html().contains("href=\"/\"");
  }
}
