package dev.nthings.tessera.cli.browser;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.PlaywrightException;
import dev.nthings.tessera.cli.protocol.Reply;
import dev.nthings.tessera.publish.SitePreviewServer;
import dev.nthings.tessera.site.CompiledSite;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/// A started engine and the published site it reads from loopback. Pages keep their own options.
record LocalBrowser(Playwright playwright, Browser browser, SitePreviewServer server)
    implements AutoCloseable {

  /// Refuses with the installation command when the engine is not installed.
  static LocalBrowser open(String engine, CompiledSite site) {
    return open(engine, site, List.of());
  }

  static LocalBrowser open(String engine, CompiledSite site, List<String> arguments) {
    var options =
        new Playwright.CreateOptions().setEnv(Map.of("PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD", "1"));
    var playwright = Playwright.create(options);
    try {
      var type = engine.equals("chromium") ? playwright.chromium() : playwright.firefox();
      return new LocalBrowser(
          playwright,
          type.launch(new BrowserType.LaunchOptions().setArgs(arguments)),
          SitePreviewServer.start(site, 0));
    } catch (UncheckedIOException unavailable) {
      playwright.close();
      throw unavailable;
    } catch (PlaywrightException failure) {
      playwright.close();
      var message = String.valueOf(failure.getMessage()).toLowerCase(Locale.ROOT);
      if (!message.contains("executable doesn't exist")) {
        throw failure;
      }
      throw new Refusal(
          Reply.fail(
              4,
              "browser.missing",
              "Install " + engine + " for this Tessera release.",
              List.of(Reply.command("browsers", "install", engine))));
    }
  }

  /// The local URL that a path from the site root follows.
  String siteUrl() {
    return server.baseUrl();
  }

  /// The encoded path from the site root of a URL on this site, or null for a URL elsewhere.
  /// Browsers send characters that [URI] rejects, such as `|`, so the URL is not parsed.
  @Nullable String path(String url) {
    return url.startsWith(siteUrl() + "/")
        ? url.substring(siteUrl().length()).split("[?#]", 2)[0]
        : null;
  }

  /// The decoded form of `path`, which names a route or a published file.
  static String decode(String path) {
    try {
      return String.valueOf(new URI("http://localhost" + path).getPath());
    } catch (URISyntaxException rejected) {
      return path;
    }
  }

  // Closing Playwright closes its browser.
  @Override
  public void close() {
    try (playwright) {
      server.close();
    }
  }
}
