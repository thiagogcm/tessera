package dev.nthings.tessera.page;

import com.google.errorprone.annotations.CheckReturnValue;
import java.net.URI;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/// Search engine settings, independent of the site's internal search. Link previews come from the
/// [SocialMeta][dev.nthings.tessera.document.components.SocialMeta] component.
@CheckReturnValue
public final class SeoMetadata {
  private final @Nullable URI canonicalUrl;
  private final boolean index;
  private final boolean follow;
  private final boolean sitemap;
  private final @Nullable LocalDate lastModified;

  private SeoMetadata(
      @Nullable URI canonicalUrl,
      boolean index,
      boolean follow,
      boolean sitemap,
      @Nullable LocalDate lastModified) {
    this.canonicalUrl = canonicalUrl;
    this.index = index;
    this.follow = follow;
    this.sitemap = sitemap;
    this.lastModified = lastModified;
  }

  public static SeoMetadata defaults() {
    return new SeoMetadata(null, true, true, true, null);
  }

  public SeoMetadata withCanonicalUrl(URI url) {
    if (!("https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme()))
        || url.getHost() == null
        || url.getRawUserInfo() != null
        || url.getRawFragment() != null) {
      throw new IllegalArgumentException(
          "Canonical URL must be an absolute http(s) URL without user info or a fragment: " + url);
    }
    return new SeoMetadata(url, index, follow, sitemap, lastModified);
  }

  public SeoMetadata withNoIndex() {
    return new SeoMetadata(canonicalUrl, false, follow, sitemap, lastModified);
  }

  public SeoMetadata withNoFollow() {
    return new SeoMetadata(canonicalUrl, index, false, sitemap, lastModified);
  }

  public SeoMetadata withoutSitemap() {
    return new SeoMetadata(canonicalUrl, index, follow, false, lastModified);
  }

  public SeoMetadata withLastModified(LocalDate date) {
    return new SeoMetadata(canonicalUrl, index, follow, sitemap, date);
  }

  public @Nullable URI canonicalUrl() {
    return canonicalUrl;
  }

  public @Nullable LocalDate lastModified() {
    return lastModified;
  }

  public boolean indexable() {
    return index;
  }

  public boolean followLinks() {
    return follow;
  }

  public boolean includeInSitemap() {
    return sitemap && index;
  }
}
