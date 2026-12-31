package dev.nthings.tessera.internal.page;

import dev.nthings.tessera.asset.Asset;
import java.util.List;
import org.jspecify.annotations.Nullable;

/// What a site adds to the head of a page.
///
/// - `preloads`: the font files to load early
/// - `speculationRules`: the inline rules for loading other pages early, or null for none
public record SiteHead(
    @Nullable Asset icon, List<Asset> preloads, @Nullable String speculationRules) {
  /// The head of a standalone page.
  static final SiteHead NONE = new SiteHead(null, List.of(), null);
}
