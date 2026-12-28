package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.internal.resource.Json;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.site.SiteDefinition;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// The `speculationrules` of a site.
final class SpeculationRules {
  private SpeculationRules() {}

  /// The rules of `site` as JSON, or null for none.
  static @Nullable String of(SiteDefinition site) {
    var action =
        switch (site.linkSpeculation()) {
          case NONE -> null;
          case PREFETCH -> "prefetch";
          case PRERENDER -> "prerender";
        };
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
      var paths = excluded.stream().map(Json::string).collect(Collectors.joining(","));
      where = "{\"and\":[" + where + ",{\"not\":{\"href_matches\":[" + paths + "]}}]}";
    }
    return "{\"" + action + "\":[{\"where\":" + where + ",\"eagerness\":\"moderate\"}]}";
  }

  /// `rules` as a file for a `Speculation-Rules` header to name.
  static Asset asset(String rules, String assetBase) {
    return new Asset(
        OutputPath.of(PageResources.hashedPath(assetBase, "speculation", rules, ".json")),
        "application/speculationrules+json",
        rules.getBytes(StandardCharsets.UTF_8));
  }
}
