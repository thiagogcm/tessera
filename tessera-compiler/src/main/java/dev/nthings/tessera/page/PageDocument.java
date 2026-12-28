package dev.nthings.tessera.page;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.DocumentContent;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// An HTML document to compile with [Compiler][dev.nthings.tessera.compiler.Compiler]: its BCP 47
/// `lang` [Locale], its `<title>`, the content of its `<body>`, and its page metadata. Create one
/// with [#of(String, DocumentContent)] (defaulting to [Locale#ENGLISH]) and refine it with the
/// `with` methods, each of which returns a new document.
///
/// - [#withLang(Locale)] sets `<html lang>`.
/// - [#withDescription(String)] emits `<meta name="description">` and feeds `search-index.json` and
///   [SiteNavigation][dev.nthings.tessera.site.SiteNavigation] search items.
/// - [#withSeo(SeoMetadata)] configures search engines and social previews. With a base URL the
///   canonical URL defaults to the route's absolute URL.
///
/// The theme and output mode belong to the compiler, not the document.
///
/// - `description`: a short summary of the page, or `null`; blank values are rejected
public final class PageDocument {
  private final Locale lang;
  private final String title;
  private final DocumentContent bodyRoot;
  private final @Nullable String description;
  private final SeoMetadata seo;

  private PageDocument(
      Locale lang,
      String title,
      DocumentContent bodyRoot,
      @Nullable String description,
      SeoMetadata seo) {
    if (lang.toLanguageTag().equals("und")) {
      throw new IllegalArgumentException("Document language locale must specify a language");
    }
    if (description != null && description.isBlank()) {
      throw new IllegalArgumentException("Document description cannot be blank");
    }
    this.lang = Objects.requireNonNull(lang);
    this.title = Objects.requireNonNull(title);
    this.bodyRoot = Objects.requireNonNull(bodyRoot);
    this.description = description;
    this.seo = Objects.requireNonNull(seo);
  }

  /// Creates an English document whose body is `bodyRoot`.
  public static PageDocument of(String title, DocumentContent bodyRoot) {
    return new PageDocument(Locale.ENGLISH, title, bodyRoot, null, SeoMetadata.defaults());
  }

  /// Returns a copy of this document with `lang`. Throws IllegalArgumentException if `lang` has no
  /// language.
  @CheckReturnValue
  public PageDocument withLang(Locale lang) {
    return new PageDocument(lang, title, bodyRoot, description, seo);
  }

  /// Returns a copy of this document with `description`, a short summary of the page for search
  /// engines, link previews, and site search. Throws IllegalArgumentException if `description` is
  /// blank.
  @CheckReturnValue
  public PageDocument withDescription(String description) {
    return new PageDocument(lang, title, bodyRoot, Objects.requireNonNull(description), seo);
  }

  /// Replaces search engine and social preview settings.
  @CheckReturnValue
  public PageDocument withSeo(SeoMetadata seo) {
    return new PageDocument(lang, title, bodyRoot, description, seo);
  }

  public Locale lang() {
    return lang;
  }

  public String title() {
    return title;
  }

  public DocumentContent bodyRoot() {
    return bodyRoot;
  }

  public @Nullable String description() {
    return description;
  }

  public SeoMetadata seo() {
    return seo;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof PageDocument that
            && Objects.equals(lang, that.lang)
            && Objects.equals(title, that.title)
            && Objects.equals(bodyRoot, that.bodyRoot)
            && Objects.equals(description, that.description)
            && seo.equals(that.seo));
  }

  @Override
  public int hashCode() {
    return Objects.hash(lang, title, bodyRoot, description, seo);
  }
}
