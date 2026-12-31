package dev.nthings.tessera.cli.publication;

import static org.assertj.core.api.Assertions.assertThat;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.core.Elements;
import dev.nthings.tessera.css.CssLength;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.publish.SitePreviewServer;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse.BodyHandlers;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PreviewSnapshotTest {
  @Test
  void previewServesRedirectsHeadersAndBinaryAssetsFromTheWorker(@TempDir Path work)
      throws Exception {
    var module = new byte[100_000];
    module[0] = (byte) 0xff;
    module[module.length - 1] = 42;
    var page =
        PageDocument.of(
            "Dashboard", Elements.main(Elements.h1("Métricas").fontSize(CssLength.px(37))));
    var site =
        SiteDefinition.of(
                SiteRoute.of("/dashboard", page),
                SiteRoute.of("/", PageDocument.of("Home", Elements.main(Elements.h1("Home")))))
            .withHeaders(new LinkedHashMap<>(Map.of("X-Frame-Options", "DENY")))
            .withRedirect("/old", "/dashboard/")
            .withAssets(
                new Asset(OutputPath.of("/module.bin"), "application/wasm", module),
                Asset.text("/main.js.map", "{}"));
    var file = work.resolve("preview.bin");
    var compiler =
        Compiler.forSite()
            .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE));
    PreviewSnapshot.write(file, compiler.compile(site));
    var snapshot = PreviewSnapshot.read(file);
    try (var server = SitePreviewServer.start(snapshot, 0);
        var client = HttpClient.newHttpClient()) {
      var base = URI.create(server.baseUrl());
      var moved =
          client.send(
              HttpRequest.newBuilder(base.resolve("/old")).build(), BodyHandlers.discarding());
      assertThat(moved.statusCode()).isEqualTo(301);
      var location = moved.headers().firstValue("Location").orElseThrow();
      var document =
          client.send(
              HttpRequest.newBuilder(base.resolve(location)).build(), BodyHandlers.ofString());
      assertThat(document.body()).contains("Métricas");
      assertThat(document.headers().firstValue("X-Frame-Options")).contains("DENY");
      var styles = snapshot.stylesheets("/dashboard/");
      assertThat(styles).hasSize(2);
      var css = new StringBuilder();
      for (var url : styles) {
        assertThat(document.body()).contains(url);
        var sheet =
            client.send(HttpRequest.newBuilder(base.resolve(url)).build(), BodyHandlers.ofString());
        assertThat(sheet.statusCode()).isEqualTo(200);
        css.append(sheet.body());
      }
      assertThat(css.toString()).contains("font-size:37px");
      var wasm =
          client.send(
              HttpRequest.newBuilder(base.resolve("/module.bin")).build(),
              BodyHandlers.ofByteArray());
      assertThat(wasm.headers().firstValue("Content-Type")).contains("application/wasm");
      assertThat(wasm.body()).isEqualTo(module);
      var map =
          client.send(
              HttpRequest.newBuilder(base.resolve("/main.js.map")).build(),
              BodyHandlers.ofString());
      assertThat(map.body()).isEqualTo("{}");
    }
  }
}
