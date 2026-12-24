package dev.nthings.tessera.components;

import static dev.nthings.tessera.core.Elements.li;
import static dev.nthings.tessera.core.Elements.ol;
import static dev.nthings.tessera.core.Elements.ul;

import dev.nthings.tessera.core.IntoElement;
import dev.nthings.tessera.core.TagElement;
import dev.nthings.tessera.css.Tokens;
import java.util.Arrays;
import java.util.List;

/// Spaced `<ul>` and `<ol>` lists that wrap each item in an `<li>`, returned as plain elements you
/// can refine further. See [StepList] for numbered steps and [DescriptionList] for terms.
public final class Lists {

  private Lists() {}

  /// A `<ul>` of plain text `items`.
  public static TagElement bullets(String... items) {
    return spaced(ul(), items(items));
  }

  /// A `<ul>` of `items`, each of which may contain markup.
  public static TagElement bullets(IntoElement... items) {
    return spaced(ul(), items(items));
  }

  /// An `<ol>` of plain text `items`, with tabular numbers.
  public static TagElement numbered(String... items) {
    return spaced(ol(), items(items)).tabularNums();
  }

  /// An `<ol>` of `items`, each of which may contain markup, with tabular numbers.
  public static TagElement numbered(IntoElement... items) {
    return spaced(ol(), items(items)).tabularNums();
  }

  static List<TagElement> items(String... texts) {
    return Arrays.stream(texts).map(text -> li().text(text)).toList();
  }

  static List<TagElement> items(IntoElement... contents) {
    return Arrays.stream(contents).map(content -> li().child(content)).toList();
  }

  private static TagElement spaced(TagElement list, List<TagElement> items) {
    return list.flex().flexCol().gap(Tokens.SPACE_2).px(Tokens.SPACE_5).children(items);
  }
}
