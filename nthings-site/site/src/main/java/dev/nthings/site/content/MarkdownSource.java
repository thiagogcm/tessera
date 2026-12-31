package dev.nthings.site.content;

import module dev.nthings.tessera.compiler;
import module dev.nthings.tessera.markdown;

/// A file as read from its repository. Line numbers and origin stay the same when collecting
/// examples, indexing the document and finally rendering the page.
public record MarkdownSource(ContentOrigin origin, String file, String text) {
  public Content render(Markdown parser) {
    return parser.withOrigin(origin).parse(file, text).body();
  }
}
