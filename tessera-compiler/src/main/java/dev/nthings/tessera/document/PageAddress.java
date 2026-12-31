package dev.nthings.tessera.document;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.internal.foundation.BasePath;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/// Where a page is published: its normalized route path, its browser URL, and, when the site has a
/// base URL, its absolute URL. Site compilation gives every route's document callbacks an address
/// through [DocumentContext#address()], so a shared layout can build absolute links or mark the
/// current navigation entry without receiving the path as a parameter.
///
/// The route path is normalized like a site route: it is trimmed, gains a leading `/`, and loses
/// one trailing `/` except on the root. Directory routes publish at a URL ending in `/`; routes
/// ending in `.html` keep their path.
///
/// | Route path | [#documentUri()] | [#absoluteUrl()] under `https://example.com/docs` |
/// | --- | --- | --- |
/// | `/` | `/` | `https://example.com/docs/` |
/// | `/guide` | `/guide/` | `https://example.com/docs/guide/` |
/// | `/about.html` | `/about.html` | `https://example.com/docs/about.html` |
public final class PageAddress {

  private static final Pattern DOT = Pattern.compile("%2e", Pattern.CASE_INSENSITIVE);

  /// Segments that read the same in every place a URL is written, none of them `.` or `..`.
  private static final Pattern BASE_PATH =
      Pattern.compile("(?:/(?!\\.{1,2}(?:/|$))[A-Za-z0-9._~-]+)*/?");

  private final String routePath;
  private final URI documentUri;

  private final BasePath basePath;
  private final @Nullable URI absoluteUrl;

  private PageAddress(String routePath, @Nullable URI baseUrl) {
    this.routePath = normalize(routePath);
    this.documentUri = documentUriOf(this.routePath);
    this.basePath = BasePath.of(baseUrl);
    this.absoluteUrl = baseUrl == null ? null : published(baseUrl, documentUri);
  }

  /// The address of the route at `routePath`, without an absolute URL. Throws
  /// IllegalArgumentException if `routePath` is blank or not a valid URL path.
  public static PageAddress of(String routePath) {
    return new PageAddress(routePath, null);
  }

  /// Returns this address published under `baseUrl`, such as `https://example.com` or
  /// `https://example.com/docs`. A trailing `/` on the base URL is ignored. Throws
  /// IllegalArgumentException unless `baseUrl` is an absolute `http` or `https` URL with a host and
  /// no user info, query, or fragment, whose path segments hold only letters, digits and `_~.-`.
  @CheckReturnValue
  public PageAddress withBaseUrl(URI baseUrl) {
    var scheme = baseUrl.getScheme();
    if (scheme == null
        || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
        || baseUrl.getHost() == null
        || baseUrl.getRawUserInfo() != null
        || !BASE_PATH.matcher(Objects.requireNonNullElse(baseUrl.getRawPath(), "")).matches()
        || baseUrl.getRawQuery() != null
        || baseUrl.getRawFragment() != null) {
      throw new IllegalArgumentException(
          "Base URL must be an absolute http(s) URL such as https://example.com: " + baseUrl);
    }
    return new PageAddress(routePath, baseUrl);
  }

  /// The normalized route path, such as `/guide`.
  public String routePath() {
    return routePath;
  }

  /// The browser URL of the page relative to the site root, such as `/guide/`. Write links this
  /// way: the compiler adds the path of the base URL.
  public URI documentUri() {
    return documentUri;
  }

  /// The path of the file that holds the page, such as `/guide/index.html`.
  public OutputPath outputPath() {
    if (routePath.endsWith(".html")) {
      return OutputPath.of(routePath);
    }
    return OutputPath.of(routePath.equals("/") ? "/index.html" : routePath + "/index.html");
  }

  /// The absolute URL of the page, such as `https://example.com/guide/`, or empty when the site has
  /// no base URL.
  public Optional<URI> absoluteUrl() {
    return Optional.ofNullable(absoluteUrl);
  }

  /// The absolute URL that `reference`, written as it would appear on this page, leads to. One that
  /// starts with `/` starts at the site root, so `/og.png` gives `https://example.com/docs/og.png`.
  /// Empty for a relative reference when the site has no base URL.
  public Optional<URI> absoluteUrl(URI reference) {
    if (reference.isAbsolute()) {
      return Optional.of(reference);
    }
    if (absoluteUrl == null) {
      return Optional.empty();
    }
    return Optional.of(
        reference.getRawAuthority() == null && reference.toString().startsWith("/")
            ? published(absoluteUrl, reference)
            : absoluteUrl.resolve(reference));
  }

