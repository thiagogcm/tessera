package dev.nthings.tessera.cli.publication;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.diagnostic.EditorialRule;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.EOFException;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Site archive")
class SiteArchiveTest {
  private final CompiledSite site = compile();

  @TempDir Path directory;

  private static CompiledSite compile() {
    var imported = ContentOrigin.named("Imported manual");
    var body =
        Elements.main(
            Elements.h1("Métricas").fontSize(CssLength.px(37)),
            Elements.at(imported.at("guide.md", 3, 1), () -> Elements.h3("測定")));
    DocumentComponent dashboard =
        context -> {
          context.contributeWorker(
              ScriptModule.of("counts", "onmessage = e => postMessage(e.data.length);"));
          return body;
        };
    var module = new byte[100_000];
    module[0] = (byte) 0xff;
    module[module.length - 1] = 42;
    return Compiler.forSite()
        .withWarning(imported, EditorialRule.HEADING_LEVEL_SKIP)
        .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE))
        .compile(
            SiteDefinition.of(
                    SiteRoute.of("/dashboard", PageDocument.of("Dashboard", dashboard)),
                    SiteRoute.of("/", PageDocument.of("Home", Elements.main(Elements.h1("Home")))))
                .withBaseUrl(URI.create("https://user.example/project"))
                .withHeaders(new LinkedHashMap<>(Map.of("X-Frame-Options", "DENY")))
                .withRedirect("/old", "/dashboard/")
                .withAssets(
                    new Asset(OutputPath.of("/module.bin"), "application/wasm", module),
                    Asset.text("/empty.txt", "")));
  }

  @Test
  @DisplayName("a site is read back as it was written")
  void roundTrips() throws IOException {
    var file = directory.resolve("site.bin");
    SiteArchive.write(file, site);

    var read = SiteArchive.read(file);

    assertThat(site.warnings()).isNotEmpty();
    assertThat(read.basePath()).isEqualTo("/project");
    var home = read.page("/");
    var dashboard = read.page("/dashboard/");
    assertThat(dashboard.stylesheets()).startsWith(home.stylesheets().getFirst()).hasSize(2);
    assertThat(read.css("/dashboard")).contains("font-size:37px");
    assertThat(home.workers()).isEmpty();
    assertThat(dashboard.workers())
        .singleElement()
        .satisfies(
            worker -> assertThat(read.assets().keySet()).containsAll(worker.resources().values()));
    assertThat(dashboard.warnings()).containsExactlyElementsOf(read.warnings());
    assertThat(read.sizes()).isEqualTo(site.sizes());
    assertThat(read).usingRecursiveComparison().isEqualTo(site);
    assertThat(read.pages().sequencedKeySet())
        .containsExactlyElementsOf(site.pages().sequencedKeySet());
    assertThat(read.assets().keySet()).containsExactlyElementsOf(site.assets().keySet());
  }

  @Test
  @DisplayName("a file cut short at any point is refused")
  void rejectsAnIncompleteFile() throws IOException {
    var file = directory.resolve("site.bin");
    SiteArchive.write(file, site);
    var whole = Files.readAllBytes(file);

    for (var length = 0; length < whole.length; length += 1 + whole.length / 100) {
      Files.write(file, Arrays.copyOf(whole, length));
      assertThatExceptionOfType(EOFException.class)
          .as("%d of %d bytes", length, whole.length)
          .isThrownBy(() -> SiteArchive.read(file));
    }
  }
}
