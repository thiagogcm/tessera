package dev.nthings.tessera.page;

import org.jspecify.annotations.Nullable;

/// A payload inside the HTML of a page.
///
/// - `page`: the output path of the page, or null for a standalone document.
/// - `bytes`: the size of the body as written, after HTML escaping or gzip and Base64 encoding,
///   without the surrounding tags.
/// - `sourceBytes`: the size of the original resource or generated text before that encoding. An
///   import map includes its module URLs.
///
/// Trusted raw HTML stays opaque.
public record EmbeddedResource(
    @Nullable String page, Kind kind, String name, long bytes, long sourceBytes) {

  /// What a payload holds.
  public enum Kind {
    STYLE,
    SCRIPT,
    WASM
  }
}
