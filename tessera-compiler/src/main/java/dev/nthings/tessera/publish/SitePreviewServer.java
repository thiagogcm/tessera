package dev.nthings.tessera.publish;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.nthings.tessera.document.PageAddress;
import dev.nthings.tessera.site.CompiledSite;
import dev.nthings.tessera.site.SiteRoute;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchService;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/// Local preview server for a [CompiledSite], built on the JDK's `HttpServer` with virtual threads.
/// It listens on `127.0.0.1` only and serves the site under its [CompiledSite#basePath()], as its
/// host does, so nothing answers outside that path. Responses carry `Cache-Control: no-store`. A
/// route requested without its trailing slash gets a 308 redirect to its directory URL, keeping the
/// query string, and `index.html` aliases are accepted. Every response carries the site's
/// [CompiledSite#siteHeaders()], and each page also its route's [CompiledSite#headers()]. A name in
/// both is sent twice, as Cloudflare Pages does for `_headers`, so two policies both apply. Other
/// paths return 404 with the site's [SiteRoute#notFound(PageDocument)] page when it has one.
///
/// [#start(CompiledSite, int)] serves a fixed snapshot. [#watch(int, Supplier, Path...)] rebuilds
/// the site when files under the watched paths change and reloads open pages.
public final class SitePreviewServer implements AutoCloseable {

  static final String LIVE_PATH = "/_tessera/live.js";
  static final String VERSION_PATH = "/_tessera/version";
  private static final long QUIET_MILLIS = 100;
  private static final String LIVE_SCRIPT =
      """
      const version = new URL(import.meta.url).searchParams.get("v");
      setInterval(async () => {
        try {
          const response = await fetch("/_tessera/version", { cache: "no-store" });
          if ((await response.text()) !== version) location.reload();
        } catch {}
      }, 700);
      """;

  /// A build being served, with the route of each URL that reaches a page: the route path, the
  /// document URL and the output file.
  private record Snapshot(CompiledSite site, long version, Map<String, String> routes) {
    Snapshot(CompiledSite site, long version) {
      this(site, version, new HashMap<>());
      for (var route : site.pages().keySet()) {
        routes.put(route, route);
        routes.put(Objects.requireNonNull(PageAddress.of(route).documentUri().getPath()), route);
        routes.put(PageAddress.of(route).outputPath().value(), route);
      }
    }
  }

  private final HttpServer server;
  private final AtomicReference<Snapshot> snapshot;
  private final @Nullable WatchService watcher;
  private volatile boolean closed;

  private SitePreviewServer(
      HttpServer server, AtomicReference<Snapshot> snapshot, @Nullable WatchService watcher) {
    this.server = server;
    this.snapshot = snapshot;
    this.watcher = watcher;
  }

  /// Starts a server for `site` on `port`. Pass 0 to pick a free port, then read it with [#port()].
  /// Throws UncheckedIOException if the port cannot be bound.
  public static SitePreviewServer start(CompiledSite site, int port) {
    var snapshot = new AtomicReference<>(new Snapshot(site, 0));
    return new SitePreviewServer(listen(port, snapshot, false), snapshot, null);
  }

  /// Builds the site with `build` and serves it on `port`, then calls `build` again whenever a file
  /// under one of the `sources` directories is created, changed or deleted. Changes arriving within
  /// 100 ms of each other trigger one rebuild. Pages get a small script that reloads them after a
  /// rebuild. A build that throws prints its stack trace to standard error and the last good site
  /// stays up. Java classes are not reloaded, so `build` sees changed content files but not changed
  /// code.
  ///
  /// Throws IllegalArgumentException if a source is not a directory, what the first `build` throws,
  /// and UncheckedIOException if the port cannot be bound or a source cannot be watched.
  public static SitePreviewServer watch(int port, Supplier<CompiledSite> build, Path... sources) {
    return watch(
        port,
        build,
        () -> {},
        failure -> {
          System.err.println("Tessera preview: rebuild failed, serving the last good site");
          failure.printStackTrace();
        },
        sources);
  }

