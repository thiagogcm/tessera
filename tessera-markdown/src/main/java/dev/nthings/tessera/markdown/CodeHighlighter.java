package dev.nthings.tessera.markdown;

import dev.nthings.tessera.core.IntoElement;
import java.util.Optional;

/// Renders a complete code block during Markdown parsing. Return [Optional#empty()] to use
/// Tessera's built-in code block. The returned element must remain usable after parsing.
@FunctionalInterface
public interface CodeHighlighter {
  /// Receives the source without its final line break and the lowercase language identifier.
  Optional<IntoElement> highlight(String code, String language);
}
