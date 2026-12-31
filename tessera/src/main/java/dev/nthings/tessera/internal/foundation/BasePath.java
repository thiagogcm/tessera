package dev.nthings.tessera.internal.foundation;

import java.net.URI;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Backend-facing: the path a site is published under, such as `/project`, or `""` at the root of
/// its origin. Authors write URLs from the root of the site, and every check reads them so. A
/// backend adds this path as it emits a URL.
public record BasePath(String value) {
  /// A site at the root of its origin, or a page outside any site.
  public static final BasePath NONE = new BasePath("");

  /// The attribute of `<html>` that holds the path when it is not empty.
  public static final String ATTRIBUTE = "data-base-path";

  /// The path of `baseUrl` without its trailing `/`, or [#NONE] without a base URL.
  public static BasePath of(@Nullable URI baseUrl) {
    if (baseUrl == null) {
      return NONE;
    }
    var path = Objects.requireNonNullElse(baseUrl.getRawPath(), "");
    return new BasePath(path.endsWith("/") ? path.substring(0, path.length() - 1) : path);
  }

  public boolean isEmpty() {
    return value.isEmpty();
  }

  /// `url` as the browser needs it: one that starts at the site root gains this path, and any other
  /// stays as it is.
  public String url(String url) {
    return !isEmpty() && url.startsWith("/") && !url.startsWith("//") ? value + url : url;
  }
}
