package dev.nthings.site.content;

import dev.nthings.tessera.core.DocumentContent;
import dev.nthings.tessera.diagnostic.ContentOrigin;
import dev.nthings.tessera.markdown.Markdown;

/// A file as read from its repository. Line numbers and origin stay the same when collecting
/// examples, indexing the document and finally rendering the page.
public record MarkdownSource(ContentOrigin origin, String file, String text) {
  public DocumentContent render(Markdown parser) {
    return parser.withOrigin(origin).parse(file, text).body();
  }
}
