package dev.nthings.tessera.publish;

import static dev.nthings.tessera.core.Elements.a;
import static dev.nthings.tessera.core.Elements.main;
import static dev.nthings.tessera.support.HtmlAssertions.assertThat;
import static dev.nthings.tessera.support.SiteFixtures.docsSite;
import static dev.nthings.tessera.support.SiteFixtures.logo;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.compiler.Compiler;
import dev.nthings.tessera.page.CompilationException;
import dev.nthings.tessera.page.PageDocument;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteDefinition;
import dev.nthings.tessera.site.SiteRoute;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.junit.jupiter.api.AutoClose;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("SitePreviewServer")
@Timeout(10)
class SitePreviewServerTest {

  private static CompiledSite site;

  @AutoClose private static HttpClient client;
  @AutoClose private static SitePreviewServer server;

  @BeforeAll
  static void startServer() {
    site =
        Compiler.forSite()
            .compile(
                docsSite(
                        SiteRoute.of("/tour/index.html", PageDocument.of("Tour", main().text("T"))))
                    .withRedirect("/old", "/guide/")
                    .withAssets(
                        List.of(logo(), Asset.of("/assets/manual v1.pdf", new byte[] {1, 2}))));
    server = SitePreviewServer.start(site, 0);
    client = HttpClient.newHttpClient();
  }

  private static HttpResponse<byte[]> get(String rawPath) throws IOException, InterruptedException {
    return send("GET", rawPath);
  }

  private static HttpResponse<byte[]> send(String method, String rawPath)
      throws IOException, InterruptedException {
    var request =
        HttpRequest.newBuilder(URI.create(server.baseUrl() + rawPath))
            .method(method, HttpRequest.BodyPublishers.noBody())
            .build();
    return client.send(request, HttpResponse.BodyHandlers.ofByteArray());
  }

  @ParameterizedTest
  @ValueSource(strings = {"POST", "PUT", "DELETE"})
  @DisplayName("a form that posts to a page fails in the preview as it does on a static host")
  void refusesToChangeFiles(String method) throws Exception {
    for (var path : List.of("/", "/guide", "/search-index.json", "/missing")) {
      var response = send(method, path);

      assertThat(response.statusCode()).as(path).isEqualTo(405);
      assertThat(response.headers().firstValue("Allow")).hasValue("GET, HEAD");
    }
  }

  @Test
  @DisplayName("a configured redirect keeps the query of the request")
  void servesConfiguredRedirects() throws Exception {
    var response = get("/old?lang=pt");
    assertThat(response.statusCode()).isEqualTo(301);
    assertThat(response.headers().firstValue("Location")).hasValue("/guide/?lang=pt");
    assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
    assertThat(site.assets().get("/_redirects").textContent()).isEqualTo("/old /guide/ 301\n");
  }

  @Test
  @DisplayName("serves every published file at its URL with its content type and bytes")
  void servesEveryFile() throws Exception {
    assertThat(site.assets()).isNotEmpty();
    for (var file : site.assets().values()) {
      var response = get(new URI(null, null, file.path().value(), null).toASCIIString());

      assertThat(response.statusCode()).as(file.path().value()).isEqualTo(200);
      assertThat(response.headers().firstValue("Content-Type")).hasValue(file.contentType());
      assertThat(response.headers().firstValue("Cache-Control")).hasValue("no-store");
      assertThat(response.body()).isEqualTo(file.content());
    }
  }

