package dev.nthings.site.examples;

import java.util.List;
import org.jspecify.annotations.Nullable;

/// What a name in an example stands for.
///
/// @param kind such as `record` or `static method`
/// @param home the package or the type that declares it
/// @param signature its declaration, with the types that the example gives it
/// @param about the first sentence of its documentation, or no text
/// @param guide the page that explains it, as a link of the documentation, if there is one
/// @param reference where it is declared or documented, if that is public
public record Card(
    String kind,
    String home,
    String signature,
    List<Text> about,
    @Nullable String guide,
    @Nullable Reference reference) {

  /// A piece of text, or of code in a text.
  public record Text(String content, boolean code) {}

  public record Reference(String url, String label) {}
}
