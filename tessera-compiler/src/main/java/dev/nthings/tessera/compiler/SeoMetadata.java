package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.document.components.SocialMeta;
import java.net.URI;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Search engine and link preview settings, independent of the site's internal search.
@CheckReturnValue
public final class SeoMetadata {
  private final @Nullable URI canonicalUrl;
  private final boolean index;
  private final boolean follow;
  private final boolean sitemap;
  private final @Nullable LocalDate lastModified;
  private final @Nullable SocialMeta social;

  private SeoMetadata(
      @Nullable URI canonicalUrl,
      boolean index,
      boolean follow,
      boolean sitemap,
      @Nullable LocalDate lastModified,
      @Nullable SocialMeta social) {
    this.canonicalUrl = canonicalUrl;
    this.index = index;
    this.follow = follow;
    this.sitemap = sitemap;
    this.lastModified = lastModified;
    this.social = social;
  }

  public static SeoMetadata defaults() {
    return new SeoMetadata(null, true, true, true, null, null);
  }

  public SeoMetadata canonicalUrl(URI url) {
    if (!("https".equalsIgnoreCase(url.getScheme()) || "http".equalsIgnoreCase(url.getScheme()))
        || url.getHost() == null
        || url.getRawUserInfo() != null
        || url.getRawFragment() != null) {
      throw new IllegalArgumentException(
          "Canonical URL must be an absolute http(s) URL without user info or a fragment: " + url);
    }
    return new SeoMetadata(url, index, follow, sitemap, lastModified, social);
  }

  public SeoMetadata noIndex() {
    return new SeoMetadata(canonicalUrl, false, follow, sitemap, lastModified, social);
  }

  public SeoMetadata noFollow() {
    return new SeoMetadata(canonicalUrl, index, false, sitemap, lastModified, social);
  }

  public SeoMetadata excludeFromSitemap() {
    return new SeoMetadata(canonicalUrl, index, follow, false, lastModified, social);
  }

  public SeoMetadata lastModified(LocalDate date) {
    return new SeoMetadata(canonicalUrl, index, follow, sitemap, date, social);
  }

  public SeoMetadata social(SocialMeta metadata) {
    return new SeoMetadata(canonicalUrl, index, follow, sitemap, lastModified, metadata);
  }

  public @Nullable URI canonicalUrl() {
    return canonicalUrl;
  }

  public @Nullable LocalDate lastModified() {
    return lastModified;
  }

  public @Nullable SocialMeta social() {
    return social;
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

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof SeoMetadata that
        && index == that.index
        && follow == that.follow
        && sitemap == that.sitemap
        && Objects.equals(canonicalUrl, that.canonicalUrl)
        && Objects.equals(lastModified, that.lastModified)
        && Objects.equals(social, that.social);
  }

  @Override
  public int hashCode() {
    return Objects.hash(canonicalUrl, index, follow, sitemap, lastModified, social);
  }
}