  @ParameterizedTest
  @CsvSource({
    "/, /",
    "/guide/, /guide",
    "/guide/index.html, /guide",
    "/notes.html, /notes.html",
    "/tour/index.html, /tour/index.html"
  })
  @DisplayName("serves a page at its published URL and its index.html alias")
  void servesPages(String url, String route) throws Exception {
    var response = get(url);

    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.headers().firstValue("Content-Type")).hasValue("text/html; charset=utf-8");
    assertThat(new String(response.body(), StandardCharsets.UTF_8))
        .isEqualTo(site.page(route).html());
  }

  @Test
  @DisplayName("redirects a directory route to its trailing-slash URL, keeping the query")
  void redirectsKeepingQuery() throws Exception {
    var response = get("/guide/install?q=a%2Bb");

    assertThat(response.statusCode()).isEqualTo(308);
    assertThat(response.headers().firstValue("Location")).hasValue("/guide/install/?q=a%2Bb");
  }

  @ParameterizedTest
  @ValueSource(strings = {"/guide/", "/guide", "/old", "/assets/logo.png", "/missing"})
  @DisplayName("HEAD answers with the headers of GET and no body")
  void answersHead(String path) throws Exception {
    var full = get(path);
    var head = send("HEAD", path);

    assertThat(head.statusCode()).isEqualTo(full.statusCode());
    assertThat(head.body()).isEmpty();
    for (var header : List.of("Content-Length", "Content-Type", "Cache-Control", "Location")) {
      assertThat(head.headers().firstValue(header))
          .as(header)
          .isEqualTo(full.headers().firstValue(header));
    }
  }

  @Test
  @DisplayName("a page header joins the site header of the same name, as in the published rules")
  void combinesHeaders() throws Exception {
    var combined =
        new CompiledSite(
            "",
            new LinkedHashMap<>(
                Map.of(
                    "/guide",
                    new CompiledSite.Route(
                        site.page("/guide").html(),
                        List.of(),
                        Map.of("Speculation-Rules", "\"/page.json\""),
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of()))),
            site.assets(),
            new LinkedHashMap<>(Map.of("Speculation-Rules", "\"/site.json\"")),
            Map.of(),
            List.of());
    try (var preview = SitePreviewServer.start(combined, 0)) {
      var request = HttpRequest.newBuilder(URI.create(preview.baseUrl() + "/guide/")).build();
      var response = client.send(request, HttpResponse.BodyHandlers.discarding());

      assertThat(response.headers().allValues("Speculation-Rules"))
          .containsExactlyInAnyOrder("\"/site.json\"", "\"/page.json\"");
    }
  }

  @Test
  @DisplayName("a site with a base path is served under it alone, as on its host")
  void servesUnderTheBasePath() throws Exception {
    var project =
        Compiler.forSite()
            .compile(
                docsSite()
                    .withBaseUrl(URI.create("https://user.example/project"))
                    .withRedirect("/old", "/guide/"));
    try (var preview = SitePreviewServer.start(project, 0)) {
      var origin = "http://localhost:" + preview.port();
      assertThat(preview.baseUrl()).isEqualTo(origin + "/project");

      var home = fetch(origin + "/project/");
      assertThat(home.statusCode()).isEqualTo(200);
      assertThat(home.body()).isEqualTo(project.page("/").html());
      assertThat(fetch(origin + "/project/assets/logo.png").statusCode()).isEqualTo(200);
      assertThat(location(fetch(origin + "/project"))).isEqualTo("308 /project/");
      assertThat(location(fetch(origin + "/project/guide?a=1")))
          .isEqualTo("308 /project/guide/?a=1");
      assertThat(location(fetch(origin + "/project/old"))).isEqualTo("301 /project/guide/");
      for (var outside : List.of("/", "/guide/", "/projects/", "/assets/logo.png")) {
        assertThat(fetch(origin + outside).statusCode()).as(outside).isEqualTo(404);
      }
    }
  }

  private static HttpResponse<String> fetch(String url) throws IOException, InterruptedException {
    return client.send(
        HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofString());
  }

  private static String location(HttpResponse<?> response) {
    return response.statusCode() + " " + response.headers().firstValue("Location").orElseThrow();
  }

  @Test
  @DisplayName("answers 404 for a path that names no page or file")
  void answersNotFound() throws Exception {
    assertThat(get("/missing").statusCode()).isEqualTo(404);
    assertThat(get("/assets/missing.png").statusCode()).isEqualTo(404);
    assertThat(get("/notes.html/").statusCode()).isEqualTo(404);
    assertThat(get("/%2F/").statusCode()).isEqualTo(404);
  }

  @Test
  @DisplayName("sends the site headers with every response")
  void sendsSiteHeaders() throws Exception {
    for (var url : List.of("/", "/guide/", "/search-index.json", "/missing")) {
      assertThat(get(url).headers().firstValue("X-Content-Type-Options"))
          .as(url)
          .hasValue("nosniff");
    }
  }

  @Test
  @DisplayName("serves the not-found page with status 404 for an unknown path")
  void servesNotFoundPage() throws Exception {
    var withPage =
        Compiler.forSite()
            .compile(
                docsSite(SiteRoute.notFound(PageDocument.of("Not found", main().text("Gone")))));
    try (var preview = SitePreviewServer.start(withPage, 0)) {
      var request = HttpRequest.newBuilder(URI.create(preview.baseUrl() + "/deep/missing")).build();
      var response = client.send(request, HttpResponse.BodyHandlers.ofString());

      assertThat(response.statusCode()).isEqualTo(404);
      assertThat(response.headers().firstValue("Content-Type"))
          .hasValue("text/html; charset=utf-8");
      assertThat(response.body()).isEqualTo(withPage.page("/404.html").html());
    }
  }

  @Test
  @DisplayName("watch mode rebuilds on a file change, keeps the last good site, and reloads pages")
  void rebuildsWatchedSources(@TempDir Path sources) throws Exception {
    var content = Files.writeString(sources.resolve("home.txt"), "https://example.org/first");
    var rejected = new LinkedBlockingQueue<Throwable>();
    var published = new Semaphore(0);
    var nested = sources.resolve("posts/story.txt");
    Supplier<CompiledSite> build =
        () -> {
          var link = a(readString(Files.exists(nested) ? nested : content), "Read more");
          var home = SiteRoute.of("/", PageDocument.of("Home", main(link)));
          return Compiler.forSite().compile(SiteDefinition.of(home));
        };

    try (var watching =
        SitePreviewServer.watch(0, build, published::release, rejected::add, sources)) {
      var initial = fetch(watching, "/_tessera/version");
      assertThat(fetch(watching, "/")).contains("https://example.org/first");

      Files.writeString(content, "/missing-page/");
      assertThat(rejected.poll(5, TimeUnit.SECONDS)).isInstanceOf(CompilationException.class);
      assertThat(fetch(watching, "/_tessera/version")).isEqualTo(initial);
      assertThat(fetch(watching, "/")).contains("https://example.org/first");

      Files.writeString(content, "https://example.org/second");
      assertThat(published.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
      assertThat(fetch(watching, "/_tessera/version")).isNotEqualTo(initial);
      assertThat(fetch(watching, "/")).contains("https://example.org/second");

      Files.createDirectory(sources.resolve("posts"));
      assertThat(published.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
      Files.writeString(nested, "https://example.org/story");
      assertThat(published.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
      assertThat(fetch(watching, "/")).contains("https://example.org/story");
    }
  }

  @Test
  @DisplayName("a directory created while a rebuild misses events is still watched")
  void watchesDirectoriesAfterOverflow(@TempDir Path sources) throws Exception {
    var gate = new Semaphore(1);
    var building = new Semaphore(0);
    var published = new Semaphore(0);
    Supplier<CompiledSite> build =
        () -> {
          building.release();
          gate.acquireUninterruptibly();
          gate.release();
          return site;
        };
    try (var _ = SitePreviewServer.watch(0, build, published::release, failure -> {}, sources)) {
      assertThat(building.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
      gate.acquireUninterruptibly();
      Files.writeString(sources.resolve("first.txt"), "edit");
      assertThat(building.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
      // The JDK drops the events of one directory beyond 512.
      for (var i = 0; i < 700; i++) {
        Files.createFile(sources.resolve("note" + i));
      }
      var posts = Files.createDirectory(sources.resolve("posts"));
      gate.release();
      awaitQuiet(published);

      Files.writeString(posts.resolve("story.txt"), "edit");
      assertThat(published.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
    }
  }

  @Test
  @DisplayName("a callback that throws does not end the watch, and none runs after close")
  void survivesCallbacks(@TempDir Path sources) throws Exception {
    var gate = new Semaphore(1);
    var building = new Semaphore(0);
    var published = new Semaphore(0);
    Supplier<CompiledSite> build =
        () -> {
          building.release();
          gate.acquireUninterruptibly();
          gate.release();
          return site;
        };
    Runnable reloaded =
        () -> {
          published.release();
          throw new IllegalStateException("callback");
        };
    try (var _ = SitePreviewServer.watch(0, build, reloaded, failure -> {}, sources)) {
      for (var edit : List.of("first", "second")) {
        Files.writeString(sources.resolve(edit), edit);
        assertThat(published.tryAcquire(5, TimeUnit.SECONDS)).as(edit).isTrue();
      }
      awaitQuiet(published);
      building.drainPermits();
      gate.acquireUninterruptibly();
      Files.writeString(sources.resolve("third"), "edit");
      assertThat(building.tryAcquire(5, TimeUnit.SECONDS)).isTrue();
    }
    gate.release();
    assertThat(published.tryAcquire(500, TimeUnit.MILLISECONDS)).isFalse();
  }

  /// Waits until `events` stops getting permits.
  private static void awaitQuiet(Semaphore events) throws InterruptedException {
    boolean active;
    do {
      active = events.tryAcquire(500, TimeUnit.MILLISECONDS);
    } while (active);
  }

  private static String readString(Path file) {
    try {
      return Files.readString(file);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static String fetch(SitePreviewServer target, String path)
      throws IOException, InterruptedException {
    var request = HttpRequest.newBuilder(URI.create(target.baseUrl() + path)).build();
    return client.send(request, HttpResponse.BodyHandlers.ofString()).body();
  }
}
