package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.asset.OutputPath;
import dev.nthings.tessera.internal.foundation.BasePath;
import dev.nthings.tessera.internal.resource.Json;
import dev.nthings.tessera.internal.resource.PageResources;
import dev.nthings.tessera.site.SiteDefinition;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/// The `speculationrules` of a site. A page holds them inline, unless it mounts a bundle: its
/// content security policy then allows no inline rules, so a header names them in a file.
///
/// - `json`: the rules, or null for none.
/// - `file`: the rules as a file, or null when no page needs one.
record SpeculationRules(@Nullable String json, @Nullable Asset file, BasePath basePath) {

  static SpeculationRules of(
      SiteDefinition site, List<SitePage> pages, String assetBase, BasePath basePath) {
    var json = json(site, basePath);
    var bundled = pages.stream().anyMatch(SpeculationRules::mountsBundle);
    return new SpeculationRules(
        json, json != null && bundled ? asset(json, assetBase) : null, basePath);
  }

  private static boolean mountsBundle(SitePage page) {
    return page.prepared().mounts().script() != null;
  }

  /// The rules `page` holds in its HTML, or null for none.
  @Nullable String inline(SitePage page) {
    return mountsBundle(page) ? null : json;
  }

  /// The headers of a written page, which name the file when the page has a policy.
  Map<String, String> headers(Map<String, String> policy) {
    if (file == null || policy.isEmpty()) {
      return policy;
    }
    var headers = new LinkedHashMap<>(policy);
    headers.put("Speculation-Rules", '"' + basePath.url(file.path().value()) + '"');
    return headers;
  }

  private static @Nullable String json(SiteDefinition site, BasePath basePath) {
    var action =
        switch (site.linkSpeculation()) {
          case NONE -> null;
          case PREFETCH -> "prefetch";
          case PRERENDER -> "prerender";
        };
    if (action == null) {
      return null;
    }
    var where = "{\"href_matches\":" + Json.string(basePath.url("/*")) + "}";
    var excluded = new LinkedHashSet<>(site.dynamicRoutes());
    site.redirects()
        .forEach((from, to) -> {
          if (site.dynamicRoutes().contains(to)) {
            excluded.add(from);
          }
        });
    if (!excluded.isEmpty()) {
      // Host paths have no URL pattern syntax, and a pattern without a query matches every query.
      var paths =
          excluded.stream().map(basePath::url).map(Json::string).collect(Collectors.joining(","));
      where = "{\"and\":[" + where + ",{\"not\":{\"href_matches\":[" + paths + "]}}]}";
    }
    return "{\"" + action + "\":[{\"where\":" + where + ",\"eagerness\":\"moderate\"}]}";
  }

  private static Asset asset(String rules, String assetBase) {
    return new Asset(
        OutputPath.of(PageResources.hashedPath(assetBase, "speculation", rules, ".json")),
        "application/speculationrules+json",
        rules.getBytes(StandardCharsets.UTF_8));
  }
}
