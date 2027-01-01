package dev.nthings.tessera.asset;

import java.util.Objects;
import java.util.regex.Pattern;

/// How a compilation packages the files it generates: stylesheet, page scripts, vendored modules
/// and Wasm bundles. [Inline] puts them all in the page; [External] publishes them beside it.
public sealed interface OutputMode permits OutputMode.Inline, OutputMode.External {

  /// Inline output for a standalone page: one HTML document that holds every file Tessera
  /// generates, so `CompiledPage.assets()` is empty. The stylesheet is a `<style>` element, each
  /// page script an inline `<script type="module">`, each vendored module a `data:` URL in the
  /// import map, and each Wasm bundle compressed text at the end of `<body>`. URLs the author
  /// writes stay as written.
  ///
  /// The page needs a policy that allows inline scripts and `data:` and `blob:` modules, which
  /// `CompiledPage.headers()` declares. That policy protects less against script injection than the
  /// one of external output, so serve the page isolated, such as in a sandboxed frame.
  ///
  /// A site shares its files between pages, so a site compilation rejects this mode.
  record Inline() implements OutputMode {
    private static final Inline INSTANCE = new Inline();
  }

  /// How external site styles are published. ROUTE adds at most one stylesheet per page to the
  /// shared base, keeping the cascade order. A standalone document always has one stylesheet.
  enum Stylesheets {
    SHARED,
    ROUTE
  }

  /// External output: the page links `<assetBase>/styles/main-<hash>.css` from `<head>` and loads
  /// each page script from `<assetBase>/scripts/<sanitized id>-<hash>.js`. Vendored modules publish
  /// under `<assetBase>/modules/`, dedicated workers under `<assetBase>/workers/` and Wasm bundles
  /// under `<assetBase>/wasm/`. Hashes derive from the content, so a changed file is never served
  /// stale from a cache. Every file is returned as an [Asset], which the caller must publish at its
  /// path.
  ///
  /// `assetBase` must be an [OutputPath] such as `/assets` whose segments hold only ASCII letters,
  /// digits, `.`, `_` and `-`, so every generated URL reads the same in HTML, CSS and `_headers`. A
  /// trailing slash is removed, so the root path `/` becomes `""`. Throws IllegalArgumentException
  /// otherwise.
  record External(String assetBase, Stylesheets stylesheets) implements OutputMode {
    private static final Pattern URL_SAFE = Pattern.compile("(?:/[A-Za-z0-9._-]+)*");

    public External {
      Objects.requireNonNull(stylesheets);
      assetBase = OutputPath.of(assetBase).value();
      if (assetBase.endsWith("/")) {
        assetBase = assetBase.substring(0, assetBase.length() - 1);
      }
      if (!URL_SAFE.matcher(assetBase).matches()) {
        throw new IllegalArgumentException("Asset base must be URL-safe: " + assetBase);
      }
    }
  }

  /// Returns inline output mode.
  static Inline inline() {
    return Inline.INSTANCE;
  }

  /// Returns external output mode under `assetBase`.
  static External external(String assetBase) {
    return external(assetBase, Stylesheets.SHARED);
  }

  /// Returns external output with an explicit stylesheet policy for multi-page sites.
  static External external(String assetBase, Stylesheets stylesheets) {
    return new External(assetBase, stylesheets);
  }
}
