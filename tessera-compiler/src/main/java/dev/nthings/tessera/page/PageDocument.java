package dev.nthings.tessera.page;

import com.google.errorprone.annotations.CheckReturnValue;
import dev.nthings.tessera.core.Content;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// An HTML document to compile with [Compiler][dev.nthings.tessera.compiler.Compiler]: its BCP 47
/// `lang` [Locale], its `<title>`, the content of its `<body>`, and its page metadata. Create one
/// with [#of(String, Content)] (defaulting to [Locale#ENGLISH]) and refine it with the `with`
/// methods, each of which returns a new document.
///
/// - [#withLang(Locale)] sets `<html lang>`.
/// - [#withDescription(String)] emits `<meta name="description">` and feeds `search-index.json` and
///   [SiteNavigation][dev.nthings.tessera.site.SiteNavigation] search items.
/// - [#withSeo(SeoMetadata)] configures search engines. With a base URL the canonical URL defaults
///   to the route's absolute URL.
///
/// The theme and output mode belong to the compiler, not the document.
///
/// - `description`: a short summary of the page, or `null`; blank values are rejected
public final class PageDocument {
  private final Locale lang;
  private final String title;
  private final Content body;
  private final @Nullable String description;
  private final SeoMetadata seo;

  private PageDocument(
      Locale lang, String title, Content body, @Nullable String description, SeoMetadata seo) {
    if (lang.toLanguageTag().equals("und")) {
      throw new IllegalArgumentException("Document language locale must specify a language");
    }
    if (description != null && description.isBlank()) {
      throw new IllegalArgumentException("Document description cannot be blank");
    }
    this.lang = Objects.requireNonNull(lang);
    this.title = Objects.requireNonNull(title);
    this.body = Objects.requireNonNull(body);
    this.description = description;
    this.seo = Objects.requireNonNull(seo);
  }

  /// Creates an English document whose body is `body`.
  public static PageDocument of(String title, Content body) {
    return new PageDocument(Locale.ENGLISH, title, body, null, SeoMetadata.defaults());
  }

  /// Returns a copy of this document titled `title`.
  @CheckReturnValue
  public PageDocument withTitle(String title) {
    return new PageDocument(lang, title, body, description, seo);
  }

  /// Returns a copy of this document whose body is `body`.
  @CheckReturnValue
  public PageDocument withBody(Content body) {
    return new PageDocument(lang, title, body, description, seo);
  }

  /// Returns a copy of this document with `lang`. Throws IllegalArgumentException if `lang` has no
  /// language.
  @CheckReturnValue
  public PageDocument withLang(Locale lang) {
    return new PageDocument(lang, title, body, description, seo);
  }

  /// Returns a copy of this document with `description`, a short summary of the page for search
  /// engines, link previews, and site search. Throws IllegalArgumentException if `description` is
  /// blank.
  @CheckReturnValue
  public PageDocument withDescription(String description) {
    return new PageDocument(lang, title, body, Objects.requireNonNull(description), seo);
  }

  /// Replaces the search engine settings.
  @CheckReturnValue
  public PageDocument withSeo(SeoMetadata seo) {
    return new PageDocument(lang, title, body, description, seo);
  }

  public Locale lang() {
    return lang;
  }

  public String title() {
    return title;
  }

  public Content body() {
    return body;
  }

  public @Nullable String description() {
    return description;
  }

  public SeoMetadata seo() {
    return seo;
  }
}
