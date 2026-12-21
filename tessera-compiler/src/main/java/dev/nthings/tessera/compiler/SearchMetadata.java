package dev.nthings.tessera.compiler;

import com.google.errorprone.annotations.CheckReturnValue;
import java.util.List;
import java.util.Objects;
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

  public SearchMetadata description(String text) {
    return new SearchMetadata(title, text, category, keywords, included);
  }

  public SearchMetadata category(String name) {
    if (name.isBlank()) {
      throw new IllegalArgumentException("Search category cannot be blank");
    }
    return new SearchMetadata(title, description, name, keywords, included);
  }

  public SearchMetadata keywords(List<String> terms) {
    return new SearchMetadata(title, description, category, terms, included);
  }

  public SearchMetadata excluded() {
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

  @Override
  public boolean equals(@Nullable Object other) {
    return other instanceof SearchMetadata that
        && title.equals(that.title)
        && Objects.equals(description, that.description)
        && Objects.equals(category, that.category)
        && keywords.equals(that.keywords)
        && included == that.included;
  }

  @Override
  public int hashCode() {
    return Objects.hash(title, description, category, keywords, included);
  }
}
