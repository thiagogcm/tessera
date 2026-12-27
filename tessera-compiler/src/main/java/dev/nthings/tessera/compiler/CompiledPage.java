package dev.nthings.tessera.compiler;

import dev.nthings.tessera.asset.Asset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/// Immutable output of one page: its HTML document, its stylesheet text, and the files the HTML
/// refers to. `css` is always present. `assets` holds the stylesheet, scripts and Wasm bundles of
/// external output, and is empty for inline output, whose HTML holds them. Publish every asset at
/// its path and apply `headers` to the HTML response.
public final class CompiledPage {
  private final String html;
  private final String css;
  private final List<Asset> assets;
  private final Map<String, String> headers;

  CompiledPage(String html, String css, List<Asset> assets, Map<String, String> headers) {
    this.html = Objects.requireNonNull(html);
    this.css = Objects.requireNonNull(css);
    this.assets = List.copyOf(assets);
    this.headers = Map.copyOf(headers);
  }

  public String html() {
    return html;
  }

  public String css() {
    return css;
  }

  public List<Asset> assets() {
    return assets;
  }

  public Map<String, String> headers() {
    return headers;
  }

  @Override
  public boolean equals(@Nullable Object other) {
    return this == other
        || (other instanceof CompiledPage that
            && Objects.equals(html, that.html)
            && Objects.equals(css, that.css)
            && Objects.equals(assets, that.assets)
            && Objects.equals(headers, that.headers));
  }

  @Override
  public int hashCode() {
    return Objects.hash(html, css, assets, headers);
  }
}
