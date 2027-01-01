package dev.nthings.tessera.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.diagnostic.Diagnostic;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/// Immutable output of one page: its HTML document, its stylesheet text, and the files the HTML
/// refers to. `css` is always present. `assets` holds the stylesheet, scripts and Wasm bundles of
/// external output, and is empty for inline output, whose HTML holds them. Publish every asset at
/// its path and apply `headers` to the HTML response. `bundles` names the browser applications the
/// page mounts, `workers` the published workers it declares, and `embedded` the payloads its HTML
/// holds; [#sizes()] measures them with the files. `warnings` holds editorial diagnostics for this
/// page, in reporting order.
public record CompiledPage(
    String html,
    String css,
    List<Asset> assets,
    Map<String, String> headers,
    List<PublishedBundle> bundles,
    List<PublishedWorker> workers,
    List<EmbeddedResource> embedded,
    List<Diagnostic> warnings) {

  public CompiledPage {
    Objects.requireNonNull(html);
    Objects.requireNonNull(css);
    assets = List.copyOf(assets);
    bundles = List.copyOf(bundles);
    workers = List.copyOf(workers);
    embedded = List.copyOf(embedded);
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

  /// The published bytes of this page and its assets. The HTML has no path, because the caller
  /// chooses where to write it.
  public PublicationSizes sizes() {
    var files = new ArrayList<PublicationSizes.File>();
    files.add(PublicationSizes.File.page(null, html));
    assets.forEach(asset -> files.add(PublicationSizes.File.asset(asset)));
    return PublicationSizes.of(files, embedded, bundles, workers);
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
