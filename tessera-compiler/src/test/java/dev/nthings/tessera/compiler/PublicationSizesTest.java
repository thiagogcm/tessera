package dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.img;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.core.Elements.p;
import static dev.nthings.tessera.document.Documents.fragment;
import static dev.nthings.tessera.document.Documents.wasmMount;
import static dev.nthings.tessera.document.Documents.wasmStart;
import static dev.nthings.tessera.document.WasmActivation.LOAD;
import static dev.nthings.tessera.document.WasmActivation.PRESS;
import static dev.nthings.tessera.document.WasmActivation.VISIBLE;
import static dev.nthings.tessera.support.SiteFixtures.widget;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputMode;
import dev.nthings.tessera.document.DocumentComponent;
import dev.nthings.tessera.document.Documents;
import dev.nthings.tessera.document.PageScript;
import dev.nthings.tessera.document.ScriptModule;
import dev.nthings.tessera.document.WasmBundle;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.page.PublicationSizes;
import dev.nthings.tessera.page.PublicationSizes.Embedded;
import dev.nthings.tessera.page.PublicationSizes.File;
import dev.nthings.tessera.page.PublicationSizes.Kind;
import dev.nthings.tessera.publish.SiteWriter;
import dev.nthings.tessera.site.FontFace;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import dev.nthings.tessera.support.RenderedPage;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PublicationSizesTest {
  @Test
  void publicationMatchesDiskIncludingSharedFontsLazyImagesAndDeploymentFiles(@TempDir Path root)
      throws IOException {
    var font = Asset.of("/fonts/shared.woff2", new byte[] {1, 2, 3});
    var photo = Asset.of("/images/café.png", new byte[100_000]);
    var copy = Asset.of("/images/copy.png", photo.content());
    var home = PageDocument.of("Café", main(img(photo.url(), "☕").dimensions(600, 400)));
    var guide = PageDocument.of("旅行 🗺", main(img(copy.url(), "旅行").dimensions(600, 400)));
    var site =
        SiteDefinition.of(SiteRoute.of("/", home), SiteRoute.of("/旅行", guide))
            .withFonts(FontFace.of("Shared", font).withPreload(font))
            .withAssets(photo, copy)
            .withBaseUrl(URI.create("https://example.org"))
            .withRedirect("/old", "/");
    var publication = Compiler.forSite().compileWithSizes(site);
    SiteWriter.writeToDirectory(publication.output(), root);

    var files = new HashMap<String, Long>();
    try (var paths = Files.walk(root)) {
      for (var path : paths.filter(Files::isRegularFile).toList()) {
        if (!path.getFileName().toString().equals(".tessera-site")) {
          files.put("/" + root.relativize(path).toString().replace('\\', '/'), Files.size(path));
        }
      }
    }
    var sizes = publication.sizes();
    var total = files.values().stream().mapToLong(Long::longValue).sum();
    var html = files.get("/index.html") + files.get("/旅行/index.html");
    assertThat(sizes.totalBytes()).isEqualTo(total);
    assertThat(sizes.htmlBytes()).isEqualTo(html);
    assertThat(sizes.externalBytes()).isEqualTo(total - html);
    assertThat(sizes.files().stream().collect(Collectors.toMap(File::path, File::bytes)))
        .containsExactlyInAnyOrderEntriesOf(files);
    assertThat(sizes.files())
        .extracting(File::path)
        .startsWith("/images/café.png", "/images/copy.png")
        .contains(
            "/fonts/shared.woff2",
            "/_headers",
            "/_redirects",
            "/sitemap.xml",
            "/search-index.json");
  }

  @Test
  void inlineWorkersCountAsEmbeddedScripts() {
    var worker = ScriptModule.of("sum", "onmessage = e => postMessage(e.data);");
    var sizes =
        Compiler.forPage()
            .compileWithSizes(
                PageDocument.of(
                    "Sum",
                    (DocumentComponent)
                        context -> {
                          context.contributeWorker(worker);
                          return main(p("Computing"));
                        }));
    var data =
        RenderedPage.of(sizes.output()).element("script[data-tessera-worker=sum]").data().length();

    assertThat(sizes.sizes().embedded())
        .contains(new Embedded(null, Kind.SCRIPT, "sum", data, data));
  }

  @Test
  void comparesEmbeddedPayloadsWithTheFilesOfTheSamePressActivatedApplication() {
    var launcher = "start('café');".getBytes(UTF_8);
    var image = new byte[] {0, 'a', 's', 'm', 1, 0, 0, 0};
    var bundle = new WasmBundle("reader", launcher, image);
    var document =
        PageDocument.of("Play", wasmMount("play", "game", bundle, PRESS, wasmStart("Play")));
    var compiler = Compiler.forPage();
    var inline = compiler.compileWithSizes(document);
    var external =
        compiler.withOutputMode(OutputMode.external("/public")).compileWithSizes(document);
    var page = RenderedPage.of(inline.output());
    var html = inline.output().html().getBytes(UTF_8).length;
    var sizes = inline.sizes();
    assertThat(sizes.totalBytes()).isEqualTo(html);
    assertThat(sizes.htmlBytes()).isEqualTo(html);
    assertThat(sizes.externalBytes()).isZero();
    var activation = sizes.bundles().getFirst();
    assertThat(activation.activationBytes()).isZero();
    assertThat(activation.triggers()).containsExactly(PRESS);
    var style = page.element("style").data().getBytes(UTF_8).length;
    var css = inline.output().css().getBytes(UTF_8).length;
    var bootstrap = page.element("script[type=module]").data().getBytes(UTF_8).length;
    var encodedScript = page.element("script[data-tessera-embedded$=.js]").data().length();
    var encodedImage = page.element("script[data-tessera-embedded$=.wasm]").data().length();
    assertThat(sizes.embedded())
        .isSortedAccordingTo(Comparator.comparingLong(Embedded::bytes).reversed())
        .containsExactlyInAnyOrder(
            new Embedded(null, Kind.STYLE, "stylesheet", style, css),
            new Embedded(
                null, Kind.SCRIPT, activation.resources().get("bootstrap"), bootstrap, bootstrap),
            new Embedded(
                null,
                Kind.SCRIPT,
                activation.resources().get("reader.launcher"),
                encodedScript,
                launcher.length),
            new Embedded(
                null,
                Kind.WASM,
                activation.resources().get("reader.image"),
                encodedImage,
                image.length));

    var remote = external.sizes().bundles().getFirst();
    assertThat(remote.activationBytes()).isEqualTo(launcher.length + image.length);
    assertThat(remote.triggers()).containsExactly(PRESS);
    assertThat(external.sizes().files())
        .contains(
            new File(remote.resources().get("reader.image"), image.length, false),
            new File(remote.resources().get("reader.launcher"), launcher.length, false));
    assertThat(external.sizes().externalBytes())
        .isEqualTo(
            external.output().assets().stream().mapToLong(asset -> asset.content().length).sum());
  }

  @Test
  void reportsTheFirstTriggerForSharedHostsIndependentlyOnEachPage() {
    var bundle =
        new WasmBundle(
            "reader", "start();".getBytes(UTF_8), new byte[] {0, 'a', 's', 'm', 1, 0, 0, 0});
    var open = wasmMount("open", "reader", bundle, PRESS, wasmStart("Open"));
    var preview = wasmMount("preview", "reader", bundle, VISIBLE, p("Preview"));
    var editor = wasmMount("edit", "editor", bundle, p("Edit"));
    var site =
        SiteDefinition.of(
            SiteRoute.of("/", PageDocument.of("Read", fragment(open, preview))),
            SiteRoute.of("/edit", PageDocument.of("Edit", fragment(open, editor))));
    var sizes = Compiler.forSite().compileWithSizes(site).sizes();
    assertThat(sizes.bundles())
        .extracting(PublicationSizes.Bundle::page, PublicationSizes.Bundle::triggers)
        .containsExactly(
            tuple("/index.html", List.of(VISIBLE, PRESS)),
            tuple("/edit/index.html", List.of(LOAD)));
    assertThat(sizes.files())
        .filteredOn(file -> file.path() != null && file.path().endsWith(".wasm"))
        .hasSize(1);
  }

  @Test
  void publishesSharedActivationFilesOnceAndKeepsTheirCachePolicySeparate() {
    var index = Asset.text("/search/index.bin", "café");
    var script = "start();".getBytes(UTF_8);
    var image = new byte[] {0, 'a', 's', 'm', 1, 0, 0, 0};
    var reader = new WasmBundle("reader", script, image).withDependency("index", index);
    var editor = new WasmBundle("editor", script, image).withDependency("index", index);
    var page =
        PageDocument.of(
            "Library",
            fragment(
                wasmMount("read", "reader", reader, PRESS, wasmStart("Read")),
                wasmMount("edit", "editor", editor, VISIBLE, p("Edit"))));
    var site = SiteDefinition.of(SiteRoute.of("/", page));
    var publication = Compiler.forSite().compileWithSizes(site);
    assertThat(publication.output().assets().get("/search/index.bin")).isEqualTo(index);
    assertThat(publication.output().assets().get("/_headers").textContent())
        .doesNotContain("/search/index.bin");
    assertThat(publication.sizes().files())
        .filteredOn(file -> "/search/index.bin".equals(file.path()))
        .containsExactly(new File("/search/index.bin", 5, false));
    assertThat(publication.output().bundles())
        .hasSize(2)
        .allSatisfy(bundle -> {
          assertThat(bundle.resources())
              .containsEntry(bundle.entry() + ".index", "/search/index.bin");
          assertThat(bundle.activationBytes()).isEqualTo(script.length + image.length + 5);
          assertThat(bundle.triggers()).containsExactly(VISIBLE, PRESS);
        });
    org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
        .isThrownBy(() -> Compiler.forPage().compile(page))
        .withMessageContaining("external");
  }

  @Test
  void rejectsAmbiguousEntryNamesAcrossRoutesEvenWithoutSizeReporting() {
    var image = new byte[] {0, 'a', 's', 'm', 1, 0, 0, 0};
    var first = new WasmBundle("play", "first()".getBytes(UTF_8), image);
    var second = new WasmBundle("play", "second()".getBytes(UTF_8), image);
    var site =
        SiteDefinition.of(
            SiteRoute.of(
                "/", PageDocument.of("First", wasmMount("start", "view", first, p("One")))),
            SiteRoute.of(
                "/next", PageDocument.of("Second", wasmMount("start", "view", second, p("Two")))));
    org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
        .isThrownBy(() -> Compiler.forSite().compile(site))
        .withMessageContaining("play");
  }

  @Test
  void measuresEscapedScriptTextIndependentlyOfItsSource() {
    var source = "console.log('🧭 </script>');";
    var script = PageScript.of("compass", source);
    var data = "\"</script>\"";
    var document =
        PageDocument.of(
            "Compass", fragment(widget(script), Documents.script("application/json", data)));
    var publication = Compiler.forPage().compileWithSizes(document);
    var page = RenderedPage.of(publication.output());
    assertThat(publication.sizes().embedded())
        .filteredOn(item -> item.kind() == Kind.SCRIPT)
        .containsExactly(
            new Embedded(
                null,
                Kind.SCRIPT,
                "compass",
                page.element("script[type=module]").data().getBytes(UTF_8).length,
                source.getBytes(UTF_8).length),
            new Embedded(
                null,
                Kind.SCRIPT,
                "application/json",
                page.element("script[type=application/json]").data().getBytes(UTF_8).length,
                data.getBytes(UTF_8).length));
  }
}
