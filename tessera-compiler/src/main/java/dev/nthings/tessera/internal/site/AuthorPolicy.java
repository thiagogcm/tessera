package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.diagnostic.Diagnostic;
import dev.nthings.tessera.diagnostic.Diagnostic.Severity;
import dev.nthings.tessera.diagnostic.Location;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

/// The content security policy a site sets in its own headers, which replaces the one the compiler
/// writes for a page with a bundle. A browser enforces every policy it receives, so sending both
/// would block whatever either of them leaves out.
///
/// - `value`: the header value, or empty when the site sets no policy.
record AuthorPolicy(Optional<String> value) {
  private static final String HEADER = "Content-Security-Policy";

  static AuthorPolicy of(Map<String, String> siteHeaders) {
    return new AuthorPolicy(
        siteHeaders.entrySet().stream()
            .filter(header -> header.getKey().equalsIgnoreCase(HEADER))
            .map(Map.Entry::getValue)
            .reduce((first, second) -> first + "," + second));
  }

  /// `pageHeaders` without the compiler's policy when the site sets its own.
  Map<String, String> replaceIn(Map<String, String> pageHeaders) {
    if (value.isEmpty() || !pageHeaders.containsKey(HEADER)) {
      return pageHeaders;
    }
    var headers = new LinkedHashMap<>(pageHeaders);
    headers.remove(HEADER);
    return headers;
  }

  /// Warns once when the policy stops the bundles that `pages` mount.
  void validate(List<SitePage> pages, List<Diagnostic> diagnostics) {
    if (value.isEmpty() || allowsWasm(value.get())) {
      return;
    }
    var mounting =
        pages.stream().filter(page -> page.prepared().mounts().script() != null).toList();
    if (mounting.isEmpty()) {
      return;
    }
    var others = mounting.size() - 1;
    diagnostics.add(
        new Diagnostic(
            "wasm-policy",
            "The site's Content-Security-Policy blocks WebAssembly, so the browser bundle on route \""
                + mounting.getFirst().path()
                + "\""
                + (others == 0 ? "" : " and on " + others + " more")
                + " cannot start",
            "Add 'wasm-unsafe-eval' to script-src in the policy passed to withHeaders.",
            Location.ROOT,
            null,
            Severity.WARNING));
  }

  /// Whether every policy in the comma-separated `header` lets a page compile WebAssembly.
  private static boolean allowsWasm(String header) {
    return Stream.of(header.toLowerCase(Locale.ROOT).split(","))
        .allMatch(policy -> {
          var directives = new LinkedHashMap<String, List<String>>();
          for (var directive : policy.split(";")) {
            var words = List.of(directive.strip().split("\\s+"));
            // The browser ignores a repeated directive.
            directives.putIfAbsent(words.getFirst(), words.subList(1, words.size()));
          }
          var sources = directives.getOrDefault("script-src", directives.get("default-src"));
          return sources == null
              || sources.contains("'wasm-unsafe-eval'")
              || sources.contains("'unsafe-eval'");
        });
  }
}
