package dev.nthings.tessera.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.diagnostic.Diagnostic;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/// Immutable output of one page: its HTML document, its stylesheet text, and the files the HTML
/// refers to. `css` is always present. `assets` holds the stylesheet, scripts and Wasm bundles of
/// external output, and is empty for inline output, whose HTML holds them. Publish every asset at
/// its path and apply `headers` to the HTML response. `warnings` holds editorial diagnostics for
/// this page, in reporting order.
public record CompiledPage(
    String html,
    String css,
    List<Asset> assets,
    Map<String, String> headers,
    List<Diagnostic> warnings) {

  public CompiledPage {
    Objects.requireNonNull(html);
    Objects.requireNonNull(css);
    assets = List.copyOf(assets);
    warnings = List.copyOf(warnings);
    if (headers.size() <= 1) {
      headers = Map.copyOf(headers);
    } else {
      var ordered = new LinkedHashMap<String, String>();
      headers.forEach((name, value) ->
          ordered.put(Objects.requireNonNull(name), Objects.requireNonNull(value)));
      headers = Collections.unmodifiableMap(ordered);
    }
  }

  @Override
  public String toString() {
    return "CompiledPage[htmlChars="
        + html.length()
        + ", cssChars="
        + css.length()
        + ", assets="
        + assets.size()
        + ", headers="
        + headers.size()
        + "]";
  }
}