  /// Whether `href`, written as it would appear on this page, links to this page. The link is
  /// resolved against [#documentUri()] the way browsers and site link validation resolve it: the
  /// query and fragment are ignored, `index.html` names its directory, and `/guide` matches the
  /// `/guide/` page. An absolute link matches only when it has the origin of [#absoluteUrl()]. A
  /// reference with only a query or fragment, such as `#install`, stays on this page. A malformed
  /// `href` does not match.
  public boolean isCurrent(String href) {
    URI reference;
    try {
      reference = new URI(href);
    } catch (URISyntaxException e) {
      return false;
    }
    var local = resolvePath(reference);
    if (local.isEmpty()) {
      return false;
    }
    var path = directoryOfIndex(local.orElseThrow());
    var current = directoryOfIndex(Objects.requireNonNull(documentUri.getPath()));
    return path.equals(current) || (path + "/").equals(current);
  }

  /// The directory URL that serves `path` when it names an index file, otherwise `path`.
  private static String directoryOfIndex(String path) {
    return path.endsWith("/index.html")
        ? path.substring(0, path.length() - "index.html".length())
        : path;
  }

  /// Resolves a reference to the decoded path it names in this site, from the site root, ignoring
  /// the query and fragment. It is empty for a reference that leaves the site. One with an
  /// authority is in the site when it has the scheme, host and effective port of a configured base
  /// URL, and the path of that URL.
  public Optional<String> resolvePath(URI reference) {
    var rawPath = Objects.requireNonNullElse(reference.getRawPath(), "");
    if (reference.isAbsolute() || reference.getRawAuthority() != null) {
      if (absoluteUrl == null || !sameOrigin(absoluteUrl.resolve(reference), absoluteUrl)) {
        return Optional.empty();
      }
      return withinSite(rawPath.isEmpty() ? "/" : rawPath);
    }
    if (rawPath.isEmpty()) {
      return Optional.of(Objects.requireNonNull(documentUri.getPath()));
    }
    var page = documentUri.toString();
    var directory = page.substring(0, page.lastIndexOf('/') + 1);
    return withinSite(basePath.value() + (rawPath.startsWith("/") ? rawPath : directory + rawPath));
  }

  /// The decoded path from the site root of `rawPath`, which starts at the root of the origin, or
  /// empty when it is outside the site.
  private Optional<String> withinSite(String rawPath) {
    var path = withoutDots(rawPath);
    var root = basePath.value();
    if (path.equals(root)) {
      return Optional.of("/");
    }
    return path.startsWith(root + "/")
        ? Optional.of(path.substring(root.length()))
        : Optional.empty();
  }

  /// `rootRelative`, which starts at the site root, as an absolute URL.
  private URI published(URI base, URI rootRelative) {
    return URI.create(
        base.resolve(basePath.value() + rootRelative.toASCIIString()).toASCIIString());
  }

  private static boolean sameOrigin(URI a, URI b) {
    return a.getScheme() != null
        && a.getScheme().equalsIgnoreCase(b.getScheme())
        && a.getHost() != null
        && a.getHost().equalsIgnoreCase(b.getHost())
        && effectivePort(a) == effectivePort(b);
  }

  private static int effectivePort(URI uri) {
    if (uri.getPort() >= 0) {
      return uri.getPort();
    }
    return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
  }

  /// The absolute `rawPath` decoded, without its `.` and `..` segments, as browsers resolve them. A
  /// `..` that climbs above the root is dropped. Empty segments stay: `/a//b` is not `/a/b`.
  private static String withoutDots(String rawPath) {
    var segments = new ArrayList<String>();
    var directory = false;
    for (var segment : rawPath.substring(1).split("/", -1)) {
      var name = DOT.matcher(segment).replaceAll(".");
      directory = name.equals(".") || name.equals("..");
      if (!directory) {
        segments.add(segment);
      } else if (name.equals("..") && !segments.isEmpty()) {
        segments.removeLast();
      }
    }
    if (directory) {
      segments.add("");
    }
    return Objects.requireNonNull(
        URI.create("http://localhost/" + String.join("/", segments)).getPath());
  }

  private static String normalize(String rawPath) {
    if (rawPath.isBlank()) {
      throw new IllegalArgumentException("Route path cannot be blank");
    }
    var path = rawPath.trim();
    if (!path.startsWith("/")) {
      path = "/" + path;
    }
    if (path.length() > 1 && path.endsWith("/")) {
      path = path.substring(0, path.length() - 1);
    }
    return path;
  }

  private static URI documentUriOf(String routePath) {
    var documentPath =
        routePath.endsWith(".html") || routePath.endsWith("/") ? routePath : routePath + "/";
    try {
      return new URI(null, null, documentPath, null);
    } catch (URISyntaxException e) {
      throw new IllegalArgumentException("Invalid route path: " + routePath, e);
    }
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof PageAddress address
        && routePath.equals(address.routePath)
        && Objects.equals(absoluteUrl, address.absoluteUrl);
  }

  @Override
  public int hashCode() {
    return Objects.hash(routePath, absoluteUrl);
  }

  @Override
  public String toString() {
    return absoluteUrl != null ? absoluteUrl.toString() : documentUri.toString();
  }
}
