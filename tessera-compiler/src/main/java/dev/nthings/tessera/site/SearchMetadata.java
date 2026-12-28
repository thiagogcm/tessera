package dev.nthings.tessera.site;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// Labels and terms shared by the generated search index and the fallback palette.
@CheckReturnValue
public final class SearchMetadata {
  private final String title;
  private final @Nullable String description;
  private final @Nullable String category;
  private final List<String> keywords;
  private final boolean included;

  private SearchMetadata(
      String title,
      @Nullable String description,
      @Nullable String category,
      List<String> keywords,
      boolean included) {
    this.title = title;
    this.description = description;
    this.category = category;
    this.keywords = List.copyOf(keywords);
    this.included = included;
  }

  public static SearchMetadata of(String title) {
    return new SearchMetadata(title, null, null, List.of(), true);
  }

  public SearchMetadata withDescription(String text) {
    return new SearchMetadata(title, text, category, keywords, included);
  }

  public SearchMetadata withCategory(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Search category cannot be blank");
    }
    return new SearchMetadata(title, description, name, keywords, included);
  }

  /// Replaces the search terms in order. Pass no terms to clear the list.
  public SearchMetadata withKeywords(String... terms) {
    return withKeywords(List.of(terms));
  }

  /// Replaces the search terms with a snapshot of the supplied list.
  public SearchMetadata withKeywords(List<String> terms) {
    return new SearchMetadata(title, description, category, terms, included);
  }

  public SearchMetadata withExcluded() {
    return new SearchMetadata(title, description, category, keywords, false);
  }

  public String title() {
    return title;
  }

  public @Nullable String description() {
    return description;
  }

  public @Nullable String category() {
    return category;
  }

  public List<String> keywords() {
    return keywords;
  }

  public boolean included() {
    return included;
  }
}