  /// Like [#watch(int, Supplier, Path...)] with notifications for subsequent edits. The callback
  /// runs after the new snapshot is serving or the previous one was retained. Initial build and
  /// startup failures are thrown to the caller.
  public static SitePreviewServer watch(
      int port,
      Supplier<CompiledSite> build,
      Runnable reloaded,
      Consumer<Throwable> failed,
      Path... sources) {
    for (var source : sources) {
      if (!Files.isDirectory(source)) {
        throw new IllegalArgumentException("Not a directory: " + source);
      }
    }
    try {
      var watcher = FileSystems.getDefault().newWatchService();
      try {
        // In particular, don't miss an edit while a slow initial Java build is in progress.
        for (var source : sources) {
          register(watcher, source);
        }
        var snapshot = new AtomicReference<>(new Snapshot(build.get(), 1));
        var server = new SitePreviewServer(listen(port, snapshot, true), snapshot, watcher);
        Thread.ofPlatform()
            .daemon()
            .name("tessera-preview-watch")
            .start(() -> server.rebuildOnChange(watcher, build, reloaded, failed));
        return server;
      } catch (IOException | RuntimeException | Error failure) {
        watcher.close();
        throw failure;
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static HttpServer listen(int port, AtomicReference<Snapshot> snapshot, boolean live) {
    try {
      var httpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
      httpServer.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
      httpServer.createContext("/", exchange -> handleRequest(snapshot.get(), live, exchange));
      httpServer.start();
      return httpServer;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static void register(WatchService watcher, Path root) throws IOException {
    try (var dirs = Files.walk(root)) {
      for (var dir : (Iterable<Path>) dirs.filter(Files::isDirectory)::iterator) {
        dir.register(
            watcher,
            StandardWatchEventKinds.ENTRY_CREATE,
            StandardWatchEventKinds.ENTRY_MODIFY,
            StandardWatchEventKinds.ENTRY_DELETE);
      }
    }
  }

  private void rebuildOnChange(
      WatchService watcher,
      Supplier<CompiledSite> build,
      Runnable reloaded,
      Consumer<Throwable> failed) {
    try {
      while (true) {
        var key = watcher.take();
        do {
          var dir = (Path) key.watchable();
          for (var event : key.pollEvents()) {
            // An overflow names no file, so any directory below may be new.
            var changed = event.context() instanceof Path name ? dir.resolve(name) : dir;
            if (Files.isDirectory(changed)) {
              try {
                register(watcher, changed);
              } catch (IOException | UncheckedIOException e) {
                // Deleted again before it could be watched.
              }
            }
          }
          key.reset();
          key = watcher.poll(QUIET_MILLIS, TimeUnit.MILLISECONDS);
        } while (key != null);
        Runnable outcome;
        try {
          var site = build.get();
          snapshot.updateAndGet(current -> new Snapshot(site, current.version() + 1));
          outcome = reloaded;
        } catch (RuntimeException | Error e) {
          outcome = () -> failed.accept(e);
        }
        if (closed) {
          return;
        }
        try {
          outcome.run();
        } catch (RuntimeException | Error e) {
          e.printStackTrace();
        }
      }
    } catch (InterruptedException | ClosedWatchServiceException e) {
      // Closed by close().
    }
  }

  /// The port the server is listening on.
  public int port() {
    return server.getAddress().getPort();
  }

  /// The URL of the site without a trailing `/`: `http://localhost:<port>`, then its
  /// [CompiledSite#basePath()]. Append a path from the site root, such as `/guide/`.
  public String baseUrl() {
    return "http://localhost:" + port() + snapshot.get().site().basePath();
  }

  /// Stops the server immediately, without waiting for in-flight requests, and stops watching. A
  /// rebuild still running reports nothing.
  @Override
  public void close() {
    closed = true;
    server.stop(0);
    if (watcher != null) {
      try {
        watcher.close();
      } catch (IOException e) {
        throw new UncheckedIOException(e);
      }
    }
  }

  private static void handleRequest(Snapshot snapshot, boolean live, HttpExchange exchange)
      throws IOException {
    var method = exchange.getRequestMethod();
    if (!method.equals("GET") && !method.equals("HEAD")) {
      exchange.getResponseHeaders().set("Allow", "GET, HEAD");
      sendResponse(exchange, 405, "text/plain; charset=utf-8", "405 Method Not Allowed: " + method);
      return;
    }
    var site = snapshot.site();
    var requestPath = exchange.getRequestURI().getPath();
    if (requestPath == null || requestPath.isBlank()) {
      requestPath = "/";
    }
    if (live && requestPath.equals(VERSION_PATH)) {
      sendResponse(exchange, 200, "text/plain; charset=utf-8", Long.toString(snapshot.version()));
      return;
    }
    if (live && requestPath.equals(LIVE_PATH)) {
      sendResponse(exchange, 200, "text/javascript; charset=utf-8", LIVE_SCRIPT);
      return;
    }

    var basePath = site.basePath();
    if (requestPath.equals(basePath)) {
      sendRedirect(exchange, 308, basePath + "/");
      return;
    }
    if (!requestPath.startsWith(basePath + "/")) {
      sendResponse(
          exchange,
          404,
          "text/plain; charset=utf-8",
          "404 Not Found: " + requestPath + "\nThis site is published under " + basePath + "/");
      return;
    }
    requestPath = requestPath.substring(basePath.length());

    site.siteHeaders().forEach(exchange.getResponseHeaders()::add);
    var redirect = site.redirects().get(requestPath);
    if (redirect != null) {
      sendRedirect(exchange, 301, basePath + redirect);
      return;
    }
    var file = site.assets().get(requestPath);
    if (file != null) {
      sendBytes(exchange, 200, file.contentType(), file.content());
      return;
    }
    var route = snapshot.routes().get(requestPath);
    if (route != null) {
      var url = PageAddress.of(route).documentUri();
      if (requestPath.equals(route) && !requestPath.equals(url.getPath())) {
        sendRedirect(exchange, 308, basePath + url.toASCIIString());
      } else {
        sendPage(exchange, snapshot, live, 200, route);
      }
    } else if (site.pages().containsKey(SiteRoute.NOT_FOUND_PATH)) {
      sendPage(exchange, snapshot, live, 404, SiteRoute.NOT_FOUND_PATH);
    } else {
      sendResponse(exchange, 404, "text/plain; charset=utf-8", "404 Not Found: " + requestPath);
    }
  }

  /// Redirects to `target` with the query string of the request.
  private static void sendRedirect(HttpExchange exchange, int status, String target)
      throws IOException {
    var query = exchange.getRequestURI().getRawQuery();
    exchange.getResponseHeaders().set("Location", target + (query == null ? "" : "?" + query));
    respond(exchange, status, new byte[0]);
  }

  private static void sendPage(
      HttpExchange exchange, Snapshot snapshot, boolean live, int status, String route)
      throws IOException {
    var site = snapshot.site();
    site.headers().getOrDefault(route, Map.of()).forEach(exchange.getResponseHeaders()::add);
    var html = Objects.requireNonNull(site.pages().get(route));
    sendResponse(
        exchange,
        status,
        "text/html; charset=utf-8",
        live ? withLiveScript(html, snapshot.version()) : html);
  }

  private static String withLiveScript(String page, long version) {
    var script = "<script type=\"module\" src=\"" + LIVE_PATH + "?v=" + version + "\"></script>";
    var end = page.lastIndexOf("</body>");
    return end < 0 ? page + script : page.substring(0, end) + script + page.substring(end);
  }

  private static void sendResponse(
      HttpExchange exchange, int status, String contentType, String body) throws IOException {
    sendBytes(exchange, status, contentType, body.getBytes(StandardCharsets.UTF_8));
  }

  private static void sendBytes(HttpExchange exchange, int status, String contentType, byte[] body)
      throws IOException {
    exchange.getResponseHeaders().set("Content-Type", contentType);
    respond(exchange, status, body);
  }

  private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
    exchange.getResponseHeaders().set("Cache-Control", "no-store");
    exchange.getResponseHeaders().set("Content-Length", Integer.toString(body.length));
    if (body.length == 0 || exchange.getRequestMethod().equals("HEAD")) {
      exchange.sendResponseHeaders(status, -1);
    } else {
      exchange.sendResponseHeaders(status, body.length);
      exchange.getResponseBody().write(body);
    }
    exchange.close();
  }
}
