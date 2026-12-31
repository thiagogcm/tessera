package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import dev.nthings.tessera.internal.foundation.BasePath;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// What a site adds to a page.
///
/// - `basePath`: the path that every URL of the page starts with once it is written
/// - `preloads`: the font files to load early
/// - `speculationRules`: the inline rules for loading other pages early, or null for none
public record SiteHead(
    BasePath basePath,
    @Nullable Asset icon,
    List<Asset> preloads,
    @Nullable String speculationRules) {
  /// Nothing, for a standalone page.
  static final SiteHead NONE = new SiteHead(BasePath.NONE, null, List.of(), null);
}
