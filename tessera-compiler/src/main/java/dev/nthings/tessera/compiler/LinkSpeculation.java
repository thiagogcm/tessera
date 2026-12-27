package dev.nthings.tessera.compiler;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// Same-site speculation through declarative Speculation Rules. Links are prefetched or prerendered
/// on hover or pointer-down (`moderate` eagerness). Links to the endpoints of
/// [SiteDefinition#withDynamicRoutes(String...)] are left out, because requesting one may have an
/// effect, such as signing the visitor out.
public enum LinkSpeculation {
  /// Emits no speculation rules.
  NONE(null),
  /// Prefetches same-site links with `moderate` eagerness.
  PREFETCH("prefetch"),
  /// Prerenders same-site links with `moderate` eagerness.
  PRERENDER("prerender");

  private final @Nullable String action;

  LinkSpeculation(@Nullable String action) {
    this.action = action;
  }

  /// The rules of `site` as JSON, or null for none.
  @Nullable String rules(SiteDefinition site) {
    if (action == null) {
      return null;
    }
    var where = "{\"href_matches\":\"/*\"}";
    var excluded = new LinkedHashSet<>(site.dynamicRoutes());
    site.redirects()
        .forEach((from, to) -> {
          if (site.dynamicRoutes().contains(to)) {
            excluded.add(from);
          }
        });
    if (!excluded.isEmpty()) {
      // Host paths have no URL pattern syntax, and a pattern without a query matches every query.
      var paths = excluded.stream().map(SiteArtifacts::json).collect(Collectors.joining(","));
      where = "{\"and\":[" + where + ",{\"not\":{\"href_matches\":[" + paths + "]}}]}";
    }
    return "{\"" + action + "\":[{\"where\":" + where + ",\"eagerness\":\"moderate\"}]}";
  }

  /// `rules` as a file for a `Speculation-Rules` header to name.
  static Asset asset(String rules, String assetBase) {
    return new Asset(
        OutputPath.of(HtmlWriter.hashedPath(assetBase, "speculation", rules, ".json")),
        "application/speculationrules+json",
        rules.getBytes(StandardCharsets.UTF_8));
  }
}
